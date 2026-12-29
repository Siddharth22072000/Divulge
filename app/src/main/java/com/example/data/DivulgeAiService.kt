package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File

private const val TAG = "DivulgeAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_AUDIO_BYTES = 18L * 1024L * 1024L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class DivulgeAiService {

    private val noteSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "A concise, memorable title (3 to 7 words)."),
            "rawTranscript" to Schema.string(description = "Accurate verbatim transcription of what the speaker said, preserving meaning."),
            "formattedContent" to Schema.string(description = "Polished, ready-to-use output tailored to what the user actually wants."),
            "detectedIntent" to Schema.string(description = "Short 1-3 word label describing the user's intent, e.g. Email Draft, Action Items, Quick Message, Clean Note, Summary, Journal Entry."),
            "resolvedMode" to Schema.enumeration(
                values = listOf("CLEAN_NOTE", "ACTION_ITEMS", "EMAIL", "MESSAGE", "SUMMARY", "JOURNAL"),
                description = "The single best OutputMode enum representing the formatted output."
            ),
            "actionItems" to Schema.array(
                items = Schema.string(),
                description = "Specific follow-up tasks mentioned by the user, or empty list if none."
            ),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "1 to 4 concise lowercase single-word topical tags without #."
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are Divulge, an ultra-sharp voice-to-writing AI engine inspired by Wispr Flow.
            Your job is to transcribe raw voice thoughts or clean up rough dictated text AND deeply understand what the user actually intends to produce.
            Rules:
            - Remove disfluencies (um, uh, ah, you know, repeated false starts) unless the user specifically requests verbatim style.
            - Honor self-corrections naturally (e.g. "meet Tuesday — actually Wednesday at 3" becomes "Wednesday at 3").
            - When mode is AUTO, infer the user's real intent:
              * Addressing someone / saying "email", "send a note to", "write to" -> EMAIL (include a crisp Subject line)
              * Quick casual reply / Slack / text / ping -> MESSAGE
              * List of tasks, reminders, errands, todos -> ACTION_ITEMS (clean bulleted list)
              * Meeting recap, article breakdown, long ramble -> SUMMARY
              * Personal reflection, feelings, day recap -> JOURNAL
              * Everything else -> CLEAN_NOTE (crisp paragraphs, light structure when helpful)
            - Never invent facts the user didn't imply.
            - Produce clean, natural, human-sounding writing with zero meta-commentary ("Here is your note:").
            - Respect any custom instruction, tone, and personal vocabulary spelling exactly.
            - Always output valid JSON matching the schema.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = noteSchema
        maxOutputTokens = 4096
        temperature = 0.4f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun transcribeAndFormatAudio(
        audioFile: File,
        durationSeconds: Int,
        mode: OutputMode,
        tone: WritingTone,
        customInstruction: String,
        preferences: UserPreferences
    ): Result<FormattedNoteResult> = try {
        require(audioFile.exists() && audioFile.length() > 0L) {
            "No audio was captured. Please try recording again."
        }
        require(audioFile.length() <= MAX_INLINE_AUDIO_BYTES) {
            "Recording exceeds the 18 MB limit. Please record a shorter clip."
        }

        val audioBytes = withContext(Dispatchers.IO) { audioFile.readBytes() }
        val promptText = buildInstructionText(
            isAudio = true,
            sourceText = null,
            mode = mode,
            tone = tone,
            customInstruction = customInstruction,
            preferences = preferences
        )
        val prompt = content {
            inlineData(audioBytes, "audio/mp4")
            text(promptText)
        }

        val jsonString = streamToJson(prompt)
        Result.success(parseFormattedResult(jsonString, durationSeconds, fallbackTranscript = ""))
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Audio transcription timed out after fallback", e)
        Result.failure(Exception("Transcription timed out. Please try a shorter recording or retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Audio transcription failed", e)
        Result.failure(Exception(e.localizedMessage ?: "Failed to transcribe voice note."))
    }

    suspend fun formatText(
        sourceText: String,
        rawTranscript: String,
        durationSeconds: Int,
        mode: OutputMode,
        tone: WritingTone,
        customInstruction: String,
        preferences: UserPreferences
    ): Result<FormattedNoteResult> = try {
        require(sourceText.isNotBlank()) { "Please enter or dictate some text first." }

        val promptText = buildInstructionText(
            isAudio = false,
            sourceText = sourceText,
            mode = mode,
            tone = tone,
            customInstruction = customInstruction,
            preferences = preferences
        )
        val prompt = content {
            text(promptText)
        }

        val jsonString = streamToJson(prompt)
        Result.success(parseFormattedResult(jsonString, durationSeconds, fallbackTranscript = rawTranscript))
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Text formatting timed out after fallback", e)
        Result.failure(Exception("Formatting timed out. Please try again."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Text formatting failed", e)
        Result.failure(Exception(e.localizedMessage ?: "Failed to format note."))
    }

    private suspend fun streamToJson(prompt: com.google.firebase.ai.type.Content): String {
        val raw = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (raw.isBlank()) {
            throw IllegalStateException("Divulge AI returned an empty response. Please try again.")
        }
        return raw
    }

    private fun buildInstructionText(
        isAudio: Boolean,
        sourceText: String?,
        mode: OutputMode,
        tone: WritingTone,
        customInstruction: String,
        preferences: UserPreferences
    ): String = buildString {
        if (isAudio) {
            appendLine("Listen carefully to the attached audio recording.")
            appendLine("1. Transcribe the speech accurately into rawTranscript.")
            appendLine("2. Understand what the speaker truly wants to accomplish and produce clean, polished formattedContent.")
        } else {
            appendLine("Transform the following rough dictated text / note into clean, polished writing matching the user's true intent.")
        }
        appendLine("Requested output mode: ${mode.name} (${mode.hint})")
        appendLine("Requested tone: ${tone.name} (${tone.label})")
        appendLine("Remove filler words: ${preferences.removeFillers}")
        if (preferences.customVocabulary.isNotEmpty()) {
            appendLine("Personal vocabulary (spell these exactly): ${preferences.customVocabulary.joinToString(", ")}")
        }
        if (preferences.customInstruction.isNotBlank()) {
            appendLine("User's standing instruction: ${preferences.customInstruction.trim()}")
        }
        if (customInstruction.isNotBlank()) {
            appendLine("Specific request for this note: ${customInstruction.trim()}")
        }
        if (!sourceText.isNullOrBlank()) {
            appendLine()
            appendLine("INPUT TEXT:")
            appendLine(sourceText.trim())
        }
    }

    private fun parseFormattedResult(
        jsonString: String,
        durationSeconds: Int,
        fallbackTranscript: String
    ): FormattedNoteResult {
        val json = JSONObject(jsonString)
        val title = json.optString("title", "Voice Note").trim().ifBlank { "Voice Note" }
        val rawTranscript = json.optString("rawTranscript", fallbackTranscript).trim()
            .ifBlank { fallbackTranscript }
        val formattedContent = json.optString("formattedContent", rawTranscript).trim()
            .ifBlank { rawTranscript.ifBlank { "No speech detected." } }
        val detectedIntent = json.optString("detectedIntent", "Clean Note").trim().ifBlank { "Clean Note" }
        val modeRaw = json.optString("resolvedMode", OutputMode.CLEAN_NOTE.name)
        val resolvedMode = OutputMode.fromRaw(modeRaw).let {
            if (it == OutputMode.AUTO) OutputMode.CLEAN_NOTE else it
        }

        val actionArray = json.optJSONArray("actionItems")
        val actionItems = if (actionArray != null) {
            (0 until actionArray.length())
                .map { actionArray.optString(it).trim() }
                .filter { it.isNotEmpty() }
                .take(30)
        } else {
            emptyList()
        }

        val tagsArray = json.optJSONArray("tags")
        val tags = if (tagsArray != null) {
            (0 until tagsArray.length())
                .map { tagsArray.optString(it).trim().lowercase().removePrefix("#") }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)
        } else {
            emptyList()
        }

        return FormattedNoteResult(
            title = title,
            rawTranscript = rawTranscript,
            formattedContent = formattedContent,
            detectedIntent = detectedIntent,
            resolvedMode = resolvedMode,
            actionItems = actionItems,
            tags = tags,
            durationSeconds = durationSeconds.coerceAtLeast(0)
        )
    }
}
