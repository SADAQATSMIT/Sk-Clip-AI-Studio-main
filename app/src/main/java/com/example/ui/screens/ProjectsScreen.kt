package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.readVideoMetadata
import com.example.data.model.PlanTier
import com.example.data.model.ProjectStatus
import com.example.data.model.StudioLanguage
import com.example.data.model.VideoProject
import com.example.data.model.formatTimecode
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TimecodeChip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.launch

@Composable
fun ProjectsScreen(
    projects: List<VideoProject>,
    plan: PlanTier,
    onOpenNewProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<ProjectStatus?>(null) }
    var pendingDelete by remember { mutableStateOf<VideoProject?>(null) }

    val filtered = remember(projects, searchQuery, statusFilter) {
        projects.filter { proj ->
            val matchesQuery = searchQuery.isBlank() ||
                proj.title.contains(searchQuery, ignoreCase = true) ||
                proj.description.contains(searchQuery, ignoreCase = true)
            val matchesStatus = statusFilter == null || proj.projectStatus == statusFilter
            matchesQuery && matchesStatus
        }
    }

    val emptyPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_timeline) else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Projects & Upload",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Text(
                        text = "${projects.size} saved • ${if (plan == PlanTier.PREMIUM) "Unlimited duration" else "Up to 5 min/video"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                NeonGradientButton(
                    text = "New",
                    icon = Icons.Filled.Add,
                    onClick = onOpenNewProject,
                    testTag = "projects_new_btn"
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search projects...", color = TextMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricCyan) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = NavyBorder,
                    focusedContainerColor = NavySurface,
                    unfocusedContainerColor = NavySurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("projects_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(null to "All", ProjectStatus.UPLOADED to "Uploaded", ProjectStatus.READY to "Ready", ProjectStatus.EXPORTED to "Exported")
                    .forEach { (status, label) ->
                        val selected = statusFilter == status
                        FilterChip(
                            selected = selected,
                            onClick = { statusFilter = status },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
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

        if (filtered.isEmpty()) {
            item {
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_empty_timeline,
                            contentDescription = "Empty timeline artwork",
                            placeholder = emptyPreview,
                            error = emptyPreview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Text(
                            text = if (projects.isEmpty()) "Start your first edit" else "No matching projects",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Pick a video from your gallery using Android's secure Photo Picker or start with a script.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        NeonGradientButton(
                            text = "New Project & Upload",
                            icon = Icons.Filled.FileUpload,
                            onClick = onOpenNewProject,
                            testTag = "projects_empty_create_btn"
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { project ->
                NeonGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_card_${project.id}"),
                    onClick = { onOpenProject(project.id) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = project.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (project.videoFileName.isNotBlank()) {
                                    Text(
                                        text = project.videoFileName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { pendingDelete = project },
                                modifier = Modifier.testTag("delete_project_${project.id}")
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete project",
                                    tint = StatusError
                                )
                            }
                        }

                        if (project.description.isNotBlank()) {
                            Text(
                                text = project.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TimecodeChip(formatTimecode(project.durationMs))
                                TimecodeChip("${project.clipCount} clips", ElectricPurple)
                                TimecodeChip("${project.subtitleCount} cues", RoyalBlue)
                            }
                            StatusPill(project.projectStatus)
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { proj ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = NavySurfaceElevated,
            title = { Text("Delete project?", color = Color.White) },
            text = {
                Text(
                    "\"${proj.title}\" and all its clips and subtitles will be permanently deleted.",
                    color = TextMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProject(proj.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_project_btn")
                ) {
                    Text("Delete", color = StatusError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextPrimary)
                }
            }
        )
    }
}

@Composable
fun NewProjectUploadDialog(
    plan: PlanTier,
    defaultSourceLang: StudioLanguage,
    defaultTargetLang: StudioLanguage,
    launchPickerOnOpen: Boolean,
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        description: String,
        videoUri: String,
        videoFileName: String,
        durationMs: Long,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var sourceLang by remember { mutableStateOf(defaultSourceLang) }
    var targetLang by remember { mutableStateOf(defaultTargetLang) }
    var videoUri by remember { mutableStateOf("") }
    var videoFileName by remember { mutableStateOf("") }
    var durationMs by remember { mutableLongStateOf(90_000L) }
    var durationWarning by remember { mutableStateOf<String?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            scope.launch {
                val meta = readVideoMetadata(context, uri)
                videoUri = meta.uriString
                videoFileName = meta.fileName
                durationMs = if (meta.durationMs > 0L) meta.durationMs else 60_000L
                if (title.isBlank()) {
                    title = meta.fileName.substringBeforeLast(".").replace('_', ' ').take(80)
                }
                durationWarning = if (durationMs > plan.maxVideoDurationMs) {
                    "Video is ${formatTimecode(durationMs)} — Free Plan supports up to 5:00. Upgrade to Premium Studio to continue."
                } else null
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = NavySurface,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("New Studio Project", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text(
                            if (launchPickerOnOpen) "Upload a video & configure languages" else "Create a video or script workspace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }

                // Zero-permission Android Video Picker
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("dialog_pick_video_btn"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = NavySurfaceElevated,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        if (videoUri.isBlank()) Icons.Filled.FileUpload else Icons.Filled.VideoFile,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (videoFileName.isBlank()) "Select Video from Device" else "$videoFileName (${formatTimecode(durationMs)})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (durationWarning != null) {
                    Text(
                        text = durationWarning!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusWarning
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Project title") },
                    placeholder = { Text("e.g. AI Startup Keynote Highlight") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_project_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    label = { Text("Outline or notes (optional)") },
                    placeholder = { Text("Helps Gemini AI find better viral hooks") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = NavyBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_project_desc_input")
                )

                Text("Source Language", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LanguageSelectorRow(selected = sourceLang, onSelect = { sourceLang = it })

                Text("Translation / Target Language", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LanguageSelectorRow(selected = targetLang, onSelect = { targetLang = it })

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Text("Cancel", color = TextPrimary)
                    }
                    NeonGradientButton(
                        text = "Create Project",
                        enabled = title.isNotBlank() && durationWarning == null,
                        onClick = {
                            onCreate(title, description, videoUri, videoFileName, durationMs, sourceLang, targetLang)
                        },
                        modifier = Modifier.weight(1.3f),
                        testTag = "dialog_create_project_submit"
                    )
                }
            }
        }
    }
}
