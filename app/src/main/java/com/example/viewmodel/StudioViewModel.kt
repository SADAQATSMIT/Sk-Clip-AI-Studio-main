package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AspectRatioPreset
import com.example.data.model.CaptionStyle
import com.example.data.model.ClipOrigin
import com.example.data.model.PlanTier
import com.example.data.model.ProjectStatus
import com.example.data.model.StudioLanguage
import com.example.data.model.SubtitleSegment
import com.example.data.model.UserProfile
import com.example.data.model.VideoClip
import com.example.data.model.VideoProject
import com.example.data.model.VoiceStyle
import com.example.data.repository.StudioAiRepository
import com.example.data.repository.StudioRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val label: String) : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val repository: StudioRepository,
    private val aiRepository: StudioAiRepository,
    val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String
) : ViewModel() {

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _aiState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiState: StateFlow<AiTaskState> = _aiState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> handleStreamFailure(error, "Failed to load profile") { emit(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val projectsState: StateFlow<UiState<List<VideoProject>>> = repository.observeProjects(currentUserId)
        .map<List<VideoProject>, UiState<List<VideoProject>>> { UiState.Success(it) }
        .catch { error -> handleStreamFailure(error, "Failed to load projects") { emit(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val activeClipsState: StateFlow<UiState<List<VideoClip>>> = _selectedProjectId
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeClips(currentUserId, pid)
                .map<List<VideoClip>, UiState<List<VideoClip>>> { UiState.Success(it) }
                .catch { error -> handleStreamFailure(error, "Failed to load clips") { emit(it) } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val activeSubtitlesState: StateFlow<UiState<List<SubtitleSegment>>> = _selectedProjectId
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeSubtitles(currentUserId, pid)
                .map<List<SubtitleSegment>, UiState<List<SubtitleSegment>>> { UiState.Success(it) }
                .catch { error -> handleStreamFailure(error, "Failed to load subtitles") { emit(it) } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, userDisplayName, userEmail)
                .onFailure { Log.e(TAG, "Unable to bootstrap profile", it) }
        }
    }

    fun currentPlan(): PlanTier {
        val state = userProfile.value
        return if (state is UiState.Success) state.data?.planTier ?: PlanTier.FREE else PlanTier.FREE
    }

    fun currentProfile(): UserProfile? {
        val state = userProfile.value
        return if (state is UiState.Success) state.data else null
    }

    fun activeProject(): VideoProject? {
        val id = _selectedProjectId.value ?: return null
        val list = (projectsState.value as? UiState.Success)?.data ?: return null
        return list.firstOrNull { it.id == id }
    }

    fun selectProject(projectId: String?) {
        _selectedProjectId.value = projectId
        _aiState.value = AiTaskState.Idle
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearAiState() {
        _aiState.value = AiTaskState.Idle
    }

    fun createProject(
        title: String,
        description: String,
        videoUri: String,
        videoFileName: String,
        durationMs: Long,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage,
        onCreated: (String) -> Unit
    ) {
        val plan = currentPlan()
        if (durationMs > plan.maxVideoDurationMs) {
            _feedbackMessage.value = "Free Plan supports videos up to 5 minutes. Switch to Premium Studio for longer videos."
            return
        }
        viewModelScope.launch {
            val profile = currentProfile()
            val result = repository.createProject(
                userId = currentUserId,
                title = title,
                description = description,
                videoUri = videoUri,
                videoFileName = videoFileName,
                durationMs = durationMs,
                sourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                voiceStyle = profile?.voiceStyle ?: VoiceStyle.STUDIO_PRO,
                captionStyle = CaptionStyle.BASIC
            )
            result.onSuccess { newId ->
                _selectedProjectId.value = newId
                _feedbackMessage.value = "Project created in SK Clip AI Studio."
                onCreated(newId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to create project."
            }
        }
    }

    fun attachVideoToProject(
        projectId: String,
        videoUri: String,
        videoFileName: String,
        durationMs: Long
    ) {
        val plan = currentPlan()
        if (durationMs > plan.maxVideoDurationMs) {
            _feedbackMessage.value = "Free Plan supports videos up to 5 minutes. Upgrade to Premium Studio to edit longer videos."
            return
        }
        viewModelScope.launch {
            repository.updateProject(
                userId = currentUserId,
                projectId = projectId,
                updates = mapOf(
                    "videoUri" to videoUri.take(1000),
                    "videoFileName" to videoFileName.take(200),
                    "durationMs" to durationMs.coerceIn(0L, 14_400_000L),
                    "trimStartMs" to 0L,
                    "trimEndMs" to durationMs.coerceIn(0L, 14_400_000L),
                    "status" to ProjectStatus.UPLOADED.name
                )
            ).onSuccess {
                _feedbackMessage.value = "Video attached: $videoFileName"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not attach video."
            }
        }
    }

    fun saveEditorChanges(
        projectId: String,
        trimStartMs: Long,
        trimEndMs: Long,
        playbackSpeed: Double,
        audioMuted: Boolean,
        brightness: Double,
        aspectRatio: AspectRatioPreset,
        captionStyle: CaptionStyle
    ) {
        val plan = currentPlan()
        val effectiveRatio = if (aspectRatio.premiumOnly && plan == PlanTier.FREE) {
            _feedbackMessage.value = "1:1 Square preset requires Premium Studio."
            return
        } else aspectRatio
        val effectiveCaption = if (captionStyle.premiumOnly && plan == PlanTier.FREE) {
            _feedbackMessage.value = "${captionStyle.displayName} captions require Premium Studio."
            return
        } else captionStyle

        viewModelScope.launch {
            repository.updateProject(
                userId = currentUserId,
                projectId = projectId,
                updates = mapOf(
                    "trimStartMs" to trimStartMs.coerceAtLeast(0L),
                    "trimEndMs" to trimEndMs.coerceAtLeast(trimStartMs),
                    "playbackSpeed" to playbackSpeed.coerceIn(0.25, 3.0),
                    "audioMuted" to audioMuted,
                    "brightness" to brightness.coerceIn(-1.0, 1.0),
                    "aspectRatio" to effectiveRatio.name,
                    "captionStyle" to effectiveCaption.name,
                    "status" to ProjectStatus.READY.name
                )
            ).onSuccess {
                _feedbackMessage.value = "Timeline edits saved."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save edits."
            }
        }
    }

    fun markProjectExported(projectId: String) {
        viewModelScope.launch {
            repository.updateProject(
                userId = currentUserId,
                projectId = projectId,
                updates = mapOf("status" to ProjectStatus.EXPORTED.name)
            ).onSuccess {
                val currentExports = currentProfile()?.totalExports ?: 0L
                repository.updateUserProfile(currentUserId, mapOf("totalExports" to (currentExports + 1L)))
                _feedbackMessage.value = "Project marked as exported."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Export status update failed."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(currentUserId, projectId)
                .onSuccess {
                    if (_selectedProjectId.value == projectId) _selectedProjectId.value = null
                    _feedbackMessage.value = "Project deleted."
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Failed to delete project."
                }
        }
    }

    fun saveTranscript(
        projectId: String,
        transcriptText: String,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage
    ) {
        viewModelScope.launch {
            repository.updateProject(
                userId = currentUserId,
                projectId = projectId,
                updates = mapOf(
                    "transcriptText" to transcriptText.take(20000),
                    "sourceLanguage" to sourceLanguage.name,
                    "targetLanguage" to targetLanguage.name
                )
            ).onSuccess {
                _feedbackMessage.value = "Transcript & languages saved."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save transcript."
            }
        }
    }

    fun runAutoAiClips(project: VideoProject, transcriptHint: String) {
        val plan = currentPlan()
        val existingCount = (activeClipsState.value as? UiState.Success)?.data?.size ?: 0
        val remaining = (plan.maxClipsPerProject - existingCount).coerceAtLeast(0)
        if (remaining <= 0) {
            _aiState.value = AiTaskState.Error("Free Plan allows up to ${plan.maxClipsPerProject} clips per project. Upgrade to Premium Studio for unlimited clips.")
            return
        }
        val toGenerate = if (plan == PlanTier.FREE) remaining.coerceAtMost(3) else 5

        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Analyzing highlights with Gemini AI...")
            try {
                val effectiveTranscript = transcriptHint.ifBlank { project.transcriptText.ifBlank { project.description } }
                val drafts = aiRepository.generateAutoClips(
                    projectTitle = project.title,
                    transcriptOrNotes = effectiveTranscript,
                    durationMs = if (project.durationMs > 0L) project.durationMs else 90_000L,
                    targetLanguage = project.targetLang,
                    maxClips = toGenerate
                )
                drafts.forEach { draft ->
                    repository.saveClip(
                        userId = currentUserId,
                        projectId = project.id,
                        title = draft.title,
                        hookSummary = draft.hookSummary,
                        startMs = draft.startMs,
                        endMs = draft.endMs,
                        viralScore = draft.viralScore,
                        origin = ClipOrigin.AUTO_AI,
                        language = project.targetLang,
                        selected = true
                    )
                }
                repository.updateProject(
                    userId = currentUserId,
                    projectId = project.id,
                    updates = mapOf("status" to ProjectStatus.READY.name)
                )
                _aiState.value = AiTaskState.Success("Generated ${drafts.size} AI clip suggestions.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Auto AI clip generation timed out", e)
                _aiState.value = AiTaskState.Error("AI clipping timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto AI clip generation failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "AI clip generation failed.")
            }
        }
    }

    fun addManualClip(project: VideoProject, title: String, startMs: Long, endMs: Long) {
        val plan = currentPlan()
        val currentCount = (activeClipsState.value as? UiState.Success)?.data?.size ?: 0
        if (currentCount >= plan.maxClipsPerProject) {
            _feedbackMessage.value = "Free Plan allows up to ${plan.maxClipsPerProject} clips. Upgrade to Premium Studio for more."
            return
        }
        viewModelScope.launch {
            repository.saveClip(
                userId = currentUserId,
                projectId = project.id,
                title = title.ifBlank { "Manual Clip" },
                hookSummary = "Custom manual cut",
                startMs = startMs,
                endMs = endMs.coerceAtLeast(startMs + 1000L),
                viralScore = 80,
                origin = ClipOrigin.MANUAL,
                language = project.sourceLang,
                selected = true
            ).onSuccess {
                _feedbackMessage.value = "Manual clip added."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save manual clip."
            }
        }
    }

    fun toggleClipSelection(projectId: String, clip: VideoClip) {
        viewModelScope.launch {
            repository.updateClipSelection(currentUserId, projectId, clip.id, !clip.selected)
        }
    }

    fun deleteClip(projectId: String, clipId: String) {
        val currentCount = (activeClipsState.value as? UiState.Success)?.data?.size ?: 1
        viewModelScope.launch {
            repository.deleteClip(currentUserId, projectId, clipId, (currentCount - 1L).coerceAtLeast(0L))
                .onSuccess { _feedbackMessage.value = "Clip removed." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to remove clip." }
        }
    }

    fun runAiTranslation(
        project: VideoProject,
        sourceText: String,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage
    ) {
        if (sourceText.isBlank()) {
            _aiState.value = AiTaskState.Error("Enter or dictate source text before translating.")
            return
        }
        val plan = currentPlan()
        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Translating to ${targetLanguage.displayName}...")
            try {
                val translated = aiRepository.translateScript(
                    sourceText = sourceText,
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    fullVideoMode = (plan == PlanTier.PREMIUM)
                )
                repository.updateProject(
                    userId = currentUserId,
                    projectId = project.id,
                    updates = mapOf(
                        "transcriptText" to sourceText.take(20000),
                        "translatedText" to translated.take(20000),
                        "sourceLanguage" to sourceLanguage.name,
                        "targetLanguage" to targetLanguage.name,
                        "status" to ProjectStatus.READY.name
                    )
                )
                val truncatedNotice = if (plan == PlanTier.FREE && sourceText.length > 600) {
                    " (Free preview: first 600 chars)"
                } else ""
                _aiState.value = AiTaskState.Success("Translated to ${targetLanguage.displayName}$truncatedNotice.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Translation timed out", e)
                _aiState.value = AiTaskState.Error("Translation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Translation failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Translation failed.")
            }
        }
    }

    fun runAiVoiceOverScript(
        project: VideoProject,
        sourceText: String,
        targetLanguage: StudioLanguage,
        voiceStyle: VoiceStyle
    ) {
        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Writing ${voiceStyle.displayName} script...")
            try {
                val script = aiRepository.generateVoiceOverScript(
                    projectTitle = project.title,
                    sourceText = sourceText.ifBlank { project.translatedText.ifBlank { project.transcriptText } },
                    targetLanguage = targetLanguage,
                    voiceStyle = voiceStyle,
                    durationMs = if (project.durationMs > 0L) project.durationMs else 45_000L
                )
                repository.updateProject(
                    userId = currentUserId,
                    projectId = project.id,
                    updates = mapOf(
                        "voiceOverScript" to script.take(20000),
                        "voiceStyle" to voiceStyle.name,
                        "targetLanguage" to targetLanguage.name
                    )
                )
                _aiState.value = AiTaskState.Success("Voice-over script ready for playback.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice-over generation timed out", e)
                _aiState.value = AiTaskState.Error("Voice-over generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice-over generation failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Voice-over generation failed.")
            }
        }
    }

    fun saveVoiceOverScript(projectId: String, script: String, voiceStyle: VoiceStyle) {
        viewModelScope.launch {
            repository.updateProject(
                userId = currentUserId,
                projectId = projectId,
                updates = mapOf(
                    "voiceOverScript" to script.take(20000),
                    "voiceStyle" to voiceStyle.name
                )
            ).onSuccess {
                _feedbackMessage.value = "Voice-over script saved."
            }
        }
    }

    fun runAiSubtitles(project: VideoProject, script: String) {
        val clean = script.trim().ifBlank { project.transcriptText.trim() }
        if (clean.isBlank()) {
            _aiState.value = AiTaskState.Error("Add a transcript first to generate timestamped subtitles.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiTaskState.Running("Generating timestamped subtitles...")
            try {
                val cues = aiRepository.generateSubtitles(
                    transcript = clean,
                    durationMs = if (project.durationMs > 0L) project.durationMs else 30_000L,
                    sourceLanguage = project.sourceLang,
                    targetLanguage = project.targetLang
                )
                repository.replaceSubtitles(currentUserId, project.id, cues)
                    .onSuccess {
                        _aiState.value = AiTaskState.Success("Generated ${cues.size} subtitle cues.")
                    }
                    .onFailure {
                        _aiState.value = AiTaskState.Error(it.localizedMessage ?: "Could not save subtitle cues.")
                    }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Subtitle generation timed out", e)
                _aiState.value = AiTaskState.Error("Subtitle generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Subtitle generation failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Subtitle generation failed.")
            }
        }
    }

    fun saveSubtitleCue(
        project: VideoProject,
        subtitleId: String?,
        startMs: Long,
        endMs: Long,
        originalText: String,
        translatedText: String
    ) {
        val currentCount = (activeSubtitlesState.value as? UiState.Success)?.data?.size?.toLong() ?: 0L
        viewModelScope.launch {
            repository.saveSubtitle(
                userId = currentUserId,
                projectId = project.id,
                subtitleId = subtitleId,
                index = currentCount,
                startMs = startMs,
                endMs = endMs,
                originalText = originalText,
                translatedText = translatedText,
                language = project.targetLang,
                currentCount = currentCount
            ).onSuccess {
                _feedbackMessage.value = if (subtitleId == null) "Subtitle cue added." else "Subtitle cue updated."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not save subtitle cue."
            }
        }
    }

    fun deleteSubtitleCue(projectId: String, subtitleId: String) {
        val currentCount = (activeSubtitlesState.value as? UiState.Success)?.data?.size?.toLong() ?: 1L
        viewModelScope.launch {
            repository.deleteSubtitle(currentUserId, projectId, subtitleId, (currentCount - 1L).coerceAtLeast(0L))
        }
    }

    fun updatePlan(newPlan: PlanTier) {
        viewModelScope.launch {
            repository.updateUserProfile(currentUserId, mapOf("plan" to newPlan.name))
                .onSuccess {
                    _feedbackMessage.value = "Switched to ${newPlan.displayName}."
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Could not update plan."
                }
        }
    }

    fun updateUserSettings(
        displayName: String,
        defaultSourceLang: StudioLanguage,
        defaultTargetLang: StudioLanguage,
        preferredVoice: VoiceStyle,
        autoCaptionsEnabled: Boolean,
        speechRate: Double
    ) {
        viewModelScope.launch {
            repository.updateUserProfile(
                currentUserId,
                mapOf(
                    "displayName" to displayName.trim().ifBlank { "SK Creator" }.take(80),
                    "defaultSourceLang" to defaultSourceLang.name,
                    "defaultTargetLang" to defaultTargetLang.name,
                    "preferredVoice" to preferredVoice.name,
                    "autoCaptionsEnabled" to autoCaptionsEnabled,
                    "speechRate" to speechRate.coerceIn(0.5, 2.0)
                )
            ).onSuccess {
                _feedbackMessage.value = "Studio settings saved."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not save settings."
            }
        }
    }

    private suspend fun handleStreamFailure(
        error: Throwable,
        fallbackMessage: String,
        emitError: suspend (UiState.Error) -> Unit
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallbackMessage, rootError)
        emitError(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
    }
}
