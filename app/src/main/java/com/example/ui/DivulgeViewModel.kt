package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DivulgeAiService
import com.example.data.DivulgeRepository
import com.example.data.OutputMode
import com.example.data.StudioPhase
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.data.VoiceNote
import com.example.data.VoiceRecorderManager
import com.example.data.WritingTone
import com.example.overlay.OverlayPreferencesStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "DivulgeViewModel"
private const val STOP_TIMEOUT_MILLIS = 5000L

class DivulgeViewModel(
    private val repository: DivulgeRepository,
    private val aiService: DivulgeAiService,
    private val recorder: VoiceRecorderManager,
    val currentUserId: String,
    val currentUserDisplayName: String
) : ViewModel() {

    val notesState: StateFlow<UiState<List<VoiceNote>>> = repository.observeNotes(currentUserId)
        .map<List<VoiceNote>, UiState<List<VoiceNote>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing notes", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to sync your voice notes."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _preferences = MutableStateFlow(
        UserPreferences(
            userId = currentUserId,
            displayName = currentUserDisplayName.ifBlank { "Creator" }
        )
    )
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    private val _preferencesExist = MutableStateFlow(false)

    val isRecording: StateFlow<Boolean> = recorder.isRecording
    val elapsedSeconds: StateFlow<Int> = recorder.elapsedSeconds
    val waveform: StateFlow<List<Float>> = recorder.waveform
    val amplitude: StateFlow<Float> = recorder.amplitude

    private val _selectedMode = MutableStateFlow(OutputMode.AUTO)
    val selectedMode: StateFlow<OutputMode> = _selectedMode.asStateFlow()

    private val _selectedTone = MutableStateFlow(WritingTone.NATURAL)
    val selectedTone: StateFlow<WritingTone> = _selectedTone.asStateFlow()

    private val _customInstruction = MutableStateFlow("")
    val customInstruction: StateFlow<String> = _customInstruction.asStateFlow()

    private val _typedInput = MutableStateFlow("")
    val typedInput: StateFlow<String> = _typedInput.asStateFlow()

    private val _studioPhase = MutableStateFlow<StudioPhase>(StudioPhase.Idle)
    val studioPhase: StateFlow<StudioPhase> = _studioPhase.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isReformattingNote = MutableStateFlow(false)
    val isReformattingNote: StateFlow<Boolean> = _isReformattingNote.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeLibraryFilter = MutableStateFlow("ALL")
    val activeLibraryFilter: StateFlow<String> = _activeLibraryFilter.asStateFlow()

    private val _activeNoteId = MutableStateFlow<String?>(null)
    val activeNoteId: StateFlow<String?> = _activeNoteId.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observePreferences(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing preferences", firestoreError ?: error)
                }
                .collect { prefs ->
                    if (prefs != null) {
                        _preferencesExist.value = true
                        _preferences.value = prefs
                        if (_studioPhase.value is StudioPhase.Idle && _typedInput.value.isBlank()) {
                            _selectedMode.value = prefs.resolvedDefaultMode
                            _selectedTone.value = prefs.resolvedTone
                        }
                    } else {
                        _preferencesExist.value = false
                    }
                }
        }
    }

    fun selectMode(mode: OutputMode) {
        _selectedMode.value = mode
    }

    fun selectTone(tone: WritingTone) {
        _selectedTone.value = tone
    }

    fun syncOverlayPreferences(context: Context) {
        val prefs = _preferences.value
        OverlayPreferencesStore.saveFromStudio(
            context = context,
            mode = _selectedMode.value,
            tone = _selectedTone.value,
            removeFillers = prefs.removeFillers,
            customInstruction = prefs.customInstruction,
            vocabulary = prefs.customVocabulary
        )
    }

    fun updateCustomInstruction(value: String) {
        _customInstruction.value = value.take(500)
    }

    fun updateTypedInput(value: String) {
        _typedInput.value = value.take(20000)
    }

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun selectLibraryFilter(filter: String) {
        _activeLibraryFilter.value = filter
    }

    fun openNote(noteId: String) {
        _activeNoteId.value = noteId
    }

    fun closeNote() {
        _activeNoteId.value = null
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun resetStudio() {
        _studioPhase.value = StudioPhase.Idle
        _customInstruction.value = ""
        _typedInput.value = ""
    }

    fun startVoiceRecording() {
        val result = recorder.startRecording()
        if (result.isSuccess) {
            _studioPhase.value = StudioPhase.Recording
        } else {
            _studioPhase.value = StudioPhase.Error(
                result.exceptionOrNull()?.localizedMessage
                    ?: "Could not start the microphone. Please check audio permissions."
            )
        }
    }

    fun cancelVoiceRecording() {
        recorder.cancelRecording()
        _studioPhase.value = StudioPhase.Idle
    }

    fun stopAndTranscribe() {
        val recorded = recorder.stopRecording()
        if (recorded == null) {
            _studioPhase.value = StudioPhase.Error("Recording was too short. Hold or speak for at least a second.")
            return
        }

        val mode = _selectedMode.value
        val tone = _selectedTone.value
        val instruction = _customInstruction.value.trim()
        val prefs = _preferences.value

        _studioPhase.value = StudioPhase.Processing("Transcribing & understanding your intent…")

        viewModelScope.launch {
            try {
                val aiResult = aiService.transcribeAndFormatAudio(
                    audioFile = recorded.file,
                    durationSeconds = recorded.durationSeconds,
                    mode = mode,
                    tone = tone,
                    customInstruction = instruction,
                    preferences = prefs
                )
                aiResult.fold(
                    onSuccess = { formatted ->
                        val saved = repository.createNote(
                            userId = currentUserId,
                            result = formatted,
                            requestedMode = mode,
                            tone = tone,
                            customPrompt = instruction
                        )
                        saved.fold(
                            onSuccess = { note ->
                                _studioPhase.value = StudioPhase.DraftReady(note)
                                _statusBanner.value = "Saved as ${note.detectedIntent}"
                            },
                            onFailure = { error ->
                                _studioPhase.value = StudioPhase.Error(
                                    error.localizedMessage ?: "Transcribed, but failed to save note."
                                )
                            }
                        )
                    },
                    onFailure = { error ->
                        _studioPhase.value = StudioPhase.Error(
                            error.localizedMessage ?: "AI transcription failed. Please try again."
                        )
                    }
                )
            } finally {
                recorded.file.delete()
            }
        }
    }

    fun transformTypedText() {
        val text = _typedInput.value.trim()
        if (text.isEmpty()) {
            _studioPhase.value = StudioPhase.Error("Type or paste a few rough thoughts first.")
            return
        }

        val mode = _selectedMode.value
        val tone = _selectedTone.value
        val instruction = _customInstruction.value.trim()
        val prefs = _preferences.value

        _studioPhase.value = StudioPhase.Processing("Shaping your text to match your intent…")

        viewModelScope.launch {
            val aiResult = aiService.formatText(
                sourceText = text,
                rawTranscript = text,
                durationSeconds = 0,
                mode = mode,
                tone = tone,
                customInstruction = instruction,
                preferences = prefs
            )
            aiResult.fold(
                onSuccess = { formatted ->
                    val saved = repository.createNote(
                        userId = currentUserId,
                        result = formatted,
                        requestedMode = mode,
                        tone = tone,
                        customPrompt = instruction
                    )
                    saved.fold(
                        onSuccess = { note ->
                            _typedInput.value = ""
                            _studioPhase.value = StudioPhase.DraftReady(note)
                            _statusBanner.value = "Saved as ${note.detectedIntent}"
                        },
                        onFailure = { error ->
                            _studioPhase.value = StudioPhase.Error(
                                error.localizedMessage ?: "Formatted, but failed to save note."
                            )
                        }
                    )
                },
                onFailure = { error ->
                    _studioPhase.value = StudioPhase.Error(
                        error.localizedMessage ?: "Could not format text right now."
                    )
                }
            )
        }
    }

    fun refineDraft(mode: OutputMode, tone: WritingTone, instruction: String) {
        val current = (_studioPhase.value as? StudioPhase.DraftReady)?.note ?: return
        _selectedMode.value = mode
        _selectedTone.value = tone
        _customInstruction.value = instruction
        val source = current.rawTranscript.ifBlank { current.formattedContent }

        _studioPhase.value = StudioPhase.Processing("Rewriting as ${mode.label}…")

        viewModelScope.launch {
            val aiResult = aiService.formatText(
                sourceText = source,
                rawTranscript = current.rawTranscript,
                durationSeconds = current.durationSeconds.toInt(),
                mode = mode,
                tone = tone,
                customInstruction = instruction,
                preferences = _preferences.value
            )
            aiResult.fold(
                onSuccess = { formatted ->
                    val updated = repository.updateNoteContent(
                        userId = currentUserId,
                        noteId = current.id,
                        title = formatted.title,
                        formattedContent = formatted.formattedContent,
                        detectedIntent = formatted.detectedIntent,
                        outputMode = formatted.resolvedMode,
                        tone = tone,
                        customPrompt = instruction,
                        actionItems = formatted.actionItems,
                        tags = formatted.tags
                    )
                    if (updated.isSuccess) {
                        _studioPhase.value = StudioPhase.DraftReady(
                            current.copy(
                                title = formatted.title,
                                formattedContent = formatted.formattedContent,
                                detectedIntent = formatted.detectedIntent,
                                outputMode = formatted.resolvedMode.name,
                                tone = tone.name,
                                customPrompt = instruction,
                                actionItems = formatted.actionItems,
                                tags = formatted.tags
                            )
                        )
                        _statusBanner.value = "Updated to ${formatted.detectedIntent}"
                    } else {
                        _studioPhase.value = StudioPhase.Error(
                            updated.exceptionOrNull()?.localizedMessage ?: "Could not save refined note."
                        )
                    }
                },
                onFailure = { error ->
                    _studioPhase.value = StudioPhase.DraftReady(current)
                    _statusBanner.value = error.localizedMessage ?: "Refinement failed."
                }
            )
        }
    }

    fun reformatExistingNote(
        note: VoiceNote,
        mode: OutputMode,
        tone: WritingTone,
        instruction: String
    ) {
        if (_isReformattingNote.value) return
        _isReformattingNote.value = true
        val source = note.rawTranscript.ifBlank { note.formattedContent }

        viewModelScope.launch {
            try {
                val aiResult = aiService.formatText(
                    sourceText = source,
                    rawTranscript = note.rawTranscript,
                    durationSeconds = note.durationSeconds.toInt(),
                    mode = mode,
                    tone = tone,
                    customInstruction = instruction,
                    preferences = _preferences.value
                )
                aiResult.fold(
                    onSuccess = { formatted ->
                        val saved = repository.updateNoteContent(
                            userId = currentUserId,
                            noteId = note.id,
                            title = formatted.title,
                            formattedContent = formatted.formattedContent,
                            detectedIntent = formatted.detectedIntent,
                            outputMode = formatted.resolvedMode,
                            tone = tone,
                            customPrompt = instruction,
                            actionItems = formatted.actionItems,
                            tags = formatted.tags
                        )
                        _statusBanner.value = if (saved.isSuccess) {
                            "Transformed to ${formatted.detectedIntent}"
                        } else {
                            saved.exceptionOrNull()?.localizedMessage ?: "Failed to save changes."
                        }
                    },
                    onFailure = { error ->
                        _statusBanner.value = error.localizedMessage ?: "AI transformation failed."
                    }
                )
            } finally {
                _isReformattingNote.value = false
            }
        }
    }

    fun saveManualEdit(note: VoiceNote, newTitle: String, newBody: String) {
        viewModelScope.launch {
            val saved = repository.updateNoteContent(
                userId = currentUserId,
                noteId = note.id,
                title = newTitle,
                formattedContent = newBody,
                detectedIntent = note.detectedIntent,
                outputMode = note.resolvedMode,
                tone = note.resolvedTone,
                customPrompt = note.customPrompt,
                actionItems = note.actionItems,
                tags = note.tags
            )
            _statusBanner.value = if (saved.isSuccess) {
                "Note updated"
            } else {
                saved.exceptionOrNull()?.localizedMessage ?: "Could not save edits."
            }
        }
    }

    fun togglePin(note: VoiceNote) {
        viewModelScope.launch {
            val result = repository.togglePin(currentUserId, note.id, !note.pinned)
            if (result.isFailure) {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage ?: "Could not update pin."
            }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            val result = repository.deleteNote(currentUserId, noteId)
            if (result.isSuccess) {
                if (_activeNoteId.value == noteId) {
                    _activeNoteId.value = null
                }
                val currentDraft = (_studioPhase.value as? StudioPhase.DraftReady)?.note
                if (currentDraft?.id == noteId) {
                    _studioPhase.value = StudioPhase.Idle
                }
                _statusBanner.value = "Note deleted"
            } else {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage ?: "Could not delete note."
            }
        }
    }

    fun savePreferences(
        defaultMode: OutputMode,
        tone: WritingTone,
        customVocabulary: List<String>,
        customInstruction: String,
        removeFillers: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.savePreferences(
                userId = currentUserId,
                displayName = currentUserDisplayName.ifBlank { "Creator" },
                defaultMode = defaultMode,
                tone = tone,
                customVocabulary = customVocabulary,
                customInstruction = customInstruction,
                removeFillers = removeFillers,
                exists = _preferencesExist.value
            )
            if (result.isSuccess) {
                _preferencesExist.value = true
                _selectedMode.value = defaultMode
                _selectedTone.value = tone
                _statusBanner.value = "Preferences saved"
            } else {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage ?: "Could not save preferences."
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorder.release()
    }
}
