package com.example.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "VoiceRecorder"
private const val WAVEFORM_SAMPLE_COUNT = 36

data class RecordedAudio(
    val file: File,
    val durationSeconds: Int
)

class VoiceRecorderManager(private val context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var meterJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _waveform = MutableStateFlow(List(WAVEFORM_SAMPLE_COUNT) { 0.08f })
    val waveform: StateFlow<List<Float>> = _waveform.asStateFlow()

    fun startRecording(): Result<Unit> {
        return try {
            stopAndReleaseInternal()
            val file = File(appContext.cacheDir, "divulge_note_${System.currentTimeMillis()}.m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(64000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }

            recorder = mediaRecorder
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            _elapsedSeconds.value = 0
            _amplitude.value = 0.05f
            _waveform.value = List(WAVEFORM_SAMPLE_COUNT) { 0.08f }
            _isRecording.value = true

            startMetering()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaRecorder", e)
            stopAndReleaseInternal()
            outputFile?.delete()
            outputFile = null
            Result.failure(e)
        }
    }

    fun stopRecording(): RecordedAudio? {
        meterJob?.cancel()
        meterJob = null
        val duration = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)
        val file = outputFile
        var stoppedCleanly = false

        try {
            recorder?.stop()
            stoppedCleanly = true
        } catch (e: RuntimeException) {
            Log.w(TAG, "MediaRecorder stop threw (likely very short recording)", e)
        } finally {
            try {
                recorder?.reset()
            } catch (_: Exception) { }
            try {
                recorder?.release()
            } catch (_: Exception) { }
            recorder = null
            _isRecording.value = false
            _amplitude.value = 0f
        }

        outputFile = null
        return if (stoppedCleanly && file != null && file.exists() && file.length() > 0L) {
            RecordedAudio(file = file, durationSeconds = duration)
        } else {
            file?.delete()
            null
        }
    }

    fun cancelRecording() {
        val file = outputFile
        stopAndReleaseInternal()
        file?.delete()
        outputFile = null
        _elapsedSeconds.value = 0
        _amplitude.value = 0f
        _waveform.value = List(WAVEFORM_SAMPLE_COUNT) { 0.08f }
    }

    private fun startMetering() {
        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive && _isRecording.value) {
                val maxAmp = try {
                    recorder?.maxAmplitude ?: 0
                } catch (_: Exception) {
                    0
                }
                val normalized = (maxAmp / 22000f).coerceIn(0.06f, 1f)
                _amplitude.value = normalized
                val current = _waveform.value
                _waveform.value = (current.drop(1) + normalized)
                _elapsedSeconds.value = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                delay(75L)
            }
        }
    }

    private fun stopAndReleaseInternal() {
        meterJob?.cancel()
        meterJob = null
        try {
            recorder?.stop()
        } catch (_: Exception) { }
        try {
            recorder?.reset()
        } catch (_: Exception) { }
        try {
            recorder?.release()
        } catch (_: Exception) { }
        recorder = null
        _isRecording.value = false
    }

    fun release() {
        cancelRecording()
    }
}
