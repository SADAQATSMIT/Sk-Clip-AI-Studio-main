package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.media.readVideoMetadata
import com.example.data.model.AspectRatioPreset
import com.example.data.model.CaptionStyle
import com.example.data.model.PlanTier
import com.example.data.model.StudioLanguage
import com.example.data.model.SubtitleSegment
import com.example.data.model.VideoClip
import com.example.data.model.VideoProject
import com.example.data.model.VoiceStyle
import com.example.ui.components.ErrorBanner
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.AiTaskState
import kotlinx.coroutines.launch

@Composable
fun ProjectWorkspaceScreen(
    project: VideoProject?,
    clips: List<VideoClip>,
    subtitles: List<SubtitleSegment>,
    plan: PlanTier,
    defaultSpeechRate: Float,
    activeTab: StudioToolTab,
    aiState: AiTaskState,
    onSelectTab: (StudioToolTab) -> Unit,
    onBack: () -> Unit,
    onNewProject: () -> Unit,
    onAttachVideo: (uri: String, fileName: String, durationMs: Long) -> Unit,
    onGenerateClips: (String) -> Unit,
    onAddManualClip: (title: String, startMs: Long, endMs: Long) -> Unit,
    onToggleClipSelect: (VideoClip) -> Unit,
    onDeleteClip: (String) -> Unit,
    onSaveEditor: (Long, Long, Double, Boolean, Double, AspectRatioPreset, CaptionStyle) -> Unit,
    onExportProject: () -> Unit,
    onTranslate: (String, StudioLanguage, StudioLanguage) -> Unit,
    onSaveTranscript: (String, StudioLanguage, StudioLanguage) -> Unit,
    onGenerateVoiceScript: (String, StudioLanguage, VoiceStyle) -> Unit,
    onSaveVoiceScript: (String, VoiceStyle) -> Unit,
    onGenerateSubtitles: (String) -> Unit,
    onSaveSubtitle: (String?, Long, Long, String, String) -> Unit,
    onDeleteSubtitle: (String) -> Unit,
    onClearAiState: () -> Unit,
    onNotify: (String) -> Unit,
    onOpenPlans: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            scope.launch {
                val meta = readVideoMetadata(context, uri)
                onAttachVideo(meta.uriString, meta.fileName, if (meta.durationMs > 0L) meta.durationMs else 60_000L)
            }
        }
    }

    if (project == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("No active project selected", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(
                        "Create a project or pick one from Recent Projects to open the AI Clips, Editor, Translation, Voice Over, and Subtitles tools.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    NeonGradientButton(
                        text = "New Project & Upload",
                        icon = Icons.Filled.Add,
                        onClick = onNewProject,
                        testTag = "workspace_empty_new_project"
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("workspace_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(project.projectStatus)
                        Text(
                            text = "${project.sourceLang.displayName} → ${project.targetLang.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
                IconButton(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier.testTag("workspace_upload_icon_btn")
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = "Replace video", tint = ElectricCyan)
                }
            }
        }

        // Tool Tab Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioToolTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val icon = when (tab) {
                        StudioToolTab.AUTO_CLIPS -> Icons.Filled.AutoAwesome
                        StudioToolTab.MANUAL_EDITOR -> Icons.Filled.ContentCut
                        StudioToolTab.TRANSLATION -> Icons.Filled.Translate
                        StudioToolTab.VOICE_OVER -> Icons.Filled.RecordVoiceOver
                        StudioToolTab.SUBTITLES -> Icons.Filled.ClosedCaption
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTab(tab) },
                        leadingIcon = {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = if (selected) ElectricCyan else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("workspace_tab_${tab.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                            selectedLabelColor = ElectricCyan,
                            containerColor = NavySurfaceElevated,
                            labelColor = TextMuted
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = NavyBorder,
                            selectedBorderColor = ElectricCyan
                        )
                    )
                }
            }
        }

        // Live AI Status Banner
        if (aiState !is AiTaskState.Idle) {
            item {
                when (aiState) {
                    is AiTaskState.Running -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = ElectricPurple.copy(alpha = 0.16f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ElectricPurple.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(aiState.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = ElectricCyan,
                                    trackColor = NavySurfaceElevated
                                )
                            }
                        }
                    }
                    is AiTaskState.Success -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, StatusSuccess.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp),
                            color = StatusSuccess.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(aiState.message, style = MaterialTheme.typography.bodyMedium, color = StatusSuccess, modifier = Modifier.weight(1f))
                                Text(
                                    "OK",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    modifier = Modifier
                                        .clickable(onClick = onClearAiState)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    is AiTaskState.Error -> {
                        ErrorBanner(message = aiState.message, onDismiss = onClearAiState)
                    }
                    AiTaskState.Idle -> {}
                }
            }
        }

        // Active Tab Body
        item {
            when (activeTab) {
                StudioToolTab.AUTO_CLIPS -> AutoAiClipsTab(
                    project = project,
                    clips = clips,
                    plan = plan,
                    aiState = aiState,
                    onGenerateClips = onGenerateClips,
                    onAddManualClip = onAddManualClip,
                    onToggleSelect = onToggleClipSelect,
                    onDeleteClip = onDeleteClip,
                    onOpenPlans = onOpenPlans
                )
                StudioToolTab.MANUAL_EDITOR -> ManualEditorTab(
                    project = project,
                    plan = plan,
                    onAttachVideo = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onSaveEditor = onSaveEditor,
                    onExportProject = onExportProject,
                    onOpenPlans = onOpenPlans
                )
                StudioToolTab.TRANSLATION -> TranslationTab(
                    project = project,
                    plan = plan,
                    aiState = aiState,
                    onTranslate = onTranslate,
                    onSaveTranscript = onSaveTranscript,
                    onNotify = onNotify
                )
                StudioToolTab.VOICE_OVER -> VoiceOverTab(
                    project = project,
                    defaultSpeechRate = defaultSpeechRate,
                    aiState = aiState,
                    onGenerateVoiceScript = onGenerateVoiceScript,
                    onSaveVoiceScript = onSaveVoiceScript,
                    onNotify = onNotify
                )
                StudioToolTab.SUBTITLES -> SubtitleEditorTab(
                    project = project,
                    subtitles = subtitles,
                    aiState = aiState,
                    onGenerateSubtitles = onGenerateSubtitles,
                    onSaveSubtitle = onSaveSubtitle,
                    onDeleteSubtitle = onDeleteSubtitle
                )
            }
        }
    }
}
