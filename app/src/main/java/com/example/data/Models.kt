package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class OutputMode(
    val label: String,
    val shortLabel: String,
    val hint: String
) {
    AUTO(
        label = "Auto Detect",
        shortLabel = "Auto",
        hint = "Understands your intent and picks the best format"
    ),
    CLEAN_NOTE(
        label = "Clean Note",
        shortLabel = "Note",
        hint = "Removes filler words and structures paragraphs clearly"
    ),
    ACTION_ITEMS(
        label = "Action Items",
        shortLabel = "Tasks",
        hint = "Extracts concrete tasks, owners, and next steps"
    ),
    EMAIL(
        label = "Email Draft",
        shortLabel = "Email",
        hint = "Ready-to-send email with subject line and polish"
    ),
    MESSAGE(
        label = "Quick Message",
        shortLabel = "Chat",
        hint = "Crisp Slack, text, or DM ready to paste and send"
    ),
    SUMMARY(
        label = "Summary",
        shortLabel = "Brief",
        hint = "Distills key takeaways into an executive brief"
    ),
    JOURNAL(
        label = "Journal Entry",
        shortLabel = "Journal",
        hint = "Preserves your authentic voice with reflective clarity"
    );

    companion object {
        fun fromRaw(raw: String?): OutputMode =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

enum class WritingTone(val label: String) {
    NATURAL("Natural"),
    CONCISE("Concise"),
    PROFESSIONAL("Professional"),
    WARM("Warm"),
    DIRECT("Direct");

    companion object {
        fun fromRaw(raw: String?): WritingTone =
            entries.firstOrNull { it.name == raw } ?: NATURAL
    }
}

@Keep
@IgnoreExtraProperties
data class VoiceNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val rawTranscript: String = "",
    val formattedContent: String = "",
    val detectedIntent: String = "Clean Note",
    val outputMode: String = OutputMode.AUTO.name,
    val tone: String = WritingTone.NATURAL.name,
    val customPrompt: String = "",
    val actionItems: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val durationSeconds: Long = 0L,
    val wordCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedMode: OutputMode get() = OutputMode.fromRaw(outputMode)
    val resolvedTone: WritingTone get() = WritingTone.fromRaw(tone)
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val defaultMode: String = OutputMode.AUTO.name,
    val tone: String = WritingTone.NATURAL.name,
    val customVocabulary: List<String> = emptyList(),
    val customInstruction: String = "",
    val removeFillers: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedDefaultMode: OutputMode get() = OutputMode.fromRaw(defaultMode)
    val resolvedTone: WritingTone get() = WritingTone.fromRaw(tone)
}

data class FormattedNoteResult(
    val title: String,
    val rawTranscript: String,
    val formattedContent: String,
    val detectedIntent: String,
    val resolvedMode: OutputMode,
    val actionItems: List<String>,
    val tags: List<String>,
    val durationSeconds: Int
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface StudioPhase {
    data object Idle : StudioPhase
    data object Recording : StudioPhase
    data class Processing(val label: String) : StudioPhase
    data class DraftReady(val note: VoiceNote) : StudioPhase
    data class Error(val message: String) : StudioPhase
}

fun countWords(text: String): Int =
    text.trim().split(Regex("\\s+")).count { it.isNotBlank() }

fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}
