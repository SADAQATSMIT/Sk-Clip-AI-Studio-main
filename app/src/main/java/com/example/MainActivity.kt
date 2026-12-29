package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOutUser
import com.example.data.model.PlanTier
import com.example.data.model.StudioLanguage
import com.example.data.repository.StudioAiRepository
import com.example.data.repository.StudioRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.NewProjectUploadDialog
import com.example.ui.screens.PlansScreen
import com.example.ui.screens.ProjectWorkspaceScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioToolTab
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SkClipStudioTheme
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VoidBlack
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class StudioNavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    PROJECTS("Projects", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_projects"),
    STUDIO("Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_studio"),
    PLANS("Plans", Icons.Filled.WorkspacePremium, Icons.Outlined.WorkspacePremium, "nav_plans"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch Intent BEFORE setContent or any ViewModel creation
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            SkClipStudioTheme {
                SkClipAppRoot()
            }
        }
    }
}

@Composable
private fun SkClipAppRoot() {
    val auth = remember { Firebase.auth }
    val authFlow = remember(auth) { auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener automatically advances root */ })
    } else {
        key(user.uid) {
            val viewModel: StudioViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        StudioViewModel(
                            repository = StudioRepository(db),
                            aiRepository = StudioAiRepository(),
                            currentUserId = user.uid,
                            userDisplayName = user.displayName ?: "SK Creator",
                            userEmail = user.email ?: ""
                        )
                    }
                }
            )
            AuthenticatedStudioShell(
                viewModel = viewModel,
                userEmail = user.email ?: ""
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    viewModel: StudioViewModel,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val clipsState by viewModel.activeClipsState.collectAsStateWithLifecycle()
    val subtitlesState by viewModel.activeSubtitlesState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val projects = (projectsState as? UiState.Success)?.data ?: emptyList()
    val clips = (clipsState as? UiState.Success)?.data ?: emptyList()
    val subtitles = (subtitlesState as? UiState.Success)?.data ?: emptyList()
    val activePlan = profile?.planTier ?: PlanTier.FREE
    val activeProject = projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()

    var currentDest by remember { mutableStateOf(StudioNavDestination.DASHBOARD) }
    var activeToolTab by remember { mutableStateOf(StudioToolTab.AUTO_CLIPS) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var openPickerHint by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val msg = feedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBrushes.surfaceBackground)
    ) {
        val isExpanded = maxWidth >= 700.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        containerColor = NavySurface.copy(alpha = 0.96f),
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        StudioNavDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = VoidBlack,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = NavySurface.copy(alpha = 0.96f),
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        StudioNavDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = VoidBlack,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 920.dp)) {
                        when (currentDest) {
                            StudioNavDestination.DASHBOARD -> DashboardScreen(
                                profile = profile,
                                projects = projects,
                                onNewProject = {
                                    openPickerHint = false
                                    showNewProjectDialog = true
                                },
                                onUploadVideo = {
                                    openPickerHint = true
                                    showNewProjectDialog = true
                                },
                                onOpenProject = { id, tab ->
                                    viewModel.selectProject(id)
                                    activeToolTab = tab
                                    currentDest = StudioNavDestination.STUDIO
                                },
                                onOpenAllProjects = { currentDest = StudioNavDestination.PROJECTS },
                                onOpenPlans = { currentDest = StudioNavDestination.PLANS },
                                onQuickToolClick = { tab ->
                                    activeToolTab = tab
                                    if (activeProject != null) {
                                        viewModel.selectProject(activeProject.id)
                                        currentDest = StudioNavDestination.STUDIO
                                    } else {
                                        openPickerHint = false
                                        showNewProjectDialog = true
                                    }
                                }
                            )

                            StudioNavDestination.PROJECTS -> ProjectsScreen(
                                projects = projects,
                                plan = activePlan,
                                onOpenNewProject = {
                                    openPickerHint = false
                                    showNewProjectDialog = true
                                },
                                onOpenProject = { id ->
                                    viewModel.selectProject(id)
                                    activeToolTab = StudioToolTab.MANUAL_EDITOR
                                    currentDest = StudioNavDestination.STUDIO
                                },
                                onDeleteProject = { viewModel.deleteProject(it) }
                            )

                            StudioNavDestination.STUDIO -> ProjectWorkspaceScreen(
                                project = activeProject,
                                clips = clips,
                                subtitles = subtitles,
                                plan = activePlan,
                                defaultSpeechRate = (profile?.speechRate ?: 1.0).toFloat(),
                                activeTab = activeToolTab,
                                aiState = aiState,
                                onSelectTab = { activeToolTab = it },
                                onBack = { currentDest = StudioNavDestination.DASHBOARD },
                                onNewProject = {
                                    openPickerHint = false
                                    showNewProjectDialog = true
                                },
                                onAttachVideo = { uri, name, dur ->
                                    activeProject?.let { viewModel.attachVideoToProject(it.id, uri, name, dur) }
                                },
                                onGenerateClips = { hint ->
                                    activeProject?.let { viewModel.runAutoAiClips(it, hint) }
                                },
                                onAddManualClip = { title, start, end ->
                                    activeProject?.let { viewModel.addManualClip(it, title, start, end) }
                                },
                                onToggleClipSelect = { clip ->
                                    activeProject?.let { viewModel.toggleClipSelection(it.id, clip) }
                                },
                                onDeleteClip = { clipId ->
                                    activeProject?.let { viewModel.deleteClip(it.id, clipId) }
                                },
                                onSaveEditor = { ts, te, spd, mute, bright, ratio, cap ->
                                    activeProject?.let {
                                        viewModel.saveEditorChanges(it.id, ts, te, spd, mute, bright, ratio, cap)
                                    }
                                },
                                onExportProject = {
                                    activeProject?.let { viewModel.markProjectExported(it.id) }
                                },
                                onTranslate = { text, src, tgt ->
                                    activeProject?.let { viewModel.runAiTranslation(it, text, src, tgt) }
                                },
                                onSaveTranscript = { text, src, tgt ->
                                    activeProject?.let { viewModel.saveTranscript(it.id, text, src, tgt) }
                                },
                                onGenerateVoiceScript = { text, lang, style ->
                                    activeProject?.let { viewModel.runAiVoiceOverScript(it, text, lang, style) }
                                },
                                onSaveVoiceScript = { script, style ->
                                    activeProject?.let { viewModel.saveVoiceOverScript(it.id, script, style) }
                                },
                                onGenerateSubtitles = { script ->
                                    activeProject?.let { viewModel.runAiSubtitles(it, script) }
                                },
                                onSaveSubtitle = { id, start, end, orig, trans ->
                                    activeProject?.let { viewModel.saveSubtitleCue(it, id, start, end, orig, trans) }
                                },
                                onDeleteSubtitle = { subId ->
                                    activeProject?.let { viewModel.deleteSubtitleCue(it.id, subId) }
                                },
                                onClearAiState = { viewModel.clearAiState() },
                                onNotify = { msg -> scope.launchSnackbar(snackbarHostState, msg) },
                                onOpenPlans = { currentDest = StudioNavDestination.PLANS }
                            )

                            StudioNavDestination.PLANS -> PlansScreen(
                                currentPlan = activePlan,
                                onSelectPlan = { viewModel.updatePlan(it) }
                            )

                            StudioNavDestination.SETTINGS -> SettingsScreen(
                                profile = profile,
                                userEmail = userEmail,
                                onSaveSettings = { name, src, tgt, voice, autoCap, rate ->
                                    viewModel.updateUserSettings(name, src, tgt, voice, autoCap, rate)
                                },
                                onOpenPlans = { currentDest = StudioNavDestination.PLANS },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectUploadDialog(
            plan = activePlan,
            defaultSourceLang = profile?.sourceLanguage ?: StudioLanguage.ENGLISH,
            defaultTargetLang = profile?.targetLanguage ?: StudioLanguage.URDU,
            launchPickerOnOpen = openPickerHint,
            onDismiss = { showNewProjectDialog = false },
            onCreate = { title, desc, uri, fileName, durationMs, srcLang, tgtLang ->
                showNewProjectDialog = false
                viewModel.createProject(
                    title = title,
                    description = desc,
                    videoUri = uri,
                    videoFileName = fileName,
                    durationMs = durationMs,
                    sourceLanguage = srcLang,
                    targetLanguage = tgtLang,
                    onCreated = {
                        activeToolTab = StudioToolTab.MANUAL_EDITOR
                        currentDest = StudioNavDestination.STUDIO
                    }
                )
            }
        )
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchSnackbar(
    host: SnackbarHostState,
    message: String
) {
    // Simple helper to surface transient feedback
    launch { host.showSnackbar(message) }
}
