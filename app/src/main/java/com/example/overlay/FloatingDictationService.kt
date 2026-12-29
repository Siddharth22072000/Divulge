package com.example.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DivulgeAiService
import com.example.data.DivulgeRepository
import com.example.data.VoiceRecorderManager
import com.example.data.formatDuration
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TAG = "FloatingDictation"
private const val CHANNEL_ID = "divulge_floater_channel"
private const val NOTIFICATION_ID = 4107

private enum class BubbleMode {
    IDLE,
    RECORDING,
    PROCESSING,
    DONE,
    ERROR
}

class FloatingDictationService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var recorder: VoiceRecorderManager
    private val aiService by lazy { DivulgeAiService() }
    private val repository by lazy { DivulgeRepository(applicationContext) }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerCollectJob: Job? = null
    private var resetUiJob: Job? = null
    private var snapAnimator: ValueAnimator? = null

    private var rootContainer: LinearLayout? = null
    private var mainPill: LinearLayout? = null
    private var iconContainer: FrameLayout? = null
    private var statusIcon: ImageView? = null
    private var progressBar: ProgressBar? = null
    private var statusText: TextView? = null
    private var cancelButton: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var bubbleMode: BubbleMode = BubbleMode.IDLE
    private var touchSlop: Int = 12
    private var isDragging = false
    private var dragStartRawX = 0f
    private var dragStartRawY = 0f
    private var dragStartX = 0
    private var dragStartY = 0

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        recorder = VoiceRecorderManager(applicationContext)
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                if (rootContainer == null) {
                    if (!ensureStartedAsForeground()) return START_NOT_STICKY
                    attachOverlayView()
                }
                handleBubbleTap()
                return START_NOT_STICKY
            }
            else -> {
                if (!OverlayPermissions.getStatus(this).canStartBubble) {
                    Log.w(TAG, "Cannot start floating bubble without microphone and overlay permission")
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!ensureStartedAsForeground()) return START_NOT_STICKY
                if (rootContainer == null) {
                    attachOverlayView()
                }
                OverlayState.setBubbleRunning(true)
                return START_NOT_STICKY
            }
        }
    }

    private fun ensureStartedAsForeground(): Boolean {
        return try {
            val notification = buildNotification(getString(R.string.floater_notification_idle))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground microphone service", e)
            OverlayState.setBubbleRunning(false)
            stopSelf()
            false
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floater_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                description = getString(R.string.floater_subtitle)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusMessage: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingDictationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_floater_mic)
            .setContentTitle(getString(R.string.floater_notification_title))
            .setContentText(statusMessage)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.floater_turn_off), stopIntent)
            .build()
    }

    private fun updateNotification(message: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun screenBounds(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlayView() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val (screenW, screenH) = screenBounds()
        val bubbleSizePx = dp(56)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            // FLAG_NOT_FOCUSABLE keeps the underlying app's textbox & keyboard focus intact.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenW - bubbleSizePx - dp(12)
            y = (screenH * 0.42f).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            elevation = dp(10).toFloat()
            minimumWidth = dp(56)
            minimumHeight = dp(56)
        }

        val iconFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        }

        val icon = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
            setImageResource(R.drawable.ic_floater_mic)
            contentDescription = getString(R.string.tap_to_record)
        }

        val spinner = ProgressBar(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            isIndeterminate = true
            visibility = View.GONE
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#6BBAA7"))
        }

        iconFrame.addView(icon)
        iconFrame.addView(spinner)

        val label = TextView(this).apply {
            setTextColor(Color.parseColor("#F2EFE9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(2), 0, dp(10), 0)
            visibility = View.GONE
        }

        pill.addView(iconFrame)
        pill.addView(label)

        val dismissBtn = FrameLayout(this).apply {
            val lp = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                leftMargin = dp(8)
            }
            layoutParams = lp
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E621211E"))
                setStroke(dp(1), Color.parseColor("#44F2EFE9"))
            }
            elevation = dp(8).toFloat()
            visibility = View.GONE
            val closeIcon = ImageView(this@FloatingDictationService).apply {
                layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
                setImageResource(R.drawable.ic_floater_close)
                contentDescription = getString(R.string.cancel_recording)
            }
            addView(closeIcon)
            setOnClickListener { cancelRecordingAndReset() }
        }

        container.addView(pill)
        container.addView(dismissBtn)

        pill.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    isDragging = false
                    dragStartRawX = event.rawX
                    dragStartRawY = event.rawY
                    dragStartX = params.x
                    dragStartY = params.y
                    pill.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - dragStartRawX
                    val dy = event.rawY - dragStartRawY
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val (w, h) = screenBounds()
                        val viewW = container.width.coerceAtLeast(dp(56))
                        val viewH = container.height.coerceAtLeast(dp(56))
                        params.x = (dragStartX + dx.toInt()).coerceIn(dp(6), (w - viewW - dp(6)).coerceAtLeast(dp(6)))
                        params.y = (dragStartY + dy.toInt()).coerceIn(dp(36), (h - viewH - dp(48)).coerceAtLeast(dp(36)))
                        safeUpdateViewLayout(container, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pill.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    if (!isDragging && event.actionMasked == MotionEvent.ACTION_UP) {
                        handleBubbleTap()
                    } else if (isDragging) {
                        snapToNearestEdge(container, params)
                    }
                    isDragging = false
                    true
                }
                else -> false
            }
        }

        rootContainer = container
        mainPill = pill
        iconContainer = iconFrame
        statusIcon = icon
        progressBar = spinner
        statusText = label
        cancelButton = dismissBtn
        layoutParams = params

        renderBubbleState(BubbleMode.IDLE)
        try {
            windowManager.addView(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to attach overlay view", e)
            OverlayState.setBubbleRunning(false)
            stopSelf()
        }
    }

    private fun safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
            }
        } catch (_: Exception) { }
    }

    private fun snapToNearestEdge(container: View, params: WindowManager.LayoutParams) {
        val (screenW, _) = screenBounds()
        val viewW = container.width.coerceAtLeast(dp(56))
        val targetX = if (params.x + viewW / 2 < screenW / 2) {
            dp(10)
        } else {
            (screenW - viewW - dp(10)).coerceAtLeast(dp(10))
        }
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 190L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                safeUpdateViewLayout(container, params)
            }
            start()
        }
    }

    private fun handleBubbleTap() {
        when (bubbleMode) {
            BubbleMode.IDLE, BubbleMode.DONE, BubbleMode.ERROR -> {
                resetUiJob?.cancel()
                val started = recorder.startRecording()
                if (started.isSuccess) {
                    renderBubbleState(BubbleMode.RECORDING)
                    updateNotification(getString(R.string.floater_notification_recording))
                    startTimerObserver()
                } else {
                    renderBubbleState(BubbleMode.ERROR, "Mic error")
                    scheduleResetToIdle(2200L)
                }
            }
            BubbleMode.RECORDING -> {
                stopAndAutoPaste()
            }
            BubbleMode.PROCESSING -> {
                // Ignore taps while Gemini is transcribing & formatting.
            }
        }
    }

    private fun cancelRecordingAndReset() {
        timerCollectJob?.cancel()
        timerCollectJob = null
        recorder.cancelRecording()
        renderBubbleState(BubbleMode.IDLE)
        updateNotification(getString(R.string.floater_notification_idle))
    }

    private fun startTimerObserver() {
        timerCollectJob?.cancel()
        timerCollectJob = serviceScope.launch {
            recorder.elapsedSeconds.collectLatest { secs ->
                if (bubbleMode == BubbleMode.RECORDING) {
                    statusText?.text = formatDuration(secs.toLong())
                }
            }
        }
    }

    private fun stopAndAutoPaste() {
        timerCollectJob?.cancel()
        timerCollectJob = null

        val recorded = recorder.stopRecording()
        if (recorded == null) {
            renderBubbleState(BubbleMode.ERROR, "Too short")
            updateNotification(getString(R.string.floater_notification_idle))
            scheduleResetToIdle(1800L)
            return
        }

        renderBubbleState(BubbleMode.PROCESSING, "Shaping…")
        updateNotification(getString(R.string.floater_notification_processing))

        serviceScope.launch {
            try {
                val (mode, tone, prefs) = OverlayPreferencesStore.load(applicationContext)
                val aiResult = aiService.transcribeAndFormatAudio(
                    audioFile = recorded.file,
                    durationSeconds = recorded.durationSeconds,
                    mode = mode,
                    tone = tone,
                    customInstruction = "",
                    preferences = prefs
                )

                aiResult.fold(
                    onSuccess = { formatted ->
                        val textToPaste = formatted.formattedContent.trim()
                        val inserted = DivulgeAccessibilityService.copyAndInsertText(
                            context = applicationContext,
                            text = textToPaste
                        )

                        if (inserted) {
                            renderBubbleState(BubbleMode.DONE, "Pasted")
                            Toast.makeText(
                                applicationContext,
                                getString(R.string.floater_inserted_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            renderBubbleState(BubbleMode.DONE, "Copied")
                            Toast.makeText(
                                applicationContext,
                                getString(R.string.floater_copied_fallback_toast),
                                Toast.LENGTH_LONG
                            ).show()
                        }

                        // Sync dictated note to Library if user is authenticated.
                        val uid = Firebase.auth.currentUser?.uid
                        if (!uid.isNullOrBlank()) {
                            serviceScope.launch(Dispatchers.IO) {
                                repository.createNote(
                                    userId = uid,
                                    result = formatted,
                                    requestedMode = mode,
                                    tone = tone,
                                    customPrompt = ""
                                )
                            }
                        }

                        updateNotification(getString(R.string.floater_notification_idle))
                        scheduleResetToIdle(1800L)
                    },
                    onFailure = { error ->
                        Log.e(TAG, "Floating dictation AI error", error)
                        renderBubbleState(BubbleMode.ERROR, "Try again")
                        Toast.makeText(
                            applicationContext,
                            error.localizedMessage ?: "Transcription failed",
                            Toast.LENGTH_SHORT
                        ).show()
                        updateNotification(getString(R.string.floater_notification_idle))
                        scheduleResetToIdle(2400L)
                    }
                )
            } finally {
                recorded.file.delete()
            }
        }
    }

    private fun scheduleResetToIdle(delayMs: Long) {
        resetUiJob?.cancel()
        resetUiJob = serviceScope.launch {
            delay(delayMs)
            renderBubbleState(BubbleMode.IDLE)
        }
    }

    private fun renderBubbleState(mode: BubbleMode, text: String? = null) {
        bubbleMode = mode
        val pill = mainPill ?: return
        val icon = statusIcon ?: return
        val spinner = progressBar ?: return
        val label = statusText ?: return
        val dismiss = cancelButton ?: return
        val iconWrap = iconContainer ?: return

        val bg = GradientDrawable()
        when (mode) {
            BubbleMode.IDLE -> {
                bg.shape = GradientDrawable.OVAL
                bg.setColor(Color.parseColor("#F0181816"))
                bg.setStroke(dp(2), Color.parseColor("#F26444"))
                pill.setPadding(dp(8), dp(8), dp(8), dp(8))
                iconWrap.background = null
                icon.visibility = View.VISIBLE
                icon.setImageResource(R.drawable.ic_floater_mic)
                spinner.visibility = View.GONE
                label.visibility = View.GONE
                dismiss.visibility = View.GONE
            }
            BubbleMode.RECORDING -> {
                bg.shape = GradientDrawable.RECTANGLE
                bg.cornerRadius = dp(28).toFloat()
                bg.setColor(Color.parseColor("#F5181816"))
                bg.setStroke(dp(2), Color.parseColor("#F26444"))
                pill.setPadding(dp(8), dp(8), dp(8), dp(8))
                iconWrap.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#E53935"))
                }
                icon.visibility = View.VISIBLE
                icon.setImageResource(R.drawable.ic_floater_stop)
                spinner.visibility = View.GONE
                label.visibility = View.VISIBLE
                label.setTextColor(Color.parseColor("#F2EFE9"))
                label.text = text ?: "00:00"
                dismiss.visibility = View.VISIBLE
            }
            BubbleMode.PROCESSING -> {
                bg.shape = GradientDrawable.RECTANGLE
                bg.cornerRadius = dp(28).toFloat()
                bg.setColor(Color.parseColor("#F5181816"))
                bg.setStroke(dp(2), Color.parseColor("#6BBAA7"))
                pill.setPadding(dp(8), dp(8), dp(8), dp(8))
                iconWrap.background = null
                icon.visibility = View.GONE
                spinner.visibility = View.VISIBLE
                label.visibility = View.VISIBLE
                label.setTextColor(Color.parseColor("#6BBAA7"))
                label.text = text ?: "Shaping…"
                dismiss.visibility = View.GONE
            }
            BubbleMode.DONE -> {
                bg.shape = GradientDrawable.RECTANGLE
                bg.cornerRadius = dp(28).toFloat()
                bg.setColor(Color.parseColor("#F517302B"))
                bg.setStroke(dp(2), Color.parseColor("#6BBAA7"))
                pill.setPadding(dp(8), dp(8), dp(8), dp(8))
                iconWrap.background = null
                icon.visibility = View.VISIBLE
                icon.setImageResource(R.drawable.ic_floater_check)
                spinner.visibility = View.GONE
                label.visibility = View.VISIBLE
                label.setTextColor(Color.parseColor("#C5ECE3"))
                label.text = text ?: "Pasted"
                dismiss.visibility = View.GONE
            }
            BubbleMode.ERROR -> {
                bg.shape = GradientDrawable.RECTANGLE
                bg.cornerRadius = dp(28).toFloat()
                bg.setColor(Color.parseColor("#F5421C1C"))
                bg.setStroke(dp(2), Color.parseColor("#FF8A80"))
                pill.setPadding(dp(8), dp(8), dp(8), dp(8))
                iconWrap.background = null
                icon.visibility = View.VISIBLE
                icon.setImageResource(R.drawable.ic_floater_close)
                spinner.visibility = View.GONE
                label.visibility = View.VISIBLE
                label.setTextColor(Color.parseColor("#FFDAD6"))
                label.text = text ?: "Error"
                dismiss.visibility = View.GONE
            }
        }
        pill.background = bg

        // Keep pill inside screen bounds when width expands/contracts
        val container = rootContainer
        val params = layoutParams
        if (container != null && params != null && container.isAttachedToWindow) {
            container.post {
                val (w, _) = screenBounds()
                val targetMax = (w - container.width - dp(10)).coerceAtLeast(dp(10))
                if (params.x > targetMax) {
                    params.x = targetMax
                    safeUpdateViewLayout(container, params)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        snapAnimator?.cancel()
        timerCollectJob?.cancel()
        resetUiJob?.cancel()
        serviceScope.cancel()
        recorder.release()
        rootContainer?.let { view ->
            try {
                if (view.isAttachedToWindow) {
                    windowManager.removeView(view)
                }
            } catch (_: Exception) { }
        }
        rootContainer = null
        OverlayState.setBubbleRunning(false)
    }

    companion object {
        const val ACTION_START = "com.example.overlay.START"
        const val ACTION_STOP = "com.example.overlay.STOP"
        const val ACTION_TOGGLE = "com.example.overlay.TOGGLE"
    }
}
