package com.example.data.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.StudioLanguage
import com.example.data.model.VoiceStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

data class PickedVideoMetadata(
    val uriString: String,
    val fileName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int
)

suspend fun readVideoMetadata(context: Context, uri: Uri): PickedVideoMetadata = withContext(Dispatchers.IO) {
    var fileName = "video_${System.currentTimeMillis()}.mp4"
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val colIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (colIndex >= 0) {
                    val resolved = cursor.getString(colIndex)
                    if (!resolved.isNullOrBlank()) fileName = resolved
                }
            }
        }
    } catch (e: Exception) {
        Log.w("StudioMedia", "Unable to query video display name", e)
    }

    var durationMs = 0L
    var width = 0
    var height = 0
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
    } catch (e: Exception) {
        Log.w("StudioMedia", "MediaMetadataRetriever failed for $uri", e)
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
        }
    }

    PickedVideoMetadata(
        uriString = uri.toString(),
        fileName = fileName,
        durationMs = durationMs.coerceAtLeast(0L),
        width = width,
        height = height
    )
}

suspend fun extractVideoThumbnail(context: Context, uriString: String, timeMs: Long): Bitmap? =
    withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(uriString))
            retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

fun sharePlainText(context: Context, subject: String, body: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    val chooser = Intent.createChooser(sendIntent, "Share via")
    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

class StudioTtsPlayer(context: Context) {
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            _ready.value = (status == TextToSpeech.SUCCESS)
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
            }
        })
    }

    fun speak(
        text: String,
        language: StudioLanguage,
        voiceStyle: VoiceStyle,
        baseSpeechRate: Float
    ): Boolean {
        val engine = tts ?: return false
        if (!_ready.value || text.isBlank()) return false
        val locale = Locale.forLanguageTag(language.localeTag)
        val availability = engine.setLanguage(locale)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back safely to default English voice engine if device lacks voice pack
            engine.language = Locale.US
        }
        engine.setPitch(voiceStyle.pitch)
        engine.setSpeechRate((baseSpeechRate * voiceStyle.rateFactor).coerceIn(0.5f, 2.0f))
        val id = UUID.randomUUID().toString()
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (result == TextToSpeech.SUCCESS) {
            _isSpeaking.value = true
            return true
        }
        return false
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        _ready.value = false
        _isSpeaking.value = false
    }
}
