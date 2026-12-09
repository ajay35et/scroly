package com.example.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.service.ScrollAccessibilityService
import com.example.ui.components.BrainMascot
import com.example.ui.components.MascotMood
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MoodScene
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.ScrolyTheme
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmCream
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.WinGreenChipBg
import kotlinx.coroutines.delay

private data class OnboardingStoryStep(
    val scene: MoodScene,
    val mood: MascotMood,
    val showCrown: Boolean,
    val stickerNote: String,
    val title: String,
    val subtitle: String,
    val ctaLabel: String
)

@Composable
fun OnboardingScreen(
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    var currentStep by remember { mutableIntStateOf(0) }

    var isAccessibilityGranted by remember { mutableStateOf(false) }
    var isOverlayGranted by remember { mutableStateOf(false) }
    var isNotificationsGranted by remember { mutableStateOf(false) }

    fun checkPermissions() {
        isAccessibilityGranted = isAccessibilityServiceEnabled(context)
        isOverlayGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
        isNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            checkPermissions()
            delay(1500)
        }
    }

    val storySteps = remember {
        listOf(
            OnboardingStoryStep(
                scene = MoodScene.NIGHT,
                mood = MascotMood.HYPNOTIZED,
                showCrown = false,
                stickerNote = "3am again? 👀",
                title = "Stuck in the loop?",
                subtitle = "One quick reel turns into 60 before you even notice 🧠",
                ctaLabel = "Let's go"
            ),
            OnboardingStoryStep(
                scene = MoodScene.LOSING,
                mood = MascotMood.WORN_OUT,
                showCrown = false,
                stickerNote = "Lao, mobile do idhar",
                title = "Your brain is tired 😴",
                subtitle = "Doomscrolling drains your focus. Let's rescue your attention.",
                ctaLabel = "Save my brain"
            ),
            OnboardingStoryStep(
                scene = MoodScene.MORNING,
                mood = MascotMood.HAPPY,
                showCrown = true,
                stickerNote = "fresh start ✨",
                title = "Lock reels, keep streaks 🔥",
                subtitle = "Set a daily reel budget, battle friends, and defend your crown 👑",
                ctaLabel = "Set up shield"
            )
        )
    }

    val activeScene = if (currentStep < storySteps.size) storySteps[currentStep].scene else MoodScene.WIN

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = activeScene.stops + listOf(WarmObsidianBg)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top step indicator & skip shortcut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { index ->
                        val active = index == currentStep
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 28.dp else 10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) GoldPrimary else Color.White.copy(alpha = 0.25f)
                                )
                                .clickable { currentStep = index }
                        )
                    }
                }

                if (currentStep < 3) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondaryWarm,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { currentStep = 3 }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                } else {
                    Text(
                        text = "Step 4 of 4",
                        style = MaterialTheme.typography.labelMedium,
                        color = WarmCream
                    )
                }
            }

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    fadeIn(tween(260)) togetherWith fadeOut(tween(180))
                },
                label = "onboarding_step",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) { step ->
                if (step < storySteps.size) {
                    val item = storySteps[step]
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))

                        // Hero Mascot Pose
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = item.stickerNote,
                                style = ScrolyTextStyles.handwrittenNote,
                                color = WarmCream
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .size(210.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, GlassStrokeMedium, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                BrainMascot(
                                    mood = item.mood,
                                    size = 160.dp,
                                    showCrown = item.showCrown,
                                    showHands = true,
                                    animateBounce = true
                                )
                            }

                            Spacer(modifier = Modifier.height(28.dp))

                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.displaySmall,
                                color = TextWarmWhite,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextSecondaryWarm,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        // Thumb-friendly bottom CTA + privacy reassurance
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ScrolyPrimaryButton(
                                text = item.ctaLabel,
                                onClick = { currentStep = step + 1 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_next_step_$step")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "🔒 Nothing leaves your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondaryWarm
                            )
                        }
                    }
                } else {
                    // Step 4: Permissions & Shield Activation
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BrainMascot(
                            mood = if (isAccessibilityGranted && isOverlayGranted) MascotMood.HAPPY else MascotMood.OKAY,
                            size = 104.dp,
                            showCrown = isAccessibilityGranted && isOverlayGranted,
                            showHands = true
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Activate your shield",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextWarmWhite,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Grant access so Scroly can count reels and lock apps on time. Nothing leaves your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondaryWarm,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        PermissionCard(
                            title = "1. Accessibility Service",
                            description = "Counts Reels & Shorts accurately on Instagram, YouTube, and Facebook. Everything stays 100% on-device.",
                            isGranted = isAccessibilityGranted,
                            icon = Icons.Rounded.AccessibilityNew,
                            onAction = {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        PermissionCard(
                            title = "2. Display Over Other Apps",
                            description = "Shows your floating reel counter and lock screen right when you cross your daily limit.",
                            isGranted = isOverlayGranted,
                            icon = Icons.Rounded.Layers,
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    context.startActivity(intent)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        PermissionCard(
                            title = "3. Post Notifications",
                            description = "Keeps your live shield running smoothly and sends streak & limit reminders.",
                            isGranted = isNotificationsGranted,
                            icon = Icons.Rounded.NotificationsActive,
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        ScrolyPrimaryButton(
                            text = "Let's go",
                            icon = Icons.Rounded.Lock,
                            onClick = {
                                if (isAccessibilityGranted && isOverlayGranted) {
                                    onCompleted()
                                }
                            },
                            enabled = isAccessibilityGranted && isOverlayGranted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_activate_button")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        ScrolyOutlinedButton(
                            text = "Explore app for now",
                            onClick = onCompleted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_bypass_button")
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    isGranted: Boolean,
    onAction: () -> Unit,
    icon: ImageVector = Icons.Rounded.Shield
) {
    val accent = if (isGranted) WinGreen else GoldPrimary
    val containerBg = if (isGranted) WinGreenChipBg.copy(alpha = 0.72f) else WarmCardSurface
    val borderCol = if (isGranted) WinGreen.copy(alpha = 0.45f) else GlassStrokeSoft

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerBg),
        border = BorderStroke(1.dp, borderCol),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScrolyIconBadge(
                        icon = icon,
                        tint = accent,
                        size = 38.dp,
                        iconSize = 20.dp,
                        cornerRadius = 12.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWarmWhite
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isGranted) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(WinGreenChipBg)
                            .border(1.dp, WinGreen.copy(alpha = 0.4f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Granted",
                            tint = WinGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = WinGreen
                        )
                    }
                } else {
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = OnGoldDark
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp),
                        shape = CircleShape
                    ) {
                        Text(
                            text = "Grant",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = ScrolyTheme.colors.textSecondary
            )
        }
    }
}

fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expectedComponentName = ComponentName(context, ScrollAccessibilityService::class.java)
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return enabledServices.split(":").any {
        ComponentName.unflattenFromString(it) == expectedComponentName
    }
}
