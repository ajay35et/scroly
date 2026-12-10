package com.example.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.data.DailyScroll
import com.example.ui.components.AnimatedBrain
import com.example.ui.components.brainLevelFor
import com.example.ui.components.mascotMoodFor
import com.example.ui.theme.GroteskFontFamily
import com.example.ui.theme.ScrolyTextStyles
import com.example.utils.MotivationalMessages
import kotlinx.coroutines.*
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
    private var layoutParams: WindowManager.LayoutParams? = null

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private var activeMinutes = 0
    private var timerJob: Job? = null

    companion object {
        const val NOTIFICATION_ID = 888
        const val CHANNEL_ID = "scroll_guardian_monitor_channel"
        private var isServiceRunning = false
        fun isRunning(): Boolean = isServiceRunning
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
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

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = savedX
                y = savedY
            }

            layoutParams = params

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
                                    windowManager?.updateViewLayout(this, params)
                                } catch (e: Exception) {
                                    e.printStackTrace()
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
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    OverlayScreen(repository = repository)
                }
            }

            container.addView(composeView)
            overlayView = container

            // Crucial: Set lifecycle, viewModelStore, and savedState owners on the root container of the Window
            container.setViewTreeLifecycleOwner(this@ScrollForegroundService)
            container.setViewTreeViewModelStoreOwner(this@ScrollForegroundService)
            container.setViewTreeSavedStateRegistryOwner(this@ScrollForegroundService)

            // Also set them on the child ComposeView for absolute compatibility
            composeView.setViewTreeLifecycleOwner(this@ScrollForegroundService)
            composeView.setViewTreeViewModelStoreOwner(this@ScrollForegroundService)
            composeView.setViewTreeSavedStateRegistryOwner(this@ScrollForegroundService)

            try {
                windowManager?.addView(overlayView, params)
            } catch (e: Exception) {
                e.printStackTrace()
            }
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

    override fun onDestroy() {
        isServiceRunning = false
        timerJob?.cancel()
        serviceJob.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)

        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        super.onDestroy()
    }
}

@Composable
fun OverlayScreen(
    repository: com.example.data.ScrollRepository
) {
    // Collect the current package name from ScrollAccessibilityService
    val currentApp by ScrollAccessibilityService.currentApp.collectAsState(initial = "")
    val isYtShortsActive by ScrollAccessibilityService.isYtShortsActive.collectAsState(initial = false)
    val isInstaReelsActive by ScrollAccessibilityService.isInstaReelsActive.collectAsState(initial = false)
    // TEMP: show overlay in all of Instagram until Reels fingerprint is calibrated from TreeDump. Revert to (&& isInstaReelsActive) afterwards.
    val isSupportedApp = remember(currentApp, isYtShortsActive, isInstaReelsActive) {
        currentApp.contains("facebook", ignoreCase = true) ||
                currentApp.contains("instagram", ignoreCase = true) ||
                (currentApp.contains("youtube", ignoreCase = true) && isYtShortsActive)
    }

    if (!isSupportedApp) {
        Box(modifier = Modifier.size(0.dp))
        return
    }

    val todayTotal by ScrollAccessibilityService.todayTotal.collectAsState()
    val overlayTransparency by repository.preferencesManager.overlayTransparencyFlow.collectAsState(initial = 0.85f)
    val overlayDarkTheme by repository.preferencesManager.overlayDarkThemeFlow.collectAsState(initial = true)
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
        animationSpec = tween(durationMillis = 500),
        label = "overlay_auto_hide_alpha"
    )

    if (overlayAlpha <= 0.01f) {
        // Completely skip rendering when hidden to avoid any touch capture issues
        Box(modifier = Modifier.size(0.dp))
        return
    }

    val isGoalBreached = todayTotal >= dailyGoal
    val ratio = if (dailyGoal > 0) todayTotal.toFloat() / dailyGoal.toFloat() else 0f
    val overCount = todayTotal - dailyGoal
    val estimatedMinutes = (todayTotal * 12) / 60
    val overlayMood = mascotMoodFor(ratio, estimatedMinutes)
    val brainLevel = brainLevelFor(overlayMood)

    // Animated states for controlling the pulsing/shaking trigger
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

    // Compose Infinite Transition for brain heartbeat & shaking animation
    val infiniteTransition = rememberInfiniteTransition(label = "brain")
    
    // Customize scale range and speed based on overcount
    val animDurationScale = when {
        overCount >= 200 -> 120 // Ultra rapid heartbeat for 200+
        overCount >= 100 -> 240 // Fast heartbeat for 100+
        overCount > 0 -> 480 // Medium heartbeat for tired 0-100 overcount
        else -> 1000 // Calm, slow heartbeat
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

    val scale by infiniteTransition.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(animDurationScale, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    // Shaking rotation animation
    val animDurationRotate = when {
        overCount >= 200 -> 90 // High speed panic shake
        overCount >= 100 -> 160 // Fast shake
        overCount > 0 -> 350 // Medium sway
        else -> 1000 // No shake
    }

    val maxRot = when {
        overCount >= 200 -> 15f
        overCount >= 100 -> 8f
        overCount > 0 -> 3f
        else -> 0f
    }

    val rotation by infiniteTransition.animateFloat(
        initialValue = -maxRot,
        targetValue = maxRot,
        animationSpec = infiniteRepeatable(
            animation = tween(animDurationRotate, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rotation"
    )

    // Smoothly interpolate between active animating state and standard static state
    val smoothScale by animateFloatAsState(
        targetValue = if (isAnimActive) scale else 1.0f,
        animationSpec = tween(durationMillis = 300),
        label = "smooth_scale"
    )

    val smoothRotation by animateFloatAsState(
        targetValue = if (isAnimActive) rotation else 0.0f,
        animationSpec = tween(durationMillis = 300),
        label = "smooth_rotation"
    )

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

    Box(
        modifier = Modifier
            .alpha(overlayAlpha)
            .clip(RoundedCornerShape(16.dp))
            .background(themeColorBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Animated HD Brain icon
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = smoothScale
                    scaleY = smoothScale
                    rotationZ = smoothRotation
                },
                contentAlignment = Alignment.Center
            ) {
                AnimatedBrain(
                    level = brainLevel,
                    size = 30.dp,
                    minAnimatedSize = 24.dp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            AnimatedOverlayCounter(
                count = todayTotal,
                showLimitReached = isGoalBreached && dailyProtectionEnabled,
                textColor = themeColorTxt
            )
        }
    }
}

@Composable
private fun AnimatedOverlayCounter(
    count: Int,
    showLimitReached: Boolean,
    textColor: Color
) {
    var previousCount by remember { mutableIntStateOf(count) }
    val isIncreasing = count >= previousCount
    val bumpScale = remember { Animatable(1f) }

    LaunchedEffect(count) {
        if (count != previousCount) {
            previousCount = count
            bumpScale.snapTo(1f)
            bumpScale.animateTo(
                targetValue = 1.18f,
                animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)
            )
            bumpScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    AnimatedContent(
        targetState = showLimitReached,
        transitionSpec = {
            (fadeIn(animationSpec = tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)))
                .togetherWith(fadeOut(animationSpec = tween(140)) + scaleOut(targetScale = 0.9f, animationSpec = tween(140)))
        },
        label = "overlay_limit_toggle"
    ) { limitReached ->
        if (limitReached) {
            Text(
                text = "LIMIT REACHED",
                color = textColor,
                fontFamily = GroteskFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
        } else {
            val digits = count.coerceAtLeast(0).toString()
            Row(
                modifier = Modifier
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .graphicsLayer {
                        scaleX = bumpScale.value
                        scaleY = bumpScale.value
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in digits.indices) {
                    val placeFromRight = digits.length - 1 - index
                    key(placeFromRight) {
                        val digit = digits[index]
                        AnimatedContent(
                            targetState = digit,
                            transitionSpec = {
                                val enterOffset: (Int) -> Int = { fullHeight ->
                                    if (isIncreasing) fullHeight else -fullHeight
                                }
                                val exitOffset: (Int) -> Int = { fullHeight ->
                                    if (isIncreasing) -fullHeight else fullHeight
                                }
                                (slideInVertically(
                                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                    initialOffsetY = enterOffset
                                ) + fadeIn(animationSpec = tween(durationMillis = 160)))
                                    .togetherWith(
                                        slideOutVertically(
                                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                            targetOffsetY = exitOffset
                                        ) + fadeOut(animationSpec = tween(durationMillis = 140))
                                    )
                                    .using(SizeTransform(clip = true))
                            },
                            label = "overlay_digit_$placeFromRight"
                        ) { targetDigit ->
                            Text(
                                text = targetDigit.toString(),
                                color = textColor,
                                style = ScrolyTextStyles.overlayCounter
                            )
                        }
                    }
                }
            }
        }
    }
}
