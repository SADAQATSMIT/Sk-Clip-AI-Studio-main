package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.media.sharePlainText
import com.example.data.model.AspectRatioPreset
import com.example.data.model.CaptionStyle
import com.example.data.model.ClipOrigin
import com.example.data.model.PlanTier
import com.example.data.model.VideoClip
import com.example.data.model.VideoProject
import com.example.data.model.formatTimecode
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.PremiumLockBadge
import com.example.ui.components.TimecodeChip
import com.example.ui.components.VideoPreviewSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.AiTaskState
import java.util.Locale

@Composable
fun AutoAiClipsTab(
    project: VideoProject,
    clips: List<VideoClip>,
    plan: PlanTier,
    aiState: AiTaskState,
    onGenerateClips: (String) -> Unit,
    onAddManualClip: (title: String, startMs: Long, endMs: Long) -> Unit,
    onToggleSelect: (VideoClip) -> Unit,
    onDeleteClip: (String) -> Unit,
    onOpenPlans: () -> Unit
) {
    val context = LocalContext.current
    var transcriptHint by remember(project.id) { mutableStateOf(project.transcriptText.ifBlank { project.description }) }
    var manualTitle by remember { mutableStateOf("") }
    var manualStartSec by remember { mutableFloatStateOf(0f) }
    val maxSec = ((project.durationMs.takeIf { it > 0L } ?: 90_000L) / 1000f).coerceAtLeast(15f)
    var manualEndSec by remember { mutableFloatStateOf((maxSec * 0.35f).coerceAtLeast(10f)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        NeonGlassCard(modifier = Modifier.fillMaxWidth(), highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Automatic AI Clips", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text(
                            "Plan quota: ${clips.size}/${plan.maxClipsPerProject} clips",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    if (plan == PlanTier.FREE) {
                        Box(modifier = Modifier.clickable(onClick = onOpenPlans)) {
                            PremiumLockBadge()
                        }
                    }
                }

                OutlinedTextField(
                    value = transcriptHint,
                    onValueChange = { transcriptHint = it.take(6000) },
                    label = { Text("Transcript or key moments") },
                    placeholder = { Text("Paste spoken script or outline for Gemini to find viral hooks") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_clips_transcript_input")
                )

                NeonGradientButton(
                    text = "Generate AI Highlight Clips",
                    icon = Icons.Filled.AutoAwesome,
                    isLoading = aiState is AiTaskState.Running,
                    onClick = { onGenerateClips(transcriptHint) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "generate_ai_clips_btn"
                )
            }
        }

        // Manual quick-cut clip creator
        NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add Manual Clip", style = MaterialTheme.typography.titleMedium, color = Color.White)
                OutlinedTextField(
                    value = manualTitle,
                    onValueChange = { manualTitle = it.take(120) },
                    placeholder = { Text("e.g. Intro Hook") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RoyalBlue,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_clip_title_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Range", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    TimecodeChip("${formatTimecode((manualStartSec * 1000).toLong())} – ${formatTimecode((manualEndSec * 1000).toLong())}", RoyalBlue)
                }
                RangeSlider(
                    value = manualStartSec.coerceIn(0f, maxSec)..manualEndSec.coerceIn(manualStartSec, maxSec),
                    onValueChange = { range ->
                        manualStartSec = range.start
                        manualEndSec = range.endInclusive.coerceAtLeast(range.start + 1f)
                    },
                    valueRange = 0f..maxSec,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricCyan,
                        activeTrackColor = RoyalBlue,
                        inactiveTrackColor = NavySurfaceElevated
                    )
                )
                OutlinedButton(
                    onClick = {
                        onAddManualClip(manualTitle, (manualStartSec * 1000).toLong(), (manualEndSec * 1000).toLong())
                        manualTitle = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_manual_clip_btn"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = RoyalBlue)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Manual Cut", color = Color.White)
                }
            }
        }

        if (clips.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Saved Clips (${clips.size})", style = MaterialTheme.typography.titleLarge, color = Color.White)
                OutlinedButton(
                    onClick = {
                        val summary = clips.filter { it.selected }.ifEmpty { clips }.joinToString("\n\n") { c ->
                            "${c.title} [${formatTimecode(c.startMs)} - ${formatTimecode(c.endMs)}] (Score: ${c.viralScore})\n${c.hookSummary}"
                        }
                        sharePlainText(context, "${project.title} - Clip Plan", summary)
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export List", color = ElectricCyan)
                }
            }

            clips.forEach { clip ->
                NeonGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clip_card_${clip.id}"),
                    highlightBorder = clip.selected
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onToggleSelect(clip) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (clip.selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = if (clip.selected) "Selected" else "Not selected",
                                    tint = if (clip.selected) ElectricCyan else TextMuted
                                )
                                Text(
                                    text = clip.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteClip(clip.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete clip", tint = StatusError)
                            }
                        }

                        if (clip.hookSummary.isNotBlank()) {
                            Text(clip.hookSummary, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TimecodeChip("${formatTimecode(clip.startMs)} – ${formatTimecode(clip.endMs)}")
                            TimecodeChip(
                                text = clip.clipOrigin.displayName,
                                accent = if (clip.clipOrigin == ClipOrigin.AUTO_AI) ElectricPurple else RoyalBlue
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "Score ${clip.viralScore}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (clip.viralScore >= 85) StatusSuccess else ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (clip.viralScore / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(50)),
                            color = if (clip.viralScore >= 85) StatusSuccess else ElectricCyan,
                            trackColor = NavySurfaceElevated
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ManualEditorTab(
    project: VideoProject,
    plan: PlanTier,
    onAttachVideo: () -> Unit,
    onSaveEditor: (
        trimStartMs: Long,
        trimEndMs: Long,
        playbackSpeed: Double,
        audioMuted: Boolean,
        brightness: Double,
        aspectRatio: AspectRatioPreset,
        captionStyle: CaptionStyle
    ) -> Unit,
    onExportProject: () -> Unit,
    onOpenPlans: () -> Unit
) {
    val totalMs = project.durationMs.takeIf { it > 0L } ?: 90_000L
    val totalSec = (totalMs / 1000f).coerceAtLeast(10f)

    var trimStartSec by remember(project.id) { mutableFloatStateOf((project.trimStartMs / 1000f).coerceIn(0f, totalSec)) }
    var trimEndSec by remember(project.id) {
        val raw = if (project.trimEndMs > 0L) project.trimEndMs / 1000f else totalSec
        mutableFloatStateOf(raw.coerceIn(trimStartSec + 1f, totalSec))
    }
    var speed by remember(project.id) { mutableFloatStateOf(project.playbackSpeed.toFloat().coerceIn(0.5f, 2.0f)) }
    var muted by remember(project.id) { mutableStateOf(project.audioMuted) }
    var brightness by remember(project.id) { mutableFloatStateOf(project.brightness.toFloat().coerceIn(-1f, 1f)) }
    var aspectRatio by remember(project.id) { mutableStateOf(project.ratioPreset) }
    var captionStyle by remember(project.id) { mutableStateOf(project.activeCaptionStyle) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VideoPreviewSurface(
            videoUri = project.videoUri,
            durationMs = totalMs,
            trimStartMs = (trimStartSec * 1000).toLong(),
            trimEndMs = (trimEndSec * 1000).toLong(),
            audioMuted = muted,
            brightness = brightness,
            aspectRatioPreset = aspectRatio,
            captionStyle = captionStyle,
            captionText = project.translatedText.ifBlank { project.transcriptText.ifBlank { project.title } },
            onToggleMute = { muted = !muted }
        )

        if (project.videoUri.isBlank()) {
            OutlinedButton(
                onClick = onAttachVideo,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("editor_attach_video_btn"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = NavySurfaceElevated)
            ) {
                Icon(Icons.Filled.FileUpload, contentDescription = null, tint = ElectricCyan)
                Spacer(Modifier.width(8.dp))
                Text("Attach Video from Device", color = Color.White)
            }
        }

        NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trim Timeline", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    TimecodeChip("${formatTimecode((trimStartSec * 1000).toLong())} → ${formatTimecode((trimEndSec * 1000).toLong())}")
                }
                RangeSlider(
                    value = trimStartSec..trimEndSec,
                    onValueChange = { r ->
                        trimStartSec = r.start
                        trimEndSec = r.endInclusive.coerceAtLeast(r.start + 1f)
                    },
                    valueRange = 0f..totalSec,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricCyan,
                        activeTrackColor = ElectricCyan,
                        inactiveTrackColor = NavySurfaceElevated
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Playback Speed", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Text(String.format(Locale.US, "%.2fx", speed), style = MaterialTheme.typography.labelSmall, color = ElectricPurple)
                }
                Slider(
                    value = speed,
                    onValueChange = { speed = it },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = ElectricPurple, activeTrackColor = ElectricPurple, inactiveTrackColor = NavySurfaceElevated)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Brightness", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Text(String.format(Locale.US, "%+.2f", brightness), style = MaterialTheme.typography.labelSmall, color = RoyalBlue)
                }
                Slider(
                    value = brightness,
                    onValueChange = { brightness = it },
                    valueRange = -1.0f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = RoyalBlue, activeTrackColor = RoyalBlue, inactiveTrackColor = NavySurfaceElevated)
                )

                Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        val locked = preset.premiumOnly && plan == PlanTier.FREE
                        FilterChip(
                            selected = aspectRatio == preset,
                            onClick = { if (locked) onOpenPlans() else aspectRatio = preset },
                            label = {
                                Text(
                                    text = if (locked) "${preset.displayName} • Pro" else preset.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan,
                                containerColor = NavySurfaceElevated,
                                labelColor = TextMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = aspectRatio == preset,
                                borderColor = NavyBorder,
                                selectedBorderColor = ElectricCyan
                            )
                        )
                    }
                }

                Text("Caption Style", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CaptionStyle.entries.forEach { style ->
                        val locked = style.premiumOnly && plan == PlanTier.FREE
                        FilterChip(
                            selected = captionStyle == style,
                            onClick = { if (locked) onOpenPlans() else captionStyle = style },
                            label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricPurple.copy(alpha = 0.24f),
                                selectedLabelColor = ElectricCyan,
                                containerColor = NavySurfaceElevated,
                                labelColor = if (locked) TextMuted.copy(alpha = 0.7f) else TextMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = captionStyle == style,
                                borderColor = NavyBorder,
                                selectedBorderColor = ElectricPurple
                            )
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeonGradientButton(
                        text = "Save Edits",
                        icon = Icons.Filled.Save,
                        onClick = {
                            onSaveEditor(
                                (trimStartSec * 1000).toLong(),
                                (trimEndSec * 1000).toLong(),
                                speed.toDouble(),
                                muted,
                                brightness.toDouble(),
                                aspectRatio,
                                captionStyle
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "editor_save_btn"
                    )
                    OutlinedButton(
                        onClick = onExportProject,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("editor_export_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = StatusSuccess.copy(alpha = 0.14f))
                    ) {
                        Text("Mark Exported", color = StatusSuccess, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}
