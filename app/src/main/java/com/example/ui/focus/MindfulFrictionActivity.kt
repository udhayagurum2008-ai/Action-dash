package com.example.ui.focus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.PulseZeroApplication
import com.example.R
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.PulseZeroTheme
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TelemetryCoral
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen Mindful Friction intervention activity launched by FocusBlockerService
 * when a restricted app is opened. Forces a 5–10s breathing pause + intention tag before
 * granting a timed pass (5 min or 15 min), or cleanly returns to Home if Hard Blocked.
 */
class MindfulFrictionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: "Restricted App"
        val ruleName = intent.getStringExtra(EXTRA_RULE_NAME) ?: "Focus Mode"
        val reason = intent.getStringExtra(EXTRA_REASON) ?: "Focus rule active"
        val frictionSeconds = intent.getIntExtra(EXTRA_FRICTION_SECONDS, 5)
        val isHardBlock = intent.getBooleanExtra(EXTRA_HARD_BLOCK, false)

        val app = application as? PulseZeroApplication

        setContent {
            PulseZeroTheme(amoledBlack = true) {
                MindfulFrictionOverlayContent(
                    appName = appName,
                    ruleName = ruleName,
                    reason = reason,
                    frictionSeconds = frictionSeconds,
                    isHardBlock = isHardBlock,
                    onExitToFocus = {
                        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        startActivity(homeIntent)
                        finish()
                    },
                    onGrantPass = { intention, minutes ->
                        lifecycleScope.launch {
                            app?.container?.repository?.grantIntentionPass(
                                packageName = targetPackage,
                                intentionTag = intention,
                                passMinutes = minutes
                            )
                            finish()
                        }
                    }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_PACKAGE = "extra_package"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_RULE_NAME = "extra_rule_name"
        private const val EXTRA_REASON = "extra_reason"
        private const val EXTRA_FRICTION_SECONDS = "extra_friction_seconds"
        private const val EXTRA_HARD_BLOCK = "extra_hard_block"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String,
            ruleName: String,
            reason: String,
            frictionSeconds: Int,
            isHardBlock: Boolean
        ): Intent = Intent(context, MindfulFrictionActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_PACKAGE, packageName)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_RULE_NAME, ruleName)
            putExtra(EXTRA_REASON, reason)
            putExtra(EXTRA_FRICTION_SECONDS, frictionSeconds)
            putExtra(EXTRA_HARD_BLOCK, isHardBlock)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MindfulFrictionOverlayContent(
    appName: String,
    ruleName: String,
    reason: String,
    frictionSeconds: Int,
    isHardBlock: Boolean,
    onExitToFocus: () -> Unit,
    onGrantPass: (intentionTag: String, passMinutes: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCountdown = frictionSeconds.coerceAtLeast(if (isHardBlock) 0 else 5)
    var remainingSeconds by remember(totalCountdown) { mutableIntStateOf(totalCountdown) }
    var selectedIntention by remember { mutableStateOf("Quick Reply") }

    val intentions = listOf("Quick Reply", "Work Lookup", "Scheduled Check", "Learning", "Just Browsing")

    LaunchedEffect(totalCountdown, isHardBlock) {
        if (!isHardBlock) {
            while (remainingSeconds > 0) {
                delay(1_000L)
                remainingSeconds--
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "breathingHalo")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("mindful_friction_overlay")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_mindful_calm_1796356669229),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.24f,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Rule Context Pill
            Surface(
                color = if (isHardBlock) TelemetryCoral.copy(alpha = 0.16f) else ElectricMint.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (isHardBlock) TelemetryCoral.copy(alpha = 0.5f) else ElectricMint.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isHardBlock) Icons.Default.Lock else Icons.Default.SelfImprovement,
                        contentDescription = null,
                        tint = if (isHardBlock) TelemetryCoral else ElectricMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$ruleName · $appName",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isHardBlock) TelemetryCoral else ElectricMint
                    )
                }
            }

            // Center Breathing Halo + Countdown
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = this.center
                        val maxR = size.minDimension / 2f
                        val ringColor = if (isHardBlock) TelemetryCoral else ElectricMint
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(ringColor.copy(alpha = 0.26f), Color.Transparent),
                                center = center,
                                radius = maxR * breathScale
                            ),
                            radius = maxR * breathScale,
                            center = center
                        )
                        drawCircle(
                            color = PrecisionCyan.copy(alpha = 0.35f),
                            radius = maxR * 0.68f * breathScale,
                            center = center,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isHardBlock) "LOCKED" else if (remainingSeconds > 0) "${remainingSeconds}s" else "READY",
                            style = TabularHeroStyle,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = when {
                                isHardBlock -> "Strict Mode Active"
                                remainingSeconds > 2 -> "Breathe in slowly..."
                                remainingSeconds > 0 -> "Exhale & decide..."
                                else -> "Choose mindfully"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (isHardBlock) "$appName is paused" else "Take a Mindful Breath",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!isHardBlock) {
                    Text(
                        text = "What's your intention?",
                        style = MaterialTheme.typography.titleSmall,
                        color = ElectricMint
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        intentions.forEach { tag ->
                            FilterChip(
                                selected = selectedIntention == tag,
                                onClick = { selectedIntention = tag },
                                label = { Text(tag) },
                                modifier = Modifier.testTag("intention_chip_${tag.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            // Bottom Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExitToFocus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("mindful_exit_focus_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricMint,
                        contentColor = Color(0xFF022018)
                    )
                ) {
                    Text("Stay Focused — Close App", style = MaterialTheme.typography.titleMedium)
                }

                if (!isHardBlock) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onGrantPass(selectedIntention, 5) },
                            enabled = remainingSeconds == 0,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("grant_5m_pass_button")
                        ) {
                            Text(if (remainingSeconds > 0) "Wait ${remainingSeconds}s" else "5 min Pass")
                        }
                        OutlinedButton(
                            onClick = { onGrantPass(selectedIntention, 15) },
                            enabled = remainingSeconds == 0,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("grant_15m_pass_button")
                        ) {
                            Text(if (remainingSeconds > 0) "Wait ${remainingSeconds}s" else "15 min Pass")
                        }
                    }
                }
            }
        }
    }
}
