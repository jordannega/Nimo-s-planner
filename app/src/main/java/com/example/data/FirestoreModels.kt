package com.example.data

import android.util.Log
import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AccentBlue
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

const val BUILT_IN_CALCULUS_ID = "calculus"

enum class ConfidenceLevel(val label: String) {
    NONE("Not Started"),
    PRACTICING("Practicing"),
    MASTERED("Mastered");

    fun next(): ConfidenceLevel = when (this) {
        NONE -> PRACTICING
        PRACTICING -> MASTERED
        MASTERED -> NONE
    }

    companion object {
        fun fromRaw(raw: String?): ConfidenceLevel =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class StudySubject(
    val id: String,
    val name: String,
    val subtitle: String,
    val accentColor: Color,
    val isBuiltIn: Boolean,
    val sourceLabel: String? = null
)

@Keep
@IgnoreExtraProperties
data class SubjectDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val subtitle: String = "",
    val accentHex: String = "#7AA2F7",
    val sourceLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toStudySubject(): StudySubject = StudySubject(
        id = id,
        name = name.ifBlank { "Subject" },
        subtitle = subtitle.ifBlank { "Study Plan" },
        accentColor = parseHexColor(accentHex, AccentBlue),
        isBuiltIn = false,
        sourceLabel = sourceLabel
    )
}

@Keep
@IgnoreExtraProperties
data class SubjectSectionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val order: Long = 0L,
    val title: String = "",
    val tag: String = "#Topic",
    val colorHex: String = "#7AA2F7",
    val side: String = "RIGHT",
    val note: String? = null,
    val topicIds: List<String> = emptyList(),
    val topicTitles: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCurriculumSection(): CurriculumSection {
        val paired = topicIds.zip(topicTitles).map { (tid, tTitle) ->
            CurriculumTopic(id = tid, title = tTitle)
        }
        return CurriculumSection(
            id = id,
            num = (order + 1L).toString(),
            title = title,
            tag = tag,
            color = parseHexColor(colorHex, AccentBlue),
            side = if (side.equals("LEFT", ignoreCase = true)) MindMapSide.LEFT else MindMapSide.RIGHT,
            note = note.orEmpty(),
            topics = paired
        )
    }
}

@Keep
@IgnoreExtraProperties
data class TopicProgressDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val completed: Boolean = false,
    val confidence: String = ConfidenceLevel.NONE.name,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomTopicDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sectionId: String = "",
    val title: String = "",
    val completed: Boolean = false,
    val confidence: String = ConfidenceLevel.NONE.name,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ErrorLogDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chapter: String = "",
    val problem: String = "",
    val mistakeType: String = "",
    val dueDate: String = "",
    val notes: String? = null,
    val resolved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun parseHexColor(hex: String?, fallback: Color): Color {
    return try {
        val clean = hex?.trim()?.removePrefix("#") ?: return fallback
        if (clean.length != 6) return fallback
        Color(android.graphics.Color.parseColor("#$clean"))
    } catch (_: Exception) {
        fallback
    }
}

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
