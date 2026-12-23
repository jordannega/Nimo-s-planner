package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StudyPlanRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth
    private val dateRegex = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private val idRegex = Regex("^[a-zA-Z0-9_\\-]+$")

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun subjectRoot(uid: String, subjectId: String): DocumentReference =
        db.collection("users").document(uid).collection("subjects").document(subjectId)

    private fun subjectsCol(uid: String): CollectionReference =
        db.collection("users").document(uid).collection("subjects")

    private fun sectionsCol(uid: String, subjectId: String): CollectionReference =
        subjectRoot(uid, subjectId).collection("sections")

    private fun topicProgressCol(uid: String, subjectId: String): CollectionReference =
        if (subjectId == BUILT_IN_CALCULUS_ID) {
            db.collection("users").document(uid).collection("topicProgress")
        } else {
            subjectRoot(uid, subjectId).collection("topicProgress")
        }

    private fun customTopicsCol(uid: String, subjectId: String): CollectionReference =
        if (subjectId == BUILT_IN_CALCULUS_ID) {
            db.collection("users").document(uid).collection("customTopics")
        } else {
            subjectRoot(uid, subjectId).collection("customTopics")
        }

    private fun errorLogsCol(uid: String, subjectId: String): CollectionReference =
        if (subjectId == BUILT_IN_CALCULUS_ID) {
            db.collection("users").document(uid).collection("errorLogs")
        } else {
            subjectRoot(uid, subjectId).collection("errorLogs")
        }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, operation, path)
            }
            throw error
        }

    fun observeCustomSubjects(): Flow<List<StudySubject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/subjects"
        emitAll(
            subjectsCol(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SubjectDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                        .map { it.toStudySubject() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeSections(subjectId: String): Flow<List<CurriculumSection>> {
        if (subjectId == BUILT_IN_CALCULUS_ID) {
            return flowOf(CalculusCurriculum.sections)
        }
        return flow {
            val uid = requireUserId()
            val path = "users/$uid/subjects/$subjectId/sections"
            emitAll(
                sectionsCol(uid, subjectId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SubjectSectionDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                            .sortedBy { it.order }
                            .map { it.toCurriculumSection() }
                    }
                    .logFirestoreErrors(uid, OperationType.LIST, path)
            )
        }
    }

    fun observeTopicProgress(subjectId: String): Flow<Map<String, TopicProgressDoc>> = flow {
        val uid = requireUserId()
        val col = topicProgressCol(uid, subjectId)
        emitAll(
            col.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TopicProgressDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.id }
                }
                .logFirestoreErrors(uid, OperationType.LIST, col.path)
        )
    }

    fun observeCustomTopics(subjectId: String): Flow<List<CustomTopicDoc>> = flow {
        val uid = requireUserId()
        val col = customTopicsCol(uid, subjectId)
        emitAll(
            col.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomTopicDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, col.path)
        )
    }

    fun observeErrorLogs(subjectId: String): Flow<List<ErrorLogDoc>> = flow {
        val uid = requireUserId()
        val col = errorLogsCol(uid, subjectId)
        emitAll(
            col.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ErrorLogDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, col.path)
        )
    }

    /** Creates a new subject and all its sections atomically via WriteBatch. Returns the created subjectId. */
    suspend fun createSubjectWithSections(plan: GeneratedSubjectPlan): Result<String> {
        val uidOrPlaceholder = auth.currentUser?.uid ?: "unauthenticated"
        var docPath = "users/$uidOrPlaceholder/subjects"
        return try {
            val uid = requireUserId()
            val subjectRef = subjectsCol(uid).document()
            val subjectId = subjectRef.id
            docPath = subjectRef.path

            val batch = db.batch()
            val subjectPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to plan.name.trim().take(40),
                "subtitle" to plan.subtitle.trim().take(30),
                "accentHex" to plan.accentHex,
                "sourceLabel" to plan.sourceLabel.trim().take(60).ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(subjectRef, subjectPayload)

            plan.sections.forEachIndexed { secIdx, section ->
                val secId = "sec-${secIdx + 1}"
                val secRef = sectionsCol(uid, subjectId).document(secId)
                val topicIds = section.topics.indices.map { tIdx -> "t_${secIdx + 1}_${tIdx + 1}" }
                val topicTitles = section.topics.map { it.trim().take(180).ifBlank { "Topic" } }
                val secPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "order" to secIdx,
                    "title" to section.title.trim().take(80),
                    "tag" to section.tag.trim().take(24),
                    "colorHex" to section.colorHex,
                    "side" to section.side.name,
                    "note" to section.note.trim().take(400).ifBlank { null },
                    "topicIds" to topicIds,
                    "topicTitles" to topicTitles,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(secRef, secPayload)
            }

            batch.commit().await()
            Result.success(subjectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /** Deletes a user-created subject and all its subcollections cleanly. */
    suspend fun deleteSubject(subjectId: String): Result<Unit> {
        val uidOrPlaceholder = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "users/$uidOrPlaceholder/subjects/$subjectId"
        return try {
            val uid = requireUserId()
            require(subjectId != BUILT_IN_CALCULUS_ID) { "Built-in Calculus Plan cannot be deleted." }
            require(idRegex.matches(subjectId)) { "Invalid subject ID" }

            val refsToDelete = mutableListOf<DocumentReference>()
            listOf("sections", "topicProgress", "customTopics", "errorLogs").forEach { sub ->
                val snap = subjectRoot(uid, subjectId).collection(sub).get().await()
                snap.documents.forEach { refsToDelete.add(it.reference) }
            }
            refsToDelete.add(subjectRoot(uid, subjectId))

            refsToDelete.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /** Atomically creates or updates a curriculum topic's progress, preserving createdAt and note. */
    suspend fun upsertTopicProgress(
        subjectId: String,
        docId: String,
        completed: Boolean? = null,
        confidence: ConfidenceLevel? = null,
        note: String? = null,
        updateNote: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/topicProgress/$docId"
        return try {
            val uid = requireUserId()
            require(idRegex.matches(docId) && docId.length <= 128) { "Invalid topic ID" }
            val cleanNote = note?.trim()?.take(4000)
            val docRef = topicProgressCol(uid, subjectId).document(docId)
            docPath = docRef.path

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    val updates = mutableMapOf<String, Any>(
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (completed != null) updates["completed"] = completed
                    if (confidence != null) updates["confidence"] = confidence.name
                    if (updateNote) updates["note"] = cleanNote ?: ""
                    tx.update(docRef, updates)
                } else {
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "completed" to (completed ?: false),
                        "confidence" to (confidence ?: ConfidenceLevel.NONE).name,
                        "note" to if (updateNote) (cleanNote ?: "") else null,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    tx.set(docRef, payload)
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCustomTopic(subjectId: String, sectionId: String, title: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customTopics"
        return try {
            val uid = requireUserId()
            val trimmed = title.trim()
            require(idRegex.matches(sectionId)) { "Invalid section ID" }
            require(trimmed.isNotEmpty() && trimmed.length <= 200) { "Title must be 1–200 characters" }

            val docRef = customTopicsCol(uid, subjectId).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "sectionId" to sectionId,
                "title" to trimmed,
                "completed" to false,
                "confidence" to ConfidenceLevel.NONE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCustomTopic(
        subjectId: String,
        topicId: String,
        completed: Boolean? = null,
        confidence: ConfidenceLevel? = null,
        note: String? = null,
        updateNote: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customTopics/$topicId"
        return try {
            val uid = requireUserId()
            require(topicId.isNotBlank()) { "Topic ID required" }
            val docRef = customTopicsCol(uid, subjectId).document(topicId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (completed != null) updates["completed"] = completed
            if (confidence != null) updates["confidence"] = confidence.name
            if (updateNote) updates["note"] = (note?.trim()?.take(4000) ?: "")
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomTopic(subjectId: String, topicId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customTopics/$topicId"
        return try {
            val uid = requireUserId()
            require(topicId.isNotBlank()) { "Topic ID required" }
            val docRef = customTopicsCol(uid, subjectId).document(topicId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addErrorLog(
        subjectId: String,
        chapter: String,
        problem: String,
        mistakeType: String,
        dueDate: String,
        notes: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/errorLogs"
        return try {
            val uid = requireUserId()
            val cleanChapter = chapter.trim().take(100)
            val cleanProblem = problem.trim().take(100)
            val cleanNotes = notes.trim().take(2000)
            require(cleanChapter.isNotEmpty()) { "Chapter is required" }
            require(cleanProblem.isNotEmpty()) { "Problem reference is required" }
            require(mistakeType in CalculusCurriculum.mistakeTypes) { "Invalid mistake type" }
            require(dateRegex.matches(dueDate)) { "Due date must be YYYY-MM-DD" }

            val docRef = errorLogsCol(uid, subjectId).document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "chapter" to cleanChapter,
                "problem" to cleanProblem,
                "mistakeType" to mistakeType,
                "dueDate" to dueDate,
                "notes" to cleanNotes.ifEmpty { null },
                "resolved" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleErrorResolved(subjectId: String, logId: String, resolved: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/errorLogs/$logId"
        return try {
            val uid = requireUserId()
            require(logId.isNotBlank()) { "Log ID required" }
            val docRef = errorLogsCol(uid, subjectId).document(logId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "resolved" to resolved,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteErrorLog(subjectId: String, logId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/errorLogs/$logId"
        return try {
            val uid = requireUserId()
            require(logId.isNotBlank()) { "Log ID required" }
            val docRef = errorLogsCol(uid, subjectId).document(logId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resetAllProgress(
        subjectId: String,
        progressIds: List<String>,
        customTopicIds: List<String>
    ): Result<Unit> {
        val uidOrPlaceholder = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidOrPlaceholder/topicProgress"
        return try {
            val uid = requireUserId()
            val ops = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
            val resetMap = mapOf<String, Any>(
                "completed" to false,
                "confidence" to ConfidenceLevel.NONE.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            progressIds.forEach { docId ->
                ops.add(topicProgressCol(uid, subjectId).document(docId) to resetMap)
            }
            customTopicIds.forEach { docId ->
                ops.add(customTopicsCol(uid, subjectId).document(docId) to resetMap)
            }
            ops.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, map) -> batch.update(ref, map) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun buildExportJson(
        subject: StudySubject,
        sections: List<CurriculumSection>,
        topicProgress: Map<String, TopicProgressDoc>,
        customTopics: List<CustomTopicDoc>,
        errorLogs: List<ErrorLogDoc>
    ): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        val sectionsJson = JSONArray()
        sections.forEach { sec ->
            sectionsJson.put(
                JSONObject().apply {
                    put("id", sec.id)
                    put("title", sec.title)
                    put("tag", sec.tag)
                    put("note", sec.note)
                    put("topics", JSONArray(sec.topics.map { it.title }))
                }
            )
        }

        val checkedJson = JSONObject()
        val confidenceJson = JSONObject()
        val notesJson = JSONObject()
        topicProgress.forEach { (docId, doc) ->
            checkedJson.put(docId, doc.completed)
            confidenceJson.put(docId, doc.confidence)
            if (!doc.note.isNullOrBlank()) notesJson.put(docId, doc.note)
        }

        val customJson = JSONArray()
        customTopics.forEach { ct ->
            customJson.put(
                JSONObject().apply {
                    put("sectionId", ct.sectionId)
                    put("title", ct.title)
                    put("completed", ct.completed)
                    put("confidence", ct.confidence)
                    if (!ct.note.isNullOrBlank()) put("note", ct.note)
                }
            )
        }

        val errorsJson = JSONArray()
        errorLogs.forEach { err ->
            errorsJson.put(
                JSONObject().apply {
                    put("chapter", err.chapter)
                    put("problem", err.problem)
                    put("mistakeType", err.mistakeType)
                    put("dueDate", err.dueDate)
                    put("notes", err.notes ?: "")
                    put("resolved", err.resolved)
                }
            )
        }

        return JSONObject().apply {
            put("app", "Study Plan Studio")
            put("subject", subject.name)
            put("subtitle", subject.subtitle)
            put("exportedAt", iso)
            put("sections", sectionsJson)
            put("checked", checkedJson)
            put("confidence", confidenceJson)
            put("notes", notesJson)
            put("customTopics", customJson)
            put("errorLogs", errorsJson)
        }.toString(2)
    }
}
