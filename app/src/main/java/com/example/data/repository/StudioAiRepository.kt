package com.example.data.repository

import android.util.Log
import com.example.data.model.StudioLanguage
import com.example.data.model.SubtitleSegment
import com.example.data.model.VoiceStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudioAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedClipDraft(
    val title: String,
    val hookSummary: String,
    val startMs: Long,
    val endMs: Long,
    val viralScore: Int
)

class StudioAiRepository {

    private val clipsSchema = Schema.obj(
        properties = mapOf(
            "clips" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Catchy short clip title under 8 words"),
                        "hookSummary" to Schema.string(description = "Why this moment works well as a highlight clip"),
                        "startSeconds" to Schema.integer(description = "Start time in whole seconds"),
                        "endSeconds" to Schema.integer(description = "End time in whole seconds"),
                        "viralScore" to Schema.integer(description = "Engagement score from 1 to 100")
                    )
                ),
                description = "Recommended highlight clips"
            )
        )
    )

    private val subtitlesSchema = Schema.obj(
        properties = mapOf(
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startSeconds" to Schema.double(description = "Cue start timestamp in seconds"),
                        "endSeconds" to Schema.double(description = "Cue end timestamp in seconds"),
                        "originalText" to Schema.string(description = "Source language subtitle line"),
                        "translatedText" to Schema.string(description = "Target language translated subtitle line")
                    )
                ),
                description = "Ordered timestamped subtitle cues"
            )
        )
    )

    private fun textModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun jsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy { textModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackTextModel by lazy { textModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryClipsModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, clipsSchema) }
    private val fallbackClipsModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, clipsSchema) }

    private val primarySubsModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, subtitlesSchema) }
    private val fallbackSubsModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, subtitlesSchema) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; retrying with fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; retrying with fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateAutoClips(
        projectTitle: String,
        transcriptOrNotes: String,
        durationMs: Long,
        targetLanguage: StudioLanguage,
        maxClips: Int
    ): List<GeneratedClipDraft> {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(30L)
        val clipLimit = maxClips.coerceIn(1, 8)
        val prompt = """
            You are an expert short-form video producer for SK Clip AI Studio.
            Analyze the video details below and identify up to $clipLimit high-retention highlight clips.
            Project title: $projectTitle
            Total duration: $totalSeconds seconds
            Output language for titles & summaries: ${targetLanguage.displayName} (${targetLanguage.nativeLabel})
            Video transcript / outline:
            ${transcriptOrNotes.ifBlank { "No transcript provided yet; suggest logical hook, main value moment, and call-to-action segments across $totalSeconds seconds." }}

            Rules:
            - Keep every startSeconds >= 0 and endSeconds <= $totalSeconds, with endSeconds > startSeconds.
            - Target punchy clips between 10 and 60 seconds (scaled down if total duration is shorter).
            - Assign realistic viralScore values (55 to 98).
        """.trimIndent()

        val rawJson = runWithFallback(primaryClipsModel, fallbackClipsModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (rawJson.isBlank()) throw IllegalStateException("AI returned an empty clip list.")

        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("clips") ?: return emptyList()
        val result = mutableListOf<GeneratedClipDraft>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val startSec = obj.optLong("startSeconds", 0L).coerceIn(0L, totalSeconds)
            val endSec = obj.optLong("endSeconds", (startSec + 15L).coerceAtMost(totalSeconds))
                .coerceIn((startSec + 1L).coerceAtMost(totalSeconds), totalSeconds)
            result.add(
                GeneratedClipDraft(
                    title = obj.optString("title", "Highlight ${i + 1}").take(120),
                    hookSummary = obj.optString("hookSummary", "").take(500),
                    startMs = startSec * 1000L,
                    endMs = endSec * 1000L,
                    viralScore = obj.optInt("viralScore", 82).coerceIn(1, 100)
                )
            )
        }
        return result.take(clipLimit)
    }

    suspend fun translateScript(
        sourceText: String,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage,
        fullVideoMode: Boolean
    ): String {
        val textToTranslate = if (fullVideoMode) sourceText else sourceText.take(600)
        val prompt = """
            Translate the following video script accurately and naturally for spoken narration and captions.
            Source language: ${sourceLanguage.displayName}
            Target language: ${targetLanguage.displayName} (${targetLanguage.nativeLabel})
            Use proper native script (Nastaliq Urdu script for Urdu, Devanagari script for Hindi, natural English for English).
            Return ONLY the translated text without commentary or markdown fences.

            Script:
            $textToTranslate
        """.trimIndent()

        val result = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
        if (result.isBlank()) throw IllegalStateException("AI translation returned empty text.")
        return result
    }

    suspend fun generateVoiceOverScript(
        projectTitle: String,
        sourceText: String,
        targetLanguage: StudioLanguage,
        voiceStyle: VoiceStyle,
        durationMs: Long
    ): String {
        val seconds = (durationMs / 1000L).coerceAtLeast(15L)
        val prompt = """
            Rewrite and polish a voice-over narration script for SK Clip AI Studio.
            Video title: $projectTitle
            Target duration: approximately $seconds seconds
            Voice persona: ${voiceStyle.displayName} (${voiceStyle.subtitle})
            Language: ${targetLanguage.displayName} (${targetLanguage.nativeLabel})
            Source script or topic:
            ${sourceText.ifBlank { projectTitle }}

            Return ONLY the clean spoken narration text ready for text-to-speech playback (no stage directions, no bracketed cues, no markdown).
        """.trimIndent()

        val result = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
        if (result.isBlank()) throw IllegalStateException("AI voice-over script returned empty text.")
        return result
    }

    suspend fun generateSubtitles(
        transcript: String,
        durationMs: Long,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage
    ): List<SubtitleSegment> {
        val totalSeconds = (durationMs / 1000.0).coerceAtLeast(12.0)
        val prompt = """
            Convert the following video script into clean, readable timestamped subtitle cues.
            Total video duration: $totalSeconds seconds
            Source language: ${sourceLanguage.displayName}
            Target translation language: ${targetLanguage.displayName} (${targetLanguage.nativeLabel})
            Keep each cue short (under 14 words) and timed chronologically without overlapping.
            Use native script for Urdu and Hindi translations.

            Script:
            ${transcript.take(6000)}
        """.trimIndent()

        val rawJson = runWithFallback(primarySubsModel, fallbackSubsModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (rawJson.isBlank()) throw IllegalStateException("AI returned empty subtitle cues.")

        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("segments") ?: return emptyList()
        val list = mutableListOf<SubtitleSegment>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val startSec = obj.optDouble("startSeconds", i * 3.0).coerceIn(0.0, totalSeconds)
            val endSec = obj.optDouble("endSeconds", startSec + 3.0)
                .coerceIn(startSec + 0.5, totalSeconds.coerceAtLeast(startSec + 0.5))
            list.add(
                SubtitleSegment(
                    index = i.toLong(),
                    startMs = (startSec * 1000.0).toLong(),
                    endMs = (endSec * 1000.0).toLong(),
                    originalText = obj.optString("originalText", "").take(1000),
                    translatedText = obj.optString("translatedText", "").take(1000),
                    language = targetLanguage.name
                )
            )
        }
        return list
    }
}
