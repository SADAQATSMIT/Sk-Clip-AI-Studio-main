package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.media.StudioTtsPlayer
import com.example.data.media.sharePlainText
import com.example.data.model.PlanTier
import com.example.data.model.StudioLanguage
import com.example.data.model.SubtitleSegment
import com.example.data.model.VideoProject
import com.example.data.model.VoiceStyle
import com.example.data.model.buildSrtDocument
import com.example.data.model.formatTimecode
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.TimecodeChip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.AiTaskState
import java.util.Locale

@Composable
fun TranslationTab(
    project: VideoProject,
    plan: PlanTier,
    aiState: AiTaskState,
    onTranslate: (sourceText: String, sourceLang: StudioLanguage, targetLang: StudioLanguage) -> Unit,
    onSaveTranscript: (sourceText: String, sourceLang: StudioLanguage, targetLang: StudioLanguage) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var sourceLang by remember(project.id) { mutableStateOf(project.sourceLang) }
    var targetLang by remember(project.id) { mutableStateOf(project.targetLang) }
    var sourceText by remember(project.id) { mutableStateOf(project.transcriptText) }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            sourceText = if (sourceText.isBlank()) spoken else "$sourceText $spoken"
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceLang.localeTag)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak in ${sourceLang.displayName}")
                }
                speechLauncher.launch(intent)
            } catch (_: Exception) {
                onNotify("Speech recognition is not available on this device.")
            }
        } else {
            onNotify("Microphone permission denied.")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        NeonGlassCard(modifier = Modifier.fillMaxWidth(), highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI Translation", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(
                        text = if (plan == PlanTier.PREMIUM) "FULL SCRIPT" else "600 CHAR PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (plan == PlanTier.PREMIUM) StatusSuccess else StatusWarning
                    )
                }

                Text("Source Language", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LanguageSelectorRow(selected = sourceLang, onSelect = { sourceLang = it })

                Text("Translate To", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LanguageSelectorRow(selected = targetLang, onSelect = { targetLang = it })

                OutlinedTextField(
                    value = sourceText,
                    onValueChange = { sourceText = it.take(20000) },
                    label = { Text("Source transcript (${sourceLang.displayName})") },
                    placeholder = { Text("Type, paste, or tap mic to dictate...") },
                    minLines = 4,
                    maxLines = 8,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    try {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceLang.localeTag)
                                        }
                                        speechLauncher.launch(intent)
                                    } catch (_: Exception) {
                                        onNotify("Speech recognition is not available on this device.")
                                    }
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("translation_mic_btn")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = "Dictate transcript", tint = ElectricCyan)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translation_source_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveTranscript(sourceText, sourceLang, targetLang) },
                        modifier = Modifier
                            .weight(0.85f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save", color = TextPrimary)
                    }
                    NeonGradientButton(
                        text = "Translate",
                        icon = Icons.Filled.Translate,
                        isLoading = aiState is AiTaskState.Running,
                        onClick = { onTranslate(sourceText, sourceLang, targetLang) },
                        modifier = Modifier.weight(1.3f),
                        testTag = "run_translation_btn"
                    )
                }
            }
        }

        if (project.translatedText.isNotBlank()) {
            val isRtl = project.targetLang.isRtl
            NeonGlassCard(modifier = Modifier.fillMaxWidth(), highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${project.targetLang.displayName} • ${project.targetLang.nativeLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(project.translatedText))
                                    onNotify("Translation copied.")
                                }
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy translation", tint = ElectricCyan)
                            }
                            IconButton(
                                onClick = {
                                    sharePlainText(context, "${project.title} (${project.targetLang.displayName})", project.translatedText)
                                }
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share translation", tint = ElectricPurple)
                            }
                        }
                    }

                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Text(
                            text = project.translatedText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceOverTab(
    project: VideoProject,
    defaultSpeechRate: Float,
    aiState: AiTaskState,
    onGenerateVoiceScript: (sourceText: String, targetLang: StudioLanguage, voiceStyle: VoiceStyle) -> Unit,
    onSaveVoiceScript: (script: String, voiceStyle: VoiceStyle) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val ttsPlayer = remember(context) { StudioTtsPlayer(context) }
    val isSpeaking by ttsPlayer.isSpeaking.collectAsState()
    val ttsReady by ttsPlayer.ready.collectAsState()

    DisposableEffect(ttsPlayer) {
        onDispose { ttsPlayer.release() }
    }

    var selectedVoice by remember(project.id) { mutableStateOf(project.activeVoice) }
    var targetLang by remember(project.id) { mutableStateOf(project.targetLang) }
    var script by remember(project.id, project.voiceOverScript) {
        mutableStateOf(project.voiceOverScript.ifBlank { project.translatedText.ifBlank { project.transcriptText } })
    }
    var speechRate by remember { mutableFloatStateOf(defaultSpeechRate.coerceIn(0.5f, 2.0f)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        NeonGlassCard(modifier = Modifier.fillMaxWidth(), highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("AI Voice Over Studio", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    "Choose a voice persona, polish narration with Gemini AI, and listen live via device speech synthesis.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                LanguageSelectorRow(selected = targetLang, onSelect = { targetLang = it })

                // Voice Persona grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceStyle.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { voice ->
                                val selected = selectedVoice == voice
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) ElectricPurple.copy(alpha = 0.24f) else NavySurfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) ElectricCyan else NavyBorder,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { selectedVoice = voice }
                                        .padding(12.dp)
                                        .testTag("voice_card_${voice.name.lowercase()}")
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = voice.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) ElectricCyan else Color.White,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = voice.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                NeonGradientButton(
                    text = "Generate AI Narration Script",
                    icon = Icons.Filled.AutoAwesome,
                    isLoading = aiState is AiTaskState.Running,
                    onClick = { onGenerateVoiceScript(script, targetLang, selectedVoice) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "generate_voice_script_btn"
                )
            }
        }

        NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it.take(20000) },
                    label = { Text("Narration script") },
                    placeholder = { Text("Script ready for Text-to-Speech playback") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricPurple,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_script_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Speech Rate", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Text(String.format(Locale.US, "%.2fx", speechRate), style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                }
                Slider(
                    value = speechRate,
                    onValueChange = { speechRate = it },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan, inactiveTrackColor = NavySurfaceElevated)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeonGradientButton(
                        text = if (isSpeaking) "Stop Voice" else "Play Voice Over",
                        icon = if (isSpeaking) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        enabled = script.isNotBlank(),
                        onClick = {
                            if (isSpeaking) {
                                ttsPlayer.stop()
                            } else {
                                if (!ttsReady) {
                                    onNotify("Speech engine is still initializing. Try again in a moment.")
                                } else {
                                    val started = ttsPlayer.speak(script, targetLang, selectedVoice, speechRate)
                                    if (!started) onNotify("Could not start voice-over playback.")
                                }
                            }
                        },
                        modifier = Modifier.weight(1.3f),
                        testTag = "play_voice_over_btn"
                    )
                    OutlinedButton(
                        onClick = { onSaveVoiceScript(script, selectedVoice) },
                        modifier = Modifier
                            .weight(0.8f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Text("Save", color = TextPrimary)
                    }
                }

                if (script.isNotBlank()) {
                    OutlinedButton(
                        onClick = { sharePlainText(context, "${project.title} - Voice Over Script", script) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricPurple.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = ElectricPurple, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share Voice-Over Script", color = ElectricPurple)
                    }
                }
            }
        }
    }
}

@Composable
fun SubtitleEditorTab(
    project: VideoProject,
    subtitles: List<SubtitleSegment>,
    aiState: AiTaskState,
    onGenerateSubtitles: (String) -> Unit,
    onSaveSubtitle: (id: String?, startMs: Long, endMs: Long, original: String, translated: String) -> Unit,
    onDeleteSubtitle: (String) -> Unit
) {
    val context = LocalContext.current
    var draftTranscript by remember(project.id) { mutableStateOf(project.transcriptText) }
    var newOriginal by remember { mutableStateOf("") }
    var newTranslated by remember { mutableStateOf("") }
    var useTranslatedSrt by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        NeonGlassCard(modifier = Modifier.fillMaxWidth(), highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("AI Subtitle Generator", style = MaterialTheme.typography.titleLarge, color = Color.White)
                OutlinedTextField(
                    value = draftTranscript,
                    onValueChange = { draftTranscript = it.take(6000) },
                    label = { Text("Source transcript") },
                    placeholder = { Text("Paste script to auto-time & translate into ${project.targetLang.displayName}") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subtitle_transcript_input")
                )
                NeonGradientButton(
                    text = "Generate Timestamped Subtitles",
                    icon = Icons.Filled.AutoAwesome,
                    isLoading = aiState is AiTaskState.Running,
                    onClick = { onGenerateSubtitles(draftTranscript) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "generate_subtitles_btn"
                )
            }
        }

        // Manual cue add
        NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add Subtitle Cue", style = MaterialTheme.typography.titleMedium, color = Color.White)
                OutlinedTextField(
                    value = newOriginal,
                    onValueChange = { newOriginal = it.take(1000) },
                    placeholder = { Text("Original line (${project.sourceLang.displayName})") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RoyalBlue,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newTranslated,
                    onValueChange = { newTranslated = it.take(1000) },
                    placeholder = { Text("Translated line (${project.targetLang.displayName})") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricPurple,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        if (newOriginal.isNotBlank()) {
                            val nextStart = subtitles.maxOfOrNull { it.endMs } ?: 0L
                            onSaveSubtitle(null, nextStart, nextStart + 4000L, newOriginal, newTranslated)
                            newOriginal = ""
                            newTranslated = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_subtitle_cue_btn"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = RoyalBlue)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Cue", color = Color.White)
                }
            }
        }

        if (subtitles.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = useTranslatedSrt,
                    onClick = { useTranslatedSrt = true },
                    label = { Text("${project.targetLang.displayName} SRT") },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan
                    )
                )
                FilterChip(
                    selected = !useTranslatedSrt,
                    onClick = { useTranslatedSrt = false },
                    label = { Text("${project.sourceLang.displayName} SRT") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = {
                        val srt = buildSrtDocument(subtitles, useTranslatedSrt)
                        sharePlainText(context, "${project.title}.srt", srt)
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("export_srt_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export SRT", color = ElectricCyan)
                }
            }

            subtitles.forEach { seg ->
                EditableSubtitleCard(
                    segment = seg,
                    targetIsRtl = project.targetLang.isRtl,
                    onSave = { orig, trans ->
                        onSaveSubtitle(seg.id, seg.startMs, seg.endMs, orig, trans)
                    },
                    onDelete = { onDeleteSubtitle(seg.id) }
                )
            }
        }
    }
}

@Composable
private fun EditableSubtitleCard(
    segment: SubtitleSegment,
    targetIsRtl: Boolean,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit
) {
    var orig by remember(segment.id, segment.originalText) { mutableStateOf(segment.originalText) }
    var trans by remember(segment.id, segment.translatedText) { mutableStateOf(segment.translatedText) }
    val dirty = orig != segment.originalText || trans != segment.translatedText

    NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimecodeChip("${formatTimecode(segment.startMs)} → ${formatTimecode(segment.endMs)}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (dirty) {
                        IconButton(onClick = { onSave(orig, trans) }) {
                            Icon(Icons.Filled.Save, contentDescription = "Save cue", tint = StatusSuccess)
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete cue", tint = StatusError)
                    }
                }
            }
            OutlinedTextField(
                value = orig,
                onValueChange = { orig = it.take(1000) },
                label = { Text("Original") },
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = NavyBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            CompositionLocalProvider(
                LocalLayoutDirection provides if (targetIsRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                OutlinedTextField(
                    value = trans,
                    onValueChange = { trans = it.take(1000) },
                    label = { Text("Translation") },
                    maxLines = 3,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricPurple,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
