package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireOwner(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")
        check(uid == expectedUid) { "Active account changed; refusing cross-user access." }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun projectsCol(uid: String) = userDoc(uid).collection("projects")
    private fun projectDoc(uid: String, projectId: String) = projectsCol(uid).document(projectId)
    private fun clipsCol(uid: String, projectId: String) = projectDoc(uid, projectId).collection("clips")
    private fun subtitlesCol(uid: String, projectId: String) = projectDoc(uid, projectId).collection("subtitles")

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeProjects(userId: String): Flow<List<VideoProject>> = flow {
        val path = "users/$userId/projects"
        emitAll(
            projectsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(VideoProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeClips(userId: String, projectId: String): Flow<List<VideoClip>> = flow {
        val path = "users/$userId/projects/$projectId/clips"
        emitAll(
            clipsCol(userId, projectId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(VideoClip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.startMs }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeSubtitles(userId: String, projectId: String): Flow<List<SubtitleSegment>> = flow {
        val path = "users/$userId/projects/$projectId/subtitles"
        emitAll(
            subtitlesCol(userId, projectId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SubtitleSegment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.startMs }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String
    ): Result<Unit> = runMutation(OperationType.WRITE, "users/$userId") {
        val uid = requireOwner(userId)
        val docRef = userDoc(uid)
        val snapshot = docRef.get().await()
        if (!snapshot.exists()) {
            val safeName = displayName.trim().ifBlank { "SK Creator" }.take(80)
            val safeEmail = email.trim().take(120)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "email" to safeEmail,
                "plan" to PlanTier.FREE.name,
                "defaultSourceLang" to StudioLanguage.ENGLISH.name,
                "defaultTargetLang" to StudioLanguage.URDU.name,
                "preferredVoice" to VoiceStyle.STUDIO_PRO.name,
                "autoCaptionsEnabled" to true,
                "speechRate" to 1.0,
                "totalExports" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        updates: Map<String, Any>
    ): Result<Unit> = runMutation(OperationType.UPDATE, "users/$userId") {
        val uid = requireOwner(userId)
        val safeUpdates = updates.toMutableMap()
        safeUpdates["updatedAt"] = FieldValue.serverTimestamp()
        userDoc(uid).update(safeUpdates).await()
    }

    suspend fun createProject(
        userId: String,
        title: String,
        description: String,
        videoUri: String,
        videoFileName: String,
        durationMs: Long,
        sourceLanguage: StudioLanguage,
        targetLanguage: StudioLanguage,
        voiceStyle: VoiceStyle,
        captionStyle: CaptionStyle
    ): Result<String> {
        var docPath = "users/$userId/projects"
        return try {
            val uid = requireOwner(userId)
            val cleanTitle = title.trim().ifBlank { "Untitled Video" }.take(120)
            val cleanDuration = durationMs.coerceIn(0L, 14_400_000L)
            val status = if (videoUri.isNotBlank()) ProjectStatus.UPLOADED else ProjectStatus.DRAFT
            val docRef = projectsCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "description" to description.trim().take(500),
                "videoUri" to videoUri.trim().take(1000),
                "videoFileName" to videoFileName.trim().take(200),
                "durationMs" to cleanDuration,
                "sourceLanguage" to sourceLanguage.name,
                "targetLanguage" to targetLanguage.name,
                "status" to status.name,
                "trimStartMs" to 0L,
                "trimEndMs" to cleanDuration,
                "playbackSpeed" to 1.0,
                "audioMuted" to false,
                "brightness" to 0.0,
                "aspectRatio" to AspectRatioPreset.RATIO_9_16.name,
                "transcriptText" to "",
                "translatedText" to "",
                "voiceOverScript" to "",
                "voiceStyle" to voiceStyle.name,
                "captionStyle" to captionStyle.name,
                "clipCount" to 0L,
                "subtitleCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        userId: String,
        projectId: String,
        updates: Map<String, Any>
    ): Result<Unit> = runMutation(OperationType.UPDATE, "users/$userId/projects/$projectId") {
        val uid = requireOwner(userId)
        require(projectId.isNotBlank()) { "Project ID cannot be blank." }
        val payload = updates.toMutableMap()
        payload["updatedAt"] = FieldValue.serverTimestamp()
        projectDoc(uid, projectId).update(payload).await()
    }

    suspend fun deleteProject(
        userId: String,
        projectId: String
    ): Result<Unit> = runMutation(OperationType.DELETE, "users/$userId/projects/$projectId") {
        val uid = requireOwner(userId)
        require(projectId.isNotBlank()) { "Project ID cannot be blank." }
        val clips = clipsCol(uid, projectId).get().await()
        for (doc in clips.documents) {
            doc.reference.delete().await()
        }
        val subs = subtitlesCol(uid, projectId).get().await()
        for (doc in subs.documents) {
            doc.reference.delete().await()
        }
        projectDoc(uid, projectId).delete().await()
    }

    suspend fun saveClip(
        userId: String,
        projectId: String,
        title: String,
        hookSummary: String,
        startMs: Long,
        endMs: Long,
        viralScore: Int,
        origin: ClipOrigin,
        language: StudioLanguage,
        selected: Boolean = true
    ): Result<String> {
        var docPath = "users/$userId/projects/$projectId/clips"
        return try {
            val uid = requireOwner(userId)
            val safeStart = startMs.coerceIn(0L, 14_400_000L)
            val safeEnd = endMs.coerceIn(safeStart, 14_400_000L)
            val docRef = clipsCol(uid, projectId).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "title" to title.trim().ifBlank { "Clip" }.take(120),
                "hookSummary" to hookSummary.trim().take(500),
                "startMs" to safeStart,
                "endMs" to safeEnd,
                "viralScore" to viralScore.coerceIn(0, 100).toLong(),
                "origin" to origin.name,
                "language" to language.name,
                "selected" to selected,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            projectDoc(uid, projectId).update(
                mapOf(
                    "clipCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateClipSelection(
        userId: String,
        projectId: String,
        clipId: String,
        selected: Boolean
    ): Result<Unit> = runMutation(OperationType.UPDATE, "users/$userId/projects/$projectId/clips/$clipId") {
        val uid = requireOwner(userId)
        clipsCol(uid, projectId).document(clipId).update(
            mapOf(
                "selected" to selected,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteClip(
        userId: String,
        projectId: String,
        clipId: String,
        newClipCount: Long
    ): Result<Unit> = runMutation(OperationType.DELETE, "users/$userId/projects/$projectId/clips/$clipId") {
        val uid = requireOwner(userId)
        clipsCol(uid, projectId).document(clipId).delete().await()
        projectDoc(uid, projectId).update(
            mapOf(
                "clipCount" to newClipCount.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun replaceSubtitles(
        userId: String,
        projectId: String,
        segments: List<SubtitleSegment>
    ): Result<Unit> = runMutation(OperationType.WRITE, "users/$userId/projects/$projectId/subtitles") {
        val uid = requireOwner(userId)
        val existing = subtitlesCol(uid, projectId).get().await()
        for (doc in existing.documents) {
            doc.reference.delete().await()
        }
        val bounded = segments.take(500)
        bounded.forEachIndexed { idx, seg ->
            val safeStart = seg.startMs.coerceIn(0L, 14_400_000L)
            val safeEnd = seg.endMs.coerceIn(safeStart, 14_400_000L)
            val docRef = subtitlesCol(uid, projectId).document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "index" to idx.toLong(),
                    "startMs" to safeStart,
                    "endMs" to safeEnd,
                    "originalText" to seg.originalText.trim().take(1000),
                    "translatedText" to seg.translatedText.trim().take(1000),
                    "language" to seg.cueLanguage.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        projectDoc(uid, projectId).update(
            mapOf(
                "subtitleCount" to bounded.size.toLong(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun saveSubtitle(
        userId: String,
        projectId: String,
        subtitleId: String?,
        index: Long,
        startMs: Long,
        endMs: Long,
        originalText: String,
        translatedText: String,
        language: StudioLanguage,
        currentCount: Long
    ): Result<Unit> = runMutation(OperationType.WRITE, "users/$userId/projects/$projectId/subtitles") {
        val uid = requireOwner(userId)
        val safeStart = startMs.coerceIn(0L, 14_400_000L)
        val safeEnd = endMs.coerceIn(safeStart, 14_400_000L)
        if (subtitleId.isNullOrBlank()) {
            val docRef = subtitlesCol(uid, projectId).document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "index" to index.coerceIn(0L, 5000L),
                    "startMs" to safeStart,
                    "endMs" to safeEnd,
                    "originalText" to originalText.trim().take(1000),
                    "translatedText" to translatedText.trim().take(1000),
                    "language" to language.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            projectDoc(uid, projectId).update(
                mapOf(
                    "subtitleCount" to (currentCount + 1L).coerceAtMost(5000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            subtitlesCol(uid, projectId).document(subtitleId).update(
                mapOf(
                    "index" to index.coerceIn(0L, 5000L),
                    "startMs" to safeStart,
                    "endMs" to safeEnd,
                    "originalText" to originalText.trim().take(1000),
                    "translatedText" to translatedText.trim().take(1000),
                    "language" to language.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun deleteSubtitle(
        userId: String,
        projectId: String,
        subtitleId: String,
        newCount: Long
    ): Result<Unit> = runMutation(OperationType.DELETE, "users/$userId/projects/$projectId/subtitles/$subtitleId") {
        val uid = requireOwner(userId)
        subtitlesCol(uid, projectId).document(subtitleId).delete().await()
        projectDoc(uid, projectId).update(
            mapOf(
                "subtitleCount" to newCount.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private suspend fun runMutation(
        op: OperationType,
        path: String,
        block: suspend () -> Unit
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
