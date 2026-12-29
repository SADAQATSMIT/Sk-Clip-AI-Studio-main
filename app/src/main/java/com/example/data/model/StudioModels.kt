package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class PlanTier(val displayName: String, val maxVideoDurationMs: Long, val maxClipsPerProject: Int) {
    FREE("Free Plan", 5 * 60 * 1000L, 3),
    PREMIUM("Premium Studio", 4 * 60 * 60 * 1000L, 100);

    companion object {
        fun fromRaw(raw: String?): PlanTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class StudioLanguage(
    val displayName: String,
    val nativeLabel: String,
    val localeTag: String,
    val isRtl: Boolean
) {
    ENGLISH("English", "English", "en-US", false),
    URDU("Urdu", "اردو", "ur-PK", true),
    HINDI("Hindi", "हिन्दी", "hi-IN", false);

    companion object {
        fun fromRaw(raw: String?): StudioLanguage =
            entries.firstOrNull { it.name == raw } ?: ENGLISH
    }
}

enum class VoiceStyle(
    val displayName: String,
    val subtitle: String,
    val pitch: Float,
    val rateFactor: Float
) {
    STUDIO_PRO("Studio Pro", "Crisp creator voice", 1.0f, 1.0f),
    WARM_NARRATOR("Warm Narrator", "Deep storytelling tone", 0.88f, 0.94f),
    ENERGETIC_HOST("Energetic Host", "Upbeat social reels", 1.08f, 1.12f),
    NEWS_ANCHOR("News Anchor", "Clear documentary read", 0.96f, 0.98f);

    companion object {
        fun fromRaw(raw: String?): VoiceStyle =
            entries.firstOrNull { it.name == raw } ?: STUDIO_PRO
    }
}

enum class ProjectStatus(val displayName: String) {
    DRAFT("Draft"),
    UPLOADED("Uploaded"),
    PROCESSING("Processing"),
    READY("Ready"),
    EXPORTED("Exported");

    companion object {
        fun fromRaw(raw: String?): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class AspectRatioPreset(val displayName: String, val ratioValue: Float, val premiumOnly: Boolean) {
    RATIO_9_16("9:16 Reels", 9f / 16f, false),
    RATIO_16_9("16:9 Wide", 16f / 9f, false),
    RATIO_1_1("1:1 Square", 1f, true);

    companion object {
        fun fromRaw(raw: String?): AspectRatioPreset =
            entries.firstOrNull { it.name == raw } ?: RATIO_9_16
    }
}

enum class CaptionStyle(val displayName: String, val premiumOnly: Boolean) {
    BASIC("Basic", false),
    NEON_GLOW("Neon Glow", true),
    KARAOKE("Karaoke Pop", true),
    CINEMA("Cinema Bar", true);

    companion object {
        fun fromRaw(raw: String?): CaptionStyle =
            entries.firstOrNull { it.name == raw } ?: BASIC
    }
}

enum class ClipOrigin(val displayName: String) {
    AUTO_AI("AI Auto"),
    MANUAL("Manual");

    companion object {
        fun fromRaw(raw: String?): ClipOrigin =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val email: String = "",
    val plan: String = PlanTier.FREE.name,
    val defaultSourceLang: String = StudioLanguage.ENGLISH.name,
    val defaultTargetLang: String = StudioLanguage.URDU.name,
    val preferredVoice: String = VoiceStyle.STUDIO_PRO.name,
    val autoCaptionsEnabled: Boolean = true,
    val speechRate: Double = 1.0,
    val totalExports: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val planTier: PlanTier get() = PlanTier.fromRaw(plan)
    val sourceLanguage: StudioLanguage get() = StudioLanguage.fromRaw(defaultSourceLang)
    val targetLanguage: StudioLanguage get() = StudioLanguage.fromRaw(defaultTargetLang)
    val voiceStyle: VoiceStyle get() = VoiceStyle.fromRaw(preferredVoice)
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val videoUri: String = "",
    val videoFileName: String = "",
    val durationMs: Long = 0L,
    val sourceLanguage: String = StudioLanguage.ENGLISH.name,
    val targetLanguage: String = StudioLanguage.URDU.name,
    val status: String = ProjectStatus.DRAFT.name,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val playbackSpeed: Double = 1.0,
    val audioMuted: Boolean = false,
    val brightness: Double = 0.0,
    val aspectRatio: String = AspectRatioPreset.RATIO_9_16.name,
    val transcriptText: String = "",
    val translatedText: String = "",
    val voiceOverScript: String = "",
    val voiceStyle: String = VoiceStyle.STUDIO_PRO.name,
    val captionStyle: String = CaptionStyle.BASIC.name,
    val clipCount: Long = 0L,
    val subtitleCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sourceLang: StudioLanguage get() = StudioLanguage.fromRaw(sourceLanguage)
    val targetLang: StudioLanguage get() = StudioLanguage.fromRaw(targetLanguage)
    val projectStatus: ProjectStatus get() = ProjectStatus.fromRaw(status)
    val ratioPreset: AspectRatioPreset get() = AspectRatioPreset.fromRaw(aspectRatio)
    val activeVoice: VoiceStyle get() = VoiceStyle.fromRaw(voiceStyle)
    val activeCaptionStyle: CaptionStyle get() = CaptionStyle.fromRaw(captionStyle)
}

@Keep
@IgnoreExtraProperties
data class VideoClip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val hookSummary: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val viralScore: Long = 75L,
    val origin: String = ClipOrigin.AUTO_AI.name,
    val language: String = StudioLanguage.ENGLISH.name,
    val selected: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val clipOrigin: ClipOrigin get() = ClipOrigin.fromRaw(origin)
    val clipLanguage: StudioLanguage get() = StudioLanguage.fromRaw(language)
    val clipDurationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class SubtitleSegment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val index: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val originalText: String = "",
    val translatedText: String = "",
    val language: String = StudioLanguage.ENGLISH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val cueLanguage: StudioLanguage get() = StudioLanguage.fromRaw(language)
}

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatSrtTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1000L
    val millis = safe % 1000L
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
}

fun buildSrtDocument(segments: List<SubtitleSegment>, useTranslated: Boolean): String {
    val sorted = segments.sortedBy { it.startMs }
    return sorted.mapIndexed { idx, seg ->
        val text = if (useTranslated && seg.translatedText.isNotBlank()) seg.translatedText else seg.originalText
        "${idx + 1}\n${formatSrtTimestamp(seg.startMs)} --> ${formatSrtTimestamp(seg.endMs)}\n$text\n"
    }.joinToString("\n")
}
