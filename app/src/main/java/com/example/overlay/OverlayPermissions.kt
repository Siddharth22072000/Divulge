package com.example.overlay

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.OutputMode
import com.example.data.UserPreferences
import com.example.data.WritingTone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OverlayPermissionStatus(
    val hasMicrophone: Boolean,
    val hasOverlay: Boolean,
    val hasAutoPaste: Boolean,
    val hasNotifications: Boolean
) {
    val canStartBubble: Boolean get() = hasMicrophone && hasOverlay
    val isFullyReady: Boolean get() = hasMicrophone && hasOverlay && hasAutoPaste
}

object OverlayState {
    private val _isBubbleRunning = MutableStateFlow(false)
    val isBubbleRunning: StateFlow<Boolean> = _isBubbleRunning.asStateFlow()

    fun setBubbleRunning(running: Boolean) {
        _isBubbleRunning.value = running
    }
}

object OverlayPermissions {
    fun getStatus(context: Context): OverlayPermissionStatus {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasOverlay = Settings.canDrawOverlays(context)
        val hasAutoPaste = isAccessibilityServiceEnabled(context)
        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return OverlayPermissionStatus(
            hasMicrophone = hasMic,
            hasOverlay = hasOverlay,
            hasAutoPaste = hasAutoPaste,
            hasNotifications = hasNotifications
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (DivulgeAccessibilityService.isConnected()) return true
        val expectedComponent = ComponentName(context, DivulgeAccessibilityService::class.java)
            .flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabledServices.split(':')
            .any { it.equals(expectedComponent, ignoreCase = true) }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun startFloatingService(context: Context) {
        val intent = Intent(context, FloatingDictationService::class.java).apply {
            action = FloatingDictationService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopFloatingService(context: Context) {
        val intent = Intent(context, FloatingDictationService::class.java).apply {
            action = FloatingDictationService.ACTION_STOP
        }
        context.startService(intent)
    }
}

object OverlayPreferencesStore {
    private const val PREFS_NAME = "divulge_overlay_prefs"
    private const val KEY_MODE = "mode"
    private const val KEY_TONE = "tone"
    private const val KEY_REMOVE_FILLERS = "remove_fillers"
    private const val KEY_CUSTOM_INSTRUCTION = "custom_instruction"
    private const val KEY_VOCAB = "custom_vocabulary"

    fun saveFromStudio(
        context: Context,
        mode: OutputMode,
        tone: WritingTone,
        removeFillers: Boolean,
        customInstruction: String,
        vocabulary: List<String>
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, mode.name)
            .putString(KEY_TONE, tone.name)
            .putBoolean(KEY_REMOVE_FILLERS, removeFillers)
            .putString(KEY_CUSTOM_INSTRUCTION, customInstruction.take(500))
            .putString(KEY_VOCAB, vocabulary.joinToString("\n"))
            .apply()
    }

    fun load(context: Context): Triple<OutputMode, WritingTone, UserPreferences> {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = OutputMode.fromRaw(sp.getString(KEY_MODE, OutputMode.AUTO.name))
        val tone = WritingTone.fromRaw(sp.getString(KEY_TONE, WritingTone.NATURAL.name))
        val removeFillers = sp.getBoolean(KEY_REMOVE_FILLERS, true)
        val instruction = sp.getString(KEY_CUSTOM_INSTRUCTION, "").orEmpty()
        val vocab = sp.getString(KEY_VOCAB, "").orEmpty()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return Triple(
            mode,
            tone,
            UserPreferences(
                defaultMode = mode.name,
                tone = tone.name,
                removeFillers = removeFillers,
                customInstruction = instruction,
                customVocabulary = vocab
            )
        )
    }
}
