package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.PlanTier
import com.example.data.model.UserProfile
import com.example.data.model.VideoProject
import com.example.data.model.formatTimecode
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.SkBrandLogoBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TimecodeChip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

enum class StudioToolTab(val label: String) {
    AUTO_CLIPS("AI Clips"),
    MANUAL_EDITOR("Editor"),
    TRANSLATION("Translate"),
    VOICE_OVER("Voice Over"),
    SUBTITLES("Subtitles")
}

@Composable
fun DashboardScreen(
    profile: UserProfile?,
    projects: List<VideoProject>,
    onNewProject: () -> Unit,
    onUploadVideo: () -> Unit,
    onOpenProject: (String, StudioToolTab) -> Unit,
    onOpenAllProjects: () -> Unit,
    onOpenPlans: () -> Unit,
    onQuickToolClick: (StudioToolTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = profile?.planTier ?: PlanTier.FREE
    val totalClips = projects.sumOf { it.clipCount }
    val totalSubtitles = projects.sumOf { it.subtitleCount }
    val totalExports = profile?.totalExports ?: 0L
    val heroPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_studio_hero) else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SkBrandLogoBadge(size = 44.dp)
                    Column {
                        Text(
                            text = "SK Clip AI Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Create • Translate • Share",
                            style = MaterialTheme.typography.labelMedium.copy(
                                brush = StudioBrushes.accentCyanBlue
                            )
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (plan == PlanTier.PREMIUM) ElectricPurple.copy(alpha = 0.25f)
                            else NavySurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (plan == PlanTier.PREMIUM) ElectricPurple else NavyBorder,
                            RoundedCornerShape(50)
                        )
                        .clickable(onClick = onOpenPlans)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("dashboard_plan_pill")
                ) {
                    Text(
                        text = if (plan == PlanTier.PREMIUM) "PRO STUDIO" else "FREE • 5M",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (plan == PlanTier.PREMIUM) ElectricCyan else TextSecondary
                    )
                }
            }
        }

        // Hero Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, StudioBrushes.cardBorderGlow, RoundedCornerShape(22.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_studio_hero,
                    contentDescription = "SK Clip AI Studio banner",
                    placeholder = heroPreview,
                    error = heroPreview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    VoidBlack.copy(alpha = 0.30f),
                                    VoidBlack.copy(alpha = 0.72f),
                                    VoidBlack.copy(alpha = 0.94f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Welcome back, ${profile?.displayName?.split(" ")?.firstOrNull() ?: "Creator"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    Text(
                        text = "Turn videos into viral clips in English, Urdu & Hindi",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 2
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NeonGradientButton(
                            text = "New Project",
                            icon = Icons.Filled.Add,
                            onClick = onNewProject,
                            modifier = Modifier.weight(1f),
                            testTag = "dashboard_new_project_btn"
                        )
                        OutlinedButton(
                            onClick = onUploadVideo,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dashboard_upload_video_btn"),
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = VoidBlack.copy(alpha = 0.55f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Upload Video", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Studio Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile("Projects", projects.size.toString(), ElectricCyan, Modifier.weight(1f))
                MetricTile("AI Clips", totalClips.toString(), ElectricPurple, Modifier.weight(1f))
                MetricTile("Subtitles", totalSubtitles.toString(), RoyalBlue, Modifier.weight(1f))
                MetricTile("Exports", totalExports.toString(), StatusSuccess, Modifier.weight(1f))
            }
        }

        // Studio Quick Tools Grid
        item {
            Text(
                text = "Studio Tools",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioToolCard(
                        title = "Auto AI Clips",
                        subtitle = "Detect viral hooks",
                        icon = Icons.Filled.AutoAwesome,
                        accent = ElectricCyan,
                        onClick = { onQuickToolClick(StudioToolTab.AUTO_CLIPS) },
                        modifier = Modifier.weight(1f),
                        testTag = "tool_auto_clips"
                    )
                    StudioToolCard(
                        title = "Manual Editor",
                        subtitle = "Trim, speed & crop",
                        icon = Icons.Filled.ContentCut,
                        accent = RoyalBlue,
                        onClick = { onQuickToolClick(StudioToolTab.MANUAL_EDITOR) },
                        modifier = Modifier.weight(1f),
                        testTag = "tool_manual_editor"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioToolCard(
                        title = "AI Translation",
                        subtitle = "EN • اردو • हिन्दी",
                        icon = Icons.Filled.Translate,
                        accent = ElectricPurple,
                        onClick = { onQuickToolClick(StudioToolTab.TRANSLATION) },
                        modifier = Modifier.weight(1f),
                        testTag = "tool_translation"
                    )
                    StudioToolCard(
                        title = "AI Voice Over",
                        subtitle = "Studio TTS playback",
                        icon = Icons.Filled.RecordVoiceOver,
                        accent = ElectricCyan,
                        onClick = { onQuickToolClick(StudioToolTab.VOICE_OVER) },
                        modifier = Modifier.weight(1f),
                        testTag = "tool_voice_over"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioToolCard(
                        title = "Subtitle Editor",
                        subtitle = "Edit & export SRT",
                        icon = Icons.Filled.ClosedCaption,
                        accent = RoyalBlue,
                        onClick = { onQuickToolClick(StudioToolTab.SUBTITLES) },
                        modifier = Modifier.weight(1f),
                        testTag = "tool_subtitles"
                    )
                    StudioToolCard(
                        title = if (plan == PlanTier.PREMIUM) "Premium Active" else "Upgrade Plan",
                        subtitle = if (plan == PlanTier.PREMIUM) "All tools unlocked" else "Unlock >5m videos",
                        icon = Icons.Filled.WorkspacePremium,
                        accent = ElectricPurple,
                        onClick = onOpenPlans,
                        modifier = Modifier.weight(1f),
                        testTag = "tool_plans"
                    )
                }
            }
        }

        // Recent Projects Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Projects",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                if (projects.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clickable(onClick = onOpenAllProjects)
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("dashboard_view_all_projects"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "View all",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (projects.isEmpty()) {
            item {
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Upload a video from your device or start a script project to generate clips, translations, subtitles, and voice-overs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        NeonGradientButton(
                            text = "Create First Project",
                            icon = Icons.Filled.Add,
                            onClick = onNewProject,
                            testTag = "empty_create_project_btn"
                        )
                    }
                }
            }
        } else {
            items(projects.take(3), key = { it.id }) { project ->
                NeonGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recent_project_${project.id}"),
                    onClick = { onOpenProject(project.id, StudioToolTab.MANUAL_EDITOR) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = project.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(status = project.projectStatus)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TimecodeChip(formatTimecode(project.durationMs))
                            TimecodeChip("${project.sourceLang.displayName.take(2)} → ${project.targetLang.displayName.take(2)}", RoyalBlue)
                            TimecodeChip("${project.clipCount} clips", ElectricPurple)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    NeonGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    NeonGlassCard(
        modifier = modifier
            .heightIn(min = 92.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
