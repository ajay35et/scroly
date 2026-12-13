package com.example.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.*
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import com.example.ScrollApplication
import com.example.ui.components.AnimatedBrain
import com.example.ui.components.brainLevelFor
import com.example.ui.components.mascotMoodFor
import com.example.ui.theme.GroteskFontFamily
import com.example.ui.theme.ScrolyTextStyles
import com.example.utils.ContinuousWatchMessages
import com.example.utils.DebugLogManager
import com.example.utils.MotivationalMessages
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

class ScrollForegroundService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayComposeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isOverlayAdded = false
    private var isServiceDestroyed = false

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val fileLogDispatcher = Dispatchers.IO.limitedParallelism(1)

    private var latestScale = 1.0f
    private var latestTransparency = 0.85f
    private var latestDarkTheme = true

    private var activeMinutes = 0
    private var timerJob: Job? = null
    private var visibilityJob: Job? = null
    private var prefsJob: Job? = null
    private var alertsPrefJob: Job? = null
    private var watchTickerJob: Job? = null
    private var focusBlockJob: Job? = null
    private var focusPillDismissJob: Job? = null
    private var focusPillView: View? = null
    @Volatile
    private var alertsEnabledCombined = true

    private data class OverlayVisibilityState(
        val shouldShow: Boolean,
        val currentApp: String,
        val instaActive: Boolean,
        val fbActive: Boolean,
        val ytActive: Boolean
    )

    companion object {
        private const val TAG_OVERLAY_WINDOW = "OverlayWindow"
        private const val TAG_WATCH_ALERT = "WatchAlert"
        const val NOTIFICATION_ID = 888
        const val CHANNEL_ID = "scroll_guardian_monitor_channel"
        private const val ALERT_CHANNEL_ID = "scroll_guardian_alert_channel"
        private const val LONG_WATCH_NOTIFICATION_ID = 1001

        // Continuous watching alert configuration (40 min milestone, 2 min break grace)
        const val CONTINUOUS_WATCH_ALERT_MS = 40 * 60_000L
        const val CONTINUOUS_BREAK_GRACE_MS = 2 * 60_000L
        private const val WATCH_TICK_INTERVAL_MS = 20_000L
        private const val FOCUS_PILL_DURATION_MS = 3_500L

        @Volatile
        private var isWatchingActive = false
        @Volatile
        private var watchSessionStartMs = 0L
        @Volatile
        private var lastWatchingEndedMs = 0L
        @Volatile
        private var lastNotifiedMilestone = 0

        private var isServiceRunning = false
        fun isRunning(): Boolean = isServiceRunning
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        isServiceDestroyed = false
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification("Monitoring active social app..."),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification("Monitoring active social app..."))
        }

        setupOverlay()
        observeLongScrollAlertPrefs()
        observeFocusBlockEvents()
        startActiveTimer()
        (application as ScrollApplication).leaderboardSyncManager.onAppOrServiceStarted()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Scroly Tracker",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows overlay and tracks active social media scroll counts"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, Class.forName("com.example.MainActivity"))
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Scroly Active")
            .setContentText(text)
            .setSmallIcon(com.example.R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun setupOverlay() {
        val repository = (application as ScrollApplication).repository
        serviceScope.launch {
            val savedX = repository.preferencesManager.overlayXFlow.first()
            val savedY = repository.preferencesManager.overlayYFlow.first()
            latestScale = repository.preferencesManager.overlayScaleFlow.first()
            latestTransparency = repository.preferencesManager.overlayTransparencyFlow.first()
            latestDarkTheme = repository.preferencesManager.overlayDarkThemeFlow.first()

            if (isServiceDestroyed) return@launch

            layoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = savedX
                y = savedY
            }

            prefsJob?.cancel()
            prefsJob = serviceScope.launch {
                launch {
                    repository.preferencesManager.overlayScaleFlow.collect { latestScale = it }
                }
                launch {
                    repository.preferencesManager.overlayTransparencyFlow.collect { latestTransparency = it }
                }
                launch {
                    repository.preferencesManager.overlayDarkThemeFlow.collect { latestDarkTheme = it }
                }
            }

            observeOverlayVisibility()
        }
    }

    private fun observeOverlayVisibility() {
        visibilityJob?.cancel()
        visibilityJob = serviceScope.launch {
            combine(
                ScrollAccessibilityService.currentApp,
                ScrollAccessibilityService.overlayInstaReelsActive,
                ScrollAccessibilityService.overlayFbReelsActive,
                ScrollAccessibilityService.overlayYtShortsActive
            ) { currentApp, instaActive, fbActive, ytActive ->
                val shouldShow =
                    (currentApp.contains("instagram", ignoreCase = true) && instaActive) ||
                        (currentApp.contains("facebook", ignoreCase = true) && fbActive) ||
                        (currentApp.contains("youtube", ignoreCase = true) && ytActive)
                OverlayVisibilityState(
                    shouldShow = shouldShow,
                    currentApp = currentApp,
                    instaActive = instaActive,
                    fbActive = fbActive,
                    ytActive = ytActive
                )
            }.distinctUntilChanged().collect { state ->
                if (isServiceDestroyed) return@collect
                if (state.shouldShow) {
                    if (!isOverlayAdded && showOverlayWindow()) {
                        logOverlayWindowTransition(visible = true, state = state)
                    }
                } else {
                    if (isOverlayAdded) {
                        hideOverlayWindow()
                        logOverlayWindowTransition(visible = false, state = state)
                    }
                }
                onWatchingStateChanged(state.shouldShow)
            }
        }
    }

    private fun showOverlayWindow(): Boolean {
        if (isServiceDestroyed || isOverlayAdded || overlayView != null) return false
        val params = layoutParams ?: return false
        val wm = windowManager ?: return false
        val repository = (application as ScrollApplication).repository

        val container = object : android.widget.FrameLayout(this@ScrollForegroundService) {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false

            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (isDragging || Math.abs(dx) > 5 || Math.abs(dy) > 5) {
                            isDragging = true
                            params.x = initialX + dx
                            params.y = initialY + dy
                            try {
                                if (isOverlayAdded && overlayView === this) {
                                    windowManager?.updateViewLayout(this, params)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG_OVERLAY_WINDOW, "Error updating overlay position", e)
                            }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isDragging) {
                            serviceScope.launch {
                                repository.preferencesManager.setOverlayPosition(params.x, params.y)
                            }
                        }
                        isDragging = false
                        return true
                    }
                }
                return super.dispatchTouchEvent(event)
            }
        }

        val composeView = ComposeView(this@ScrollForegroundService).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                OverlayScreen(
                    repository = repository,
                    initialScale = latestScale,
                    initialTransparency = latestTransparency,
                    initialDarkTheme = latestDarkTheme
                )
            }
        }

        container.addView(composeView)

        // Crucial: Set lifecycle, viewModelStore, and savedState owners on the root container of the Window
        container.setViewTreeLifecycleOwner(this@ScrollForegroundService)
        container.setViewTreeViewModelStoreOwner(this@ScrollForegroundService)
        container.setViewTreeSavedStateRegistryOwner(this@ScrollForegroundService)

        // Also set them on the child ComposeView for absolute compatibility
        composeView.setViewTreeLifecycleOwner(this@ScrollForegroundService)
        composeView.setViewTreeViewModelStoreOwner(this@ScrollForegroundService)
        composeView.setViewTreeSavedStateRegistryOwner(this@ScrollForegroundService)

        return try {
            wm.addView(container, params)
            overlayView = container
            overlayComposeView = composeView
            isOverlayAdded = true
            true
        } catch (e: Exception) {
            Log.e(TAG_OVERLAY_WINDOW, "Error adding overlay window", e)
            try {
                composeView.disposeComposition()
            } catch (_: Exception) {
            }
            overlayView = null
            overlayComposeView = null
            isOverlayAdded = false
            false
        }
    }

    private fun hideOverlayWindow() {
        val viewToRemove = overlayView
        val composeToDispose = overlayComposeView
        val wasAdded = isOverlayAdded
        overlayView = null
        overlayComposeView = null
        isOverlayAdded = false

        if (!wasAdded || viewToRemove == null) return

        try {
            composeToDispose?.disposeComposition()
        } catch (_: Exception) {
        }
        try {
            windowManager?.removeView(viewToRemove)
        } catch (e: Exception) {
            Log.e(TAG_OVERLAY_WINDOW, "Error removing overlay window", e)
        }
    }

    private fun logOverlayWindowTransition(visible: Boolean, state: OverlayVisibilityState) {
        val label = if (visible) "VISIBLE (addView)" else "GONE (removeView)"
        val appLabel = state.currentApp.ifEmpty { "none" }
        val params = layoutParams
        val posLabel = if (params != null) "(${params.x},${params.y})" else "(unset)"
        val message = "overlay window $label | app=$appLabel | ig=${state.instaActive} yt=${state.ytActive} fb=${state.fbActive} | pos=$posLabel"
        Log.d(TAG_OVERLAY_WINDOW, message)
        val appCtx = applicationContext ?: return
        val timestamp = DebugLogManager.currentTimestamp()
        serviceScope.launch(fileLogDispatcher) {
            DebugLogManager.appendReelCount(appCtx, "[$timestamp] $message\n")
        }
    }

    private fun startActiveTimer() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                delay(60000) // 1 minute
                activeMinutes++
                if (activeMinutes >= 60) {
                    activeMinutes = 0
                    val isNotificationEnabled = (application as ScrollApplication).repository.preferencesManager.notificationsEnabledFlow.first()
                    if (isNotificationEnabled) {
                        triggerMotivationalNotification()
                    }
                }
            }
        }
    }

    private fun triggerMotivationalNotification() {
        val message = MotivationalMessages.getRandomMessage()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channelId = "scroll_guardian_alert_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Scroly Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(this, Class.forName("com.example.MainActivity"))
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Focus Alert")
            .setContentText(message)
            .setSmallIcon(com.example.R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(999, notification)
    }

    private fun observeLongScrollAlertPrefs() {
        val prefs = (application as ScrollApplication).repository.preferencesManager
        alertsPrefJob?.cancel()
        alertsPrefJob = serviceScope.launch {
            combine(
                prefs.longScrollAlertEnabledFlow,
                prefs.notificationsEnabledFlow
            ) { longScrollOn, notificationsOn ->
                longScrollOn && notificationsOn
            }.distinctUntilChanged().collect { enabled ->
                alertsEnabledCombined = enabled
                if (!enabled) {
                    watchTickerJob?.cancel()
                    watchTickerJob = null
                } else if (watchSessionStartMs > 0L) {
                    val now = System.currentTimeMillis()
                    if (!isWatchingActive && lastWatchingEndedMs > 0L && now - lastWatchingEndedMs > CONTINUOUS_BREAK_GRACE_MS) {
                        resetContinuousWatchSession()
                    } else {
                        ensureWatchTickerRunning()
                    }
                }
            }
        }
    }

    private fun onWatchingStateChanged(watching: Boolean) {
        val now = System.currentTimeMillis()
        if (watching) {
            val withinGrace = watchSessionStartMs > 0L &&
                (lastWatchingEndedMs == 0L || (now - lastWatchingEndedMs) <= CONTINUOUS_BREAK_GRACE_MS)
            if (!withinGrace) {
                watchSessionStartMs = now
                lastNotifiedMilestone = 0
            }
            lastWatchingEndedMs = 0L
            isWatchingActive = true
            if (alertsEnabledCombined) {
                ensureWatchTickerRunning()
            }
        } else {
            if (isWatchingActive || watchSessionStartMs > 0L) {
                isWatchingActive = false
                if (lastWatchingEndedMs == 0L) {
                    lastWatchingEndedMs = now
                }
            }
        }
    }

    private fun resetContinuousWatchSession() {
        isWatchingActive = false
        watchSessionStartMs = 0L
        lastWatchingEndedMs = 0L
        lastNotifiedMilestone = 0
        watchTickerJob?.cancel()
        watchTickerJob = null
    }

    private fun ensureWatchTickerRunning() {
        if (isServiceDestroyed || !alertsEnabledCombined || watchSessionStartMs <= 0L) return
        if (watchTickerJob?.isActive == true) return
        watchTickerJob = serviceScope.launch {
            while (isActive && !isServiceDestroyed && alertsEnabledCombined && watchSessionStartMs > 0L) {
                val now = System.currentTimeMillis()
                if (!isWatchingActive) {
                    if (lastWatchingEndedMs > 0L && (now - lastWatchingEndedMs) > CONTINUOUS_BREAK_GRACE_MS) {
                        resetContinuousWatchSession()
                        break
                    }
                } else {
                    val elapsedMs = now - watchSessionStartMs
                    val milestone = (elapsedMs / CONTINUOUS_WATCH_ALERT_MS).toInt()
                    if (milestone >= 1 && milestone > lastNotifiedMilestone && alertsEnabledCombined) {
                        lastNotifiedMilestone = milestone
                        val minutes = (elapsedMs / 60_000L).toInt().coerceAtLeast(1)
                        triggerLongWatchNotification(minutes)
                    }
                }
                delay(WATCH_TICK_INTERVAL_MS)
            }
        }
    }

    private fun triggerLongWatchNotification(minutes: Int) {
        if (!alertsEnabledCombined) return
        val prompt = ContinuousWatchMessages.pickForMinutes(minutes)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (notificationManager.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "Scroly Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    enableVibration(true)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }

        val intent = Intent(this, Class.forName("com.example.MainActivity"))
        val pendingIntent = PendingIntent.getActivity(
            this, 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setContentTitle(prompt.title)
            .setContentText(prompt.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(prompt.message))
            .setSmallIcon(com.example.R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(LONG_WATCH_NOTIFICATION_ID, notification)

        val logLine = "WatchAlert: sent minutes=$minutes"
        Log.d(TAG_WATCH_ALERT, logLine)
        val appCtx = applicationContext ?: return
        val timestamp = DebugLogManager.currentTimestamp()
        serviceScope.launch(fileLogDispatcher) {
            DebugLogManager.appendReelCount(appCtx, "[$timestamp] $logLine\n")
        }
    }

    private fun observeFocusBlockEvents() {
        focusBlockJob?.cancel()
        focusBlockJob = serviceScope.launch {
            ScrollAccessibilityService.focusBlockEvent.collect { message ->
                if (!isServiceDestroyed) {
                    showFocusBlockPill(message)
                }
            }
        }
    }

    private fun showFocusBlockPill(message: String) {
        val wm = windowManager ?: return
        val existingText = focusPillView as? TextView
        if (existingText != null) {
            existingText.text = message
            scheduleFocusPillDismiss()
            return
        }

        val density = resources.displayMetrics.density
        val padH = (18 * density).toInt()
        val padV = (11 * density).toInt()
        val radiusPx = 28f * density
        val strokePx = (1.2f * density).toInt().coerceAtLeast(1)

        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(android.graphics.Color.argb(242, 26, 22, 18))
            setStroke(strokePx, android.graphics.Color.argb(210, 239, 68, 68))
        }

        val textView = TextView(this).apply {
            text = message
            setTextColor(android.graphics.Color.parseColor("#FAF6EE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(padH, padV, padH, padV)
            background = pillBg
            elevation = 10f * density
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (64 * density).toInt()
        }

        try {
            wm.addView(textView, params)
            focusPillView = textView
            scheduleFocusPillDismiss()
        } catch (e: Exception) {
            Log.e(TAG_OVERLAY_WINDOW, "Error adding focus mode pill", e)
            focusPillView = null
        }
    }

    private fun scheduleFocusPillDismiss() {
        focusPillDismissJob?.cancel()
        focusPillDismissJob = serviceScope.launch {
            delay(FOCUS_PILL_DURATION_MS)
            removeFocusBlockPill()
        }
    }

    private fun removeFocusBlockPill() {
        focusPillDismissJob?.cancel()
        focusPillDismissJob = null
        val view = focusPillView ?: return
        focusPillView = null
        try {
            windowManager?.removeView(view)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        isServiceDestroyed = true
        visibilityJob?.cancel()
        visibilityJob = null
        prefsJob?.cancel()
        prefsJob = null
        alertsPrefJob?.cancel()
        alertsPrefJob = null
        watchTickerJob?.cancel()
        watchTickerJob = null
        focusBlockJob?.cancel()
        focusBlockJob = null
        removeFocusBlockPill()
        timerJob?.cancel()
        timerJob = null
        if (isOverlayAdded) {
            hideOverlayWindow()
            val appCtx = applicationContext
            if (appCtx != null) {
                val timestamp = DebugLogManager.currentTimestamp()
                DebugLogManager.appendReelCount(
                    appCtx,
                    "[$timestamp] overlay window GONE (removeView) | reason=service_destroyed\n"
                )
            }
        }
        serviceJob.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }
}

@Composable
fun OverlayScreen(
    repository: com.example.data.ScrollRepository,
    initialScale: Float = 1.0f,
    initialTransparency: Float = 0.85f,
    initialDarkTheme: Boolean = true
) {
    val overlayTransparency by repository.preferencesManager.overlayTransparencyFlow.collectAsState(initial = initialTransparency)
    val overlayScale by repository.preferencesManager.overlayScaleFlow.collectAsState(initial = initialScale)
    val overlayDarkTheme by repository.preferencesManager.overlayDarkThemeFlow.collectAsState(initial = initialDarkTheme)
    val safeScale = overlayScale.coerceIn(0.7f, 1.6f)

    val currentApp by ScrollAccessibilityService.currentApp.collectAsState(initial = "")
    val isYtShortsActive by ScrollAccessibilityService.overlayYtShortsActive.collectAsState(initial = false)
    val isInstaReelsActive by ScrollAccessibilityService.overlayInstaReelsActive.collectAsState(initial = false)
    val isFbReelsActive by ScrollAccessibilityService.overlayFbReelsActive.collectAsState(initial = false)

    // Show the counter ONLY inside Instagram Reels, Facebook Reels, and YouTube Shorts.
    // currentApp and overlay*Active are updated immediately on window changes and after 2 consecutive layout misses.
    val isSupportedApp =
        (currentApp.contains("instagram", ignoreCase = true) && isInstaReelsActive) ||
                (currentApp.contains("facebook", ignoreCase = true) && isFbReelsActive) ||
                (currentApp.contains("youtube", ignoreCase = true) && isYtShortsActive)

    if (!isSupportedApp) {
        Box(modifier = Modifier.size(0.dp))
        return
    }

    val todayTotal by ScrollAccessibilityService.todayTotal.collectAsState()
    val dailyGoal by ScrollAccessibilityService.dailyGoal.collectAsState()
    val dailyProtectionEnabled by ScrollAccessibilityService.dailyProtectionEnabled.collectAsState()

    // 10 seconds inactivity auto-hide mechanism
    val lastScrollTime by ScrollAccessibilityService.lastScrollTime.collectAsState()
    var lastTouchTime by remember { mutableStateOf(0L) }
    var isVisibleByActivity by remember { mutableStateOf(true) }

    LaunchedEffect(lastScrollTime, currentApp, lastTouchTime) {
        isVisibleByActivity = true
        delay(10000) // Auto-hide after 10 seconds of inactivity
        isVisibleByActivity = false
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (isVisibleByActivity) overlayTransparency else 0.0f,
        animationSpec = if (isVisibleByActivity) tween(durationMillis = 80) else snap(),
        label = "overlay_auto_hide_alpha"
    )

    if (overlayAlpha <= 0.01f) {
        Box(modifier = Modifier.size(0.dp))
        return
    }

    val isGoalBreached = todayTotal >= dailyGoal
    val ratio = if (dailyGoal > 0) todayTotal.toFloat() / dailyGoal.toFloat() else 0f
    val overCount = todayTotal - dailyGoal
    val estimatedMinutes = (todayTotal * 12) / 60
    val overlayMood = mascotMoodFor(ratio, estimatedMinutes)
    val brainLevel = brainLevelFor(overlayMood)

    // Pulse/shake trigger (every 20 reels, or when the limit is crossed)
    var isAnimActive by remember { mutableStateOf(false) }
    var animTriggerCount by remember { mutableStateOf(0) }
    var prevTotal by remember { mutableStateOf(todayTotal) }

    LaunchedEffect(todayTotal) {
        val crossedLimit = (todayTotal >= dailyGoal && prevTotal < dailyGoal && dailyGoal > 0)
        val isEvery20 = (todayTotal > 0 && todayTotal % 20 == 0 && todayTotal != prevTotal)
        if (crossedLimit || isEvery20) {
            isAnimActive = true
            animTriggerCount++
        }
        prevTotal = todayTotal
    }

    LaunchedEffect(animTriggerCount) {
        if (animTriggerCount > 0) {
            delay(4000) // Pulse/shake for 4 seconds
            isAnimActive = false
        }
    }

    val themeColorBg = if (overlayDarkTheme) {
        if (isGoalBreached) Color(0xEE2D1B1B) else Color(0xEE1A1A1A)
    } else {
        if (isGoalBreached) Color(0xEEFDE8E8) else Color(0xEEF5F5F5)
    }

    val themeColorTxt = if (overlayDarkTheme) {
        if (isGoalBreached) Color(0xFFF87171) else Color.White
    } else {
        if (isGoalBreached) Color(0xFFDC2626) else Color.Black
    }

    val borderColor = if (isGoalBreached) {
        if (overlayDarkTheme) Color(0xFF7F1D1D).copy(alpha = 0.5f) else Color(0xFFFCA5A5).copy(alpha = 0.5f)
    } else {
        if (overlayDarkTheme) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.15f)
    }

    val cornerRadius = (16f * safeScale).dp
    Box(
        modifier = Modifier
            .alpha(overlayAlpha)
            .clip(RoundedCornerShape(cornerRadius))
            .background(themeColorBg)
            .border(1.dp, borderColor, RoundedCornerShape(cornerRadius))
            .padding(horizontal = (14f * safeScale).dp, vertical = (8f * safeScale).dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            BrainPulse(active = isAnimActive, overCount = overCount) {
                // minAnimatedSize = 96.dp -> uses the light still image here (no animated GIF decoding = no lag)
                AnimatedBrain(
                    level = brainLevel,
                    size = (30f * safeScale).dp,
                    minAnimatedSize = 96.dp
                )
            }
            Spacer(modifier = Modifier.width((8f * safeScale).dp))
            AnimatedOverlayCounter(
                count = todayTotal,
                showLimitReached = isGoalBreached && dailyProtectionEnabled,
                textColor = themeColorTxt,
                scale = safeScale
            )
        }
    }
}

/**
 * Heartbeat + shake. The infinite transition exists ONLY while [active] is true, and its values
 * are read inside graphicsLayer {} (draw phase), so nothing recomposes on every frame.
 */
@Composable
private fun BrainPulse(
    active: Boolean,
    overCount: Int,
    content: @Composable () -> Unit
) {
    if (!active) {
        content()
        return
    }

    val scaleDuration = when {
        overCount >= 200 -> 120
        overCount >= 100 -> 240
        overCount > 0 -> 480
        else -> 1000
    }
    val minScale = when {
        overCount >= 200 -> 0.75f
        overCount >= 100 -> 0.82f
        overCount > 0 -> 0.90f
        else -> 0.95f
    }
    val maxScale = when {
        overCount >= 200 -> 1.4f
        overCount >= 100 -> 1.25f
        overCount > 0 -> 1.12f
        else -> 1.05f
    }
    val rotDuration = when {
        overCount >= 200 -> 90
        overCount >= 100 -> 160
        overCount > 0 -> 350
        else -> 1000
    }
    val maxRot = when {
        overCount >= 200 -> 15f
        overCount >= 100 -> 8f
        overCount > 0 -> 3f
        else -> 0f
    }

    val transition = rememberInfiniteTransition(label = "brain")
    val scale by transition.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(scaleDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    val rotation by transition.animateFloat(
        initialValue = -maxRot,
        targetValue = maxRot,
        animationSpec = infiniteRepeatable(
            animation = tween(rotDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rotation"
    )

    Box(
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            rotationZ = rotation
        },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun AnimatedOverlayCounter(
    count: Int,
    showLimitReached: Boolean,
    textColor: Color,
    scale: Float = 1.0f
) {
    AnimatedContent(
        targetState = showLimitReached,
        transitionSpec = {
            fadeIn(animationSpec = tween(150)).togetherWith(fadeOut(animationSpec = tween(100)))
        },
        label = "overlay_limit_toggle"
    ) { limitReached ->
        if (limitReached) {
            Text(
                text = "LIMIT REACHED",
                color = textColor,
                fontFamily = GroteskFontFamily,
                fontSize = (13f * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
        } else {
            val digits = count.coerceAtLeast(0).toString()
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (index in digits.indices) {
                    val placeFromRight = digits.length - 1 - index
                    key(placeFromRight) {
                        AnimatedContent(
                            targetState = digits[index],
                            transitionSpec = {
                                // Digit rolls upward like an odometer. Short + light so it never lags.
                                (slideInVertically(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing)
                                ) { fullHeight -> fullHeight } + fadeIn(tween(120)))
                                    .togetherWith(
                                        slideOutVertically(
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        ) { fullHeight -> -fullHeight } + fadeOut(tween(100))
                                    )
                                    // snap() = no animated resize -> no layout pass on every frame
                                    .using(SizeTransform(clip = true) { _, _ -> snap() })
                            },
                            label = "overlay_digit_$placeFromRight"
                        ) { targetDigit ->
                            Text(
                                text = targetDigit.toString(),
                                color = textColor,
                                style = ScrolyTextStyles.overlayCounter.copy(
                                    fontSize = (18f * scale).sp,
                                    lineHeight = (22f * scale).sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
