package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DivulgeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing cloud notes."
        }
        return uid
    }

    fun observeNotes(userId: String): Flow<List<VoiceNote>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/notes"
        emitAll(
            db.collection("users").document(userId).collection("notes")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VoiceNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePreferences(
        userId: String,
        displayName: String,
        defaultMode: OutputMode,
        tone: WritingTone,
        customVocabulary: List<String>,
        customInstruction: String,
        removeFillers: Boolean,
        exists: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanName = displayName.trim().take(100)
            val cleanVocab = customVocabulary.map { it.trim().take(48) }.filter { it.isNotEmpty() }.distinct().take(40)
            val cleanInstruction = customInstruction.trim().take(500)
            val docRef = db.collection("users").document(uid)

            if (exists) {
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "defaultMode" to defaultMode.name,
                    "tone" to tone.name,
                    "customVocabulary" to cleanVocab,
                    "customInstruction" to cleanInstruction,
                    "removeFillers" to removeFillers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "defaultMode" to defaultMode.name,
                    "tone" to tone.name,
                    "customVocabulary" to cleanVocab,
                    "customInstruction" to cleanInstruction,
                    "removeFillers" to removeFillers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (exists) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createNote(
        userId: String,
        result: FormattedNoteResult,
        requestedMode: OutputMode,
        tone: WritingTone,
        customPrompt: String
    ): Result<VoiceNote> {
        var docPath = "users/$userId/notes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val cleanTitle = result.title.trim().ifBlank { "Voice Note" }.take(160)
            val cleanRaw = result.rawTranscript.trim().take(25000)
            val cleanFormatted = result.formattedContent.trim().ifBlank { cleanRaw.ifBlank { "Empty note" } }.take(30000)
            val cleanIntent = result.detectedIntent.trim().ifBlank { requestedMode.label }.take(60)
            val cleanPrompt = customPrompt.trim().take(500).takeIf { it.isNotEmpty() }
            val cleanActions = result.actionItems.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30)
            val cleanTags = result.tags.map { it.trim().lowercase().take(32) }.filter { it.isNotEmpty() }.distinct().take(10)
            val duration = result.durationSeconds.coerceIn(0, 3600).toLong()
            val words = countWords(cleanFormatted).coerceIn(0, 20000).toLong()

            val docRef = db.collection("users").document(uid).collection("notes").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "rawTranscript" to cleanRaw,
                "formattedContent" to cleanFormatted,
                "detectedIntent" to cleanIntent,
                "outputMode" to result.resolvedMode.name,
                "tone" to tone.name,
                "customPrompt" to cleanPrompt,
                "actionItems" to cleanActions,
                "tags" to cleanTags,
                "durationSeconds" to duration,
                "wordCount" to words,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()

            Result.success(
                VoiceNote(
                    id = docRef.id,
                    userId = uid,
                    title = cleanTitle,
                    rawTranscript = cleanRaw,
                    formattedContent = cleanFormatted,
                    detectedIntent = cleanIntent,
                    outputMode = result.resolvedMode.name,
                    tone = tone.name,
                    customPrompt = cleanPrompt.orEmpty(),
                    actionItems = cleanActions,
                    tags = cleanTags,
                    durationSeconds = duration,
                    wordCount = words,
                    pinned = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateNoteContent(
        userId: String,
        noteId: String,
        title: String,
        formattedContent: String,
        detectedIntent: String,
        outputMode: OutputMode,
        tone: WritingTone,
        customPrompt: String,
        actionItems: List<String>,
        tags: List<String>,
        rawTranscript: String? = null
    ): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }

            val cleanTitle = title.trim().ifBlank { "Voice Note" }.take(160)
            val cleanFormatted = formattedContent.trim().ifBlank { "Empty note" }.take(30000)
            val cleanIntent = detectedIntent.trim().ifBlank { outputMode.label }.take(60)
            val cleanActions = actionItems.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30)
            val cleanTags = tags.map { it.trim().lowercase().take(32) }.filter { it.isNotEmpty() }.distinct().take(10)
            val words = countWords(cleanFormatted).coerceIn(0, 20000).toLong()

            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "formattedContent" to cleanFormatted,
                "detectedIntent" to cleanIntent,
                "outputMode" to outputMode.name,
                "tone" to tone.name,
                "customPrompt" to customPrompt.trim().take(500),
                "actionItems" to cleanActions,
                "tags" to cleanTags,
                "wordCount" to words,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (rawTranscript != null) {
                payload["rawTranscript"] = rawTranscript.trim().take(25000)
            }

            db.collection("users").document(uid).collection("notes").document(noteId)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePin(userId: String, noteId: String, pinned: Boolean): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            db.collection("users").document(uid).collection("notes").document(noteId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            db.collection("users").document(uid).collection("notes").document(noteId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
