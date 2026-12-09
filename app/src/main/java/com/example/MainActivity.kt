package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.data.DailyScroll
import com.example.receiver.ScrollResetReceiver
import com.example.ui.components.BrainMascot
import com.example.ui.components.MascotMood
import com.example.ui.screens.BlocksScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoodResultScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PaywallScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NavBarWarmBg
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.WarmObsidianBg
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Toast.makeText(this, "Notifications enabled!", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        // Schedule daily midnight reset and widget updates
        ScrollResetReceiver.scheduleMidnightReset(this)
        com.example.receiver.ScrollWidgetProvider.updateAllWidgets(this)

        // Request runtime notification permission on Android 13+
        requestNotificationPermission()

        setContent {
            MyApplicationTheme {
                val repository = (application as ScrollApplication).repository
                val onboardingCompleted by repository.preferencesManager.onboardingCompletedFlow.collectAsState(initial = false)
                var showSplash by remember { mutableStateOf(true) }

                LaunchedEffect(Unit) {
                    delay(850)
                    showSplash = false
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = WarmObsidianBg
                ) {
                    AnimatedContent(
                        targetState = if (showSplash) 0 else if (onboardingCompleted) 2 else 1,
                        transitionSpec = {
                            fadeIn(tween(260)) togetherWith fadeOut(tween(180))
                        },
                        label = "root_flow_switch"
                    ) { stage ->
                        when (stage) {
                            // Screen 1: Splash (#0A0907 + pink brain mascot, no text)
                            0 -> SplashMascotView()
                            // Screen 2: Gamified Onboarding
                            1 -> OnboardingScreen(
                                onCompleted = {
                                    val scope = LifecycleOwnerKtx.getScope(this@MainActivity)
                                    scope.launch {
                                        repository.preferencesManager.setOnboardingCompleted(true)
                                    }
                                }
                            )
                            // Main 3-Tab Container (Today / Blocks / Account)
                            else -> MainTabbedContainer(repository = repository)
                        }
                    }
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun SplashMascotView() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg),
        contentAlignment = Alignment.Center
    ) {
        BrainMascot(
            mood = MascotMood.HAPPY,
            size = 148.dp,
            showCrown = false,
            showHands = true,
            animateBounce = true
        )
    }
}

object LifecycleOwnerKtx {
    fun getScope(activity: ComponentActivity): androidx.lifecycle.LifecycleCoroutineScope {
        return activity.lifecycleScope
    }
}

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun MainTabbedContainer(
    repository: com.example.data.ScrollRepository
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var blocksInitialSubTab by remember { mutableIntStateOf(0) }
    var showPaywall by remember { mutableStateOf(false) }
    var moodResultState by remember { mutableStateOf<Boolean?>(null) } // true = Win, false = Lose

    val todayScroll by repository.getTodayScrollFlow().collectAsState(initial = DailyScroll(""))
    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val currentStreak by repository.preferencesManager.currentStreakFlow.collectAsState(initial = 0)

    val tabs = remember {
        listOf(
            NavTabItem("Today", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
            NavTabItem("Blocks", Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_tab_blocks"),
            NavTabItem("Account", Icons.Rounded.Person, Icons.Outlined.Person, "nav_tab_settings")
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = WarmObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                Column {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = GlassStrokeSoft
                    )
                    NavigationBar(
                        containerColor = NavBarWarmBg,
                        contentColor = GoldPrimary,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEachIndexed { index, item ->
                            val isSelected = selectedTab == index
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (index == 1 && selectedTab != 1) {
                                        blocksInitialSubTab = 0
                                    }
                                    selectedTab = index
                                },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = GoldPrimary,
                                    selectedTextColor = GoldPrimary,
                                    indicatorColor = GoldPrimary.copy(alpha = 0.16f),
                                    unselectedIconColor = TextWarmGrey,
                                    unselectedTextColor = TextWarmGrey
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "main_tab_transition"
                ) { tab ->
                    when (tab) {
                        0 -> DashboardScreen(
                            repository = repository,
                            onOpenBattle = {
                                blocksInitialSubTab = 1
                                selectedTab = 1
                            },
                            onOpenPaywall = { showPaywall = true },
                            onOpenMoodResult = { isWin -> moodResultState = isWin }
                        )
                        1 -> BlocksScreen(
                            repository = repository,
                            initialSubTab = blocksInitialSubTab,
                            onOpenPaywall = { showPaywall = true }
                        )
                        else -> SettingsScreen(
                            repository = repository,
                            onOpenPaywall = { showPaywall = true }
                        )
                    }
                }
            }
        }

        // Full-Screen Paywall Overlay (Screen 6)
        if (showPaywall) {
            PaywallScreen(onDismiss = { showPaywall = false })
        }

        // Full-Screen Win / Lose Mood Result Overlay (Screen 7)
        moodResultState?.let { isWin ->
            MoodResultScreen(
                isWin = isWin,
                todayCount = todayScroll.total,
                dailyGoal = dailyGoal,
                streak = currentStreak,
                onDismiss = { moodResultState = null },
                onLockNow = {
                    scope.launch {
                        repository.preferencesManager.setDailyProtectionEnabled(true)
                    }
                }
            )
        }
    }
}
