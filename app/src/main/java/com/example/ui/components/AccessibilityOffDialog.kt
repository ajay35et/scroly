package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.ui.screens.isAccessibilityServiceEnabled
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.WarmCardSurface

/**
 * Shows a card when the app's accessibility permission is OFF (tracking is dead without it).
 * Re-checks every time the app comes to the foreground, so it disappears by itself once the
 * user turns the permission back on and returns to the app.
 */
@Composable
fun AccessibilityOffDialogHost() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                show = !isAccessibilityServiceEnabled(context)
            }
        }
        show = !isAccessibilityServiceEnabled(context)
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    if (!show) return

    Dialog(
        onDismissRequest = { show = false },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeMedium, RoundedCornerShape(28.dp))
                    .padding(24.dp)
                    .testTag("accessibility_off_dialog_card"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrainMascot(mood = MascotMood.TIRED, size = 96.dp)

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Tracking is off 😴",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPureWhite,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Accessibility permission got switched off, so reels and shorts are not being counted. " +
                        "Tap the button, pick Scroly in the list and turn it on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryWarm,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScrolyPrimaryButton(
                        text = "Turn it on",
                        onClick = { openAccessibilitySettings(context) },
                        modifier = Modifier.fillMaxWidth().testTag("accessibility_off_turn_on")
                    )
                    ScrolyOutlinedButton(
                        text = "Later",
                        onClick = { show = false },
                        modifier = Modifier.fillMaxWidth().testTag("accessibility_off_later")
                    )
                }
            }
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        // No settings screen to open. Nothing else we can do.
    }
}
