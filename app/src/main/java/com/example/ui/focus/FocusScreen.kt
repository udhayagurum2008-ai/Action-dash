package com.example.ui.focus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.FocusRuleEntity
import com.example.data.local.FocusRuleType
import com.example.ui.format.TimeFormatters
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TabularCompactStyle
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.TelemetryCoral
import com.example.ui.theme.TelemetryViolet
import com.example.ui.viewmodel.FocusRuleUiItem
import com.example.ui.viewmodel.PulseZeroUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    uiState: PulseZeroUiState,
    onSaveRule: (FocusRuleEntity) -> Unit,
    onToggleRule: (FocusRuleEntity, Boolean) -> Unit,
    onActivateStrictLock: (FocusRuleEntity, Int) -> Unit,
    onDeleteRule: (FocusRuleEntity) -> Unit,
    onGrantMindfulPass: (String, String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateSheet by remember { mutableStateOf(false) }
    var showMindfulPreviewDialog by remember { mutableStateOf(false) }
    var strictLockTarget by remember { mutableStateOf<FocusRuleEntity?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("focus_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Focus & Mindful Limits",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "App Group timers, schedules, Bedtime & breathing pauses",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showCreateSheet = true },
                    modifier = Modifier.testTag("add_focus_rule_button"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Rule")
                }
            }
        }

        // Mindful Friction Sanctuary Banner Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mindful_calm_1796356669229),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.35f,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(ObsidianBackground.copy(alpha = 0.90f), ObsidianBackground.copy(alpha = 0.55f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SelfImprovement,
                                contentDescription = null,
                                tint = ElectricMint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mindful Friction Pause",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Instead of blunt all-or-nothing blocking, intercept impulsive opens with a ${uiState.settings.defaultFrictionSeconds}s breathing animation and intention prompt before granting a timed pass.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showMindfulPreviewDialog = true },
                            modifier = Modifier.testTag("preview_mindful_friction_button")
                        ) {
                            Text("Preview Breathing Intervention")
                        }
                    }
                }
            }
        }

        // Rules List
        items(uiState.focusRules, key = { it.rule.id }) { item ->
            FocusRuleCard(
                item = item,
                onToggle = { enabled -> onToggleRule(item.rule, enabled) },
                onRequestStrictLock = { strictLockTarget = item.rule },
                onDelete = { onDeleteRule(item.rule) }
            )
        }

        // Recent Mindful Intention Passes
        if (uiState.recentIntentionPasses.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Mindful Passes",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            items(uiState.recentIntentionPasses.take(5), key = { it.id }) { pass ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${pass.intentionTag} · ${pass.passMinutes}m pass",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = pass.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = TimeFormatters.formatClock(pass.grantedAtMs),
                            style = TabularCompactStyle,
                            color = ElectricMint
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Full-screen interactive Mindful Friction Preview Dialog
    if (showMindfulPreviewDialog) {
        Dialog(
            onDismissRequest = { showMindfulPreviewDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            MindfulFrictionOverlayContent(
                appName = "Instagram",
                ruleName = "Social Media Bundle",
                reason = "Previewing PulseZero's ${uiState.settings.defaultFrictionSeconds}s mindful breathing pause.",
                frictionSeconds = uiState.settings.defaultFrictionSeconds,
                isHardBlock = false,
                onExitToFocus = { showMindfulPreviewDialog = false },
                onGrantPass = { intention, mins ->
                    onGrantMindfulPass("com.instagram.android", intention, mins)
                    showMindfulPreviewDialog = false
                }
            )
        }
    }

    // Strict Lock Confirmation Sheet
    strictLockTarget?.let { rule ->
        ModalBottomSheet(
            onDismissRequest = { strictLockTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = TelemetryCoral)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Activate Strict Lock Mode", style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    text = "While Strict Lock is active, '${rule.name}' cannot be disabled, edited, or deleted until the lock timer expires.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(30, 60, 180).forEach { mins ->
                        Button(
                            onClick = {
                                onActivateStrictLock(rule, mins)
                                strictLockTarget = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (mins >= 60) "${mins / 60}h" else "${mins}m")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Create Rule Bottom Sheet (App Group Limit / Focus Schedule / Bedtime Mode)
    if (showCreateSheet) {
        CreateFocusRuleSheet(
            availableApps = uiState.allAppPreferences.map { it.packageName to it.displayName }
                .ifEmpty {
                    listOf(
                        "com.instagram.android" to "Instagram",
                        "com.google.android.youtube" to "YouTube",
                        "com.reddit.frontpage" to "Reddit",
                        "com.twitter.android" to "X",
                        "com.whatsapp" to "WhatsApp",
                        "com.zhiliaoapp.musically" to "TikTok"
                    )
                },
            defaultFrictionSeconds = uiState.settings.defaultFrictionSeconds,
            onDismiss = { showCreateSheet = false },
            onSave = { newRule ->
                onSaveRule(newRule)
                showCreateSheet = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusRuleCard(
    item: FocusRuleUiItem,
    onToggle: (Boolean) -> Unit,
    onRequestStrictLock: () -> Unit,
    onDelete: () -> Unit
) {
    val rule = item.rule
    val type = rule.parsedType()
    val accent = when (type) {
        FocusRuleType.APP_GROUP_LIMIT -> PrecisionCyan
        FocusRuleType.FOCUS_SCHEDULE -> ElectricMint
        FocusRuleType.BEDTIME_MODE -> TelemetryViolet
    }
    val icon = when (type) {
        FocusRuleType.APP_GROUP_LIMIT -> Icons.Default.Groups
        FocusRuleType.FOCUS_SCHEDULE -> Icons.Default.Schedule
        FocusRuleType.BEDTIME_MODE -> Icons.Default.Bedtime
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("focus_rule_card_${rule.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (item.isStrictLocked) TelemetryCoral.copy(alpha = 0.6f)
            else if (rule.isEnabled) accent.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = rule.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subtitle = when (type) {
                            FocusRuleType.APP_GROUP_LIMIT -> "Shared Group Limit · ${rule.dailyLimitMinutes}m/day"
                            FocusRuleType.FOCUS_SCHEDULE -> "Schedule · ${TimeFormatters.formatMinuteOfDay(rule.startMinuteOfDay)} – ${TimeFormatters.formatMinuteOfDay(rule.endMinuteOfDay)}"
                            FocusRuleType.BEDTIME_MODE -> "Bedtime · ${TimeFormatters.formatMinuteOfDay(rule.startMinuteOfDay)} – ${TimeFormatters.formatMinuteOfDay(rule.endMinuteOfDay)} (${rule.windDownMinutesBefore}m wind-down)"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = onToggle,
                    enabled = !item.isStrictLocked,
                    modifier = Modifier.testTag("focus_rule_switch_${rule.id}")
                )
            }

            // App group daily timer progress bar
            if (type == FocusRuleType.APP_GROUP_LIMIT && rule.dailyLimitMinutes > 0) {
                val limitMs = rule.dailyLimitMinutes * 60_000L
                val progress = (item.todayGroupUsageMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Group used today",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${TimeFormatters.formatDurationCompact(item.todayGroupUsageMs)} / ${rule.dailyLimitMinutes}m",
                            style = TabularCompactStyle,
                            color = if (progress >= 1f) TelemetryCoral else accent
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (progress >= 1f) TelemetryCoral else accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            // Bundled app pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item.targetAppNames.take(6).forEach { appName ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Footer badges & actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (rule.mindfulFrictionSeconds > 0) ElectricMint.copy(alpha = 0.14f) else TelemetryCoral.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (rule.mindfulFrictionSeconds > 0) "${rule.mindfulFrictionSeconds}s Mindful Pause" else "Hard Block",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (rule.mindfulFrictionSeconds > 0) ElectricMint else TelemetryCoral,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (item.isStrictLocked) {
                        Surface(
                            color = TelemetryCoral.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Strict Locked (${item.strictLockRemainingMinutes}m)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetryCoral,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!item.isStrictLocked) {
                        IconButton(onClick = onRequestStrictLock) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Activate Strict Lock",
                                tint = TelemetryAmber,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete rule",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreateFocusRuleSheet(
    availableApps: List<Pair<String, String>>,
    defaultFrictionSeconds: Int,
    onDismiss: () -> Unit,
    onSave: (FocusRuleEntity) -> Unit
) {
    var ruleType by remember { mutableStateOf(FocusRuleType.APP_GROUP_LIMIT) }
    var name by remember { mutableStateOf("Social & Video Cap") }
    var selectedPackages by remember {
        mutableStateOf(availableApps.take(3).map { it.first }.toSet())
    }
    var limitMinutes by remember { mutableFloatStateOf(45f) }
    var frictionSeconds by remember { mutableIntStateOf(defaultFrictionSeconds) }
    var startHour by remember { mutableIntStateOf(9) }
    var endHour by remember { mutableIntStateOf(17) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Create Focus Rule", style = MaterialTheme.typography.headlineSmall)

            // Type Selector
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    FocusRuleType.APP_GROUP_LIMIT to "App Group Limit",
                    FocusRuleType.FOCUS_SCHEDULE to "Focus Schedule",
                    FocusRuleType.BEDTIME_MODE to "Bedtime Mode"
                ).forEach { (type, label) ->
                    FilterChip(
                        selected = ruleType == type,
                        onClick = {
                            ruleType = type
                            name = when (type) {
                                FocusRuleType.APP_GROUP_LIMIT -> "Social & Video Cap"
                                FocusRuleType.FOCUS_SCHEDULE -> "Study & Deep Work"
                                FocusRuleType.BEDTIME_MODE -> "Night Wind-Down"
                            }
                            if (type == FocusRuleType.BEDTIME_MODE) {
                                startHour = 22
                                endHour = 7
                            } else {
                                startHour = 9
                                endHour = 17
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Rule Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rule_name_input")
            )

            if (ruleType == FocusRuleType.APP_GROUP_LIMIT) {
                Text(
                    text = "Shared Daily Timer: ${limitMinutes.toInt()} minutes",
                    style = MaterialTheme.typography.titleSmall,
                    color = PrecisionCyan
                )
                Slider(
                    value = limitMinutes,
                    onValueChange = { limitMinutes = it },
                    valueRange = 15f..180f,
                    steps = 10
                )
            } else {
                Text(
                    text = "Active Window: ${TimeFormatters.formatHourLabel(startHour)} – ${TimeFormatters.formatHourLabel(endHour)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricMint
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("Morning 09-12", 9, 12),
                        Triple("Workday 09-17", 9, 17),
                        Triple("Evening 19-22", 19, 22),
                        Triple("Sleep 22-07", 22, 7)
                    ).forEach { (label, s, e) ->
                        FilterChip(
                            selected = startHour == s && endHour == e,
                            onClick = {
                                startHour = s
                                endHour = e
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Text("Intervention Style", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to "5s Pause", 10 to "10s Pause", 0 to "Hard Block").forEach { (sec, label) ->
                    FilterChip(
                        selected = frictionSeconds == sec,
                        onClick = { frictionSeconds = sec },
                        label = { Text(label) }
                    )
                }
            }

            Text("Target Apps (${selectedPackages.size} selected)", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableApps.take(10).forEach { (pkg, appLabel) ->
                    val checked = pkg in selectedPackages
                    FilterChip(
                        selected = checked,
                        onClick = {
                            selectedPackages = if (checked) selectedPackages - pkg else selectedPackages + pkg
                        },
                        label = { Text(appLabel) }
                    )
                }
            }

            Button(
                onClick = {
                    if (name.isNotBlank() && selectedPackages.isNotEmpty()) {
                        onSave(
                            FocusRuleEntity(
                                name = name.trim(),
                                ruleType = ruleType.name,
                                packagesCsv = selectedPackages.joinToString(","),
                                dailyLimitMinutes = if (ruleType == FocusRuleType.APP_GROUP_LIMIT) limitMinutes.toInt() else 0,
                                startMinuteOfDay = startHour * 60,
                                endMinuteOfDay = endHour * 60,
                                daysOfWeekCsv = "1,2,3,4,5,6,7",
                                isEnabled = true,
                                mindfulFrictionSeconds = frictionSeconds,
                                windDownMinutesBefore = if (ruleType == FocusRuleType.BEDTIME_MODE) 30 else 0
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && selectedPackages.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_focus_rule_button")
            ) {
                Text("Save Focus Rule")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
