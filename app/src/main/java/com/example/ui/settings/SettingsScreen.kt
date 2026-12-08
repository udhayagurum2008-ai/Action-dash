package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.format.TimeFormatters
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TelemetryAmber
import com.example.ui.viewmodel.PulseZeroUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: PulseZeroUiState,
    onOpenUsageAccess: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenOverlayAccess: () -> Unit,
    onOpenAccessibilityAccess: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onSetDayStartHour: (Int) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onToggleSampleMode: (Boolean) -> Unit,
    onSetFrictionSeconds: (Int) -> Unit,
    onToggleExcludeApp: (String, Boolean) -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val health = uiState.permissionHealth

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Settings & Reliability",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Permissions health, day reset hour, privacy & offline backup",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Privacy Guarantee Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ElectricMint.copy(alpha = 0.09f)),
                border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Offline Privacy Guarantee",
                        tint = ElectricMint,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "100% Offline Privacy Guarantee",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricMint
                        )
                        Text(
                            text = "android.permission.INTERNET is not declared in this app. Zero analytics, zero telemetry, zero cloud uploads — all SQLite archives remain strictly on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Interactive Permission Health Checklist (5 items)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Permission Health Checklist",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Surface(
                            color = PrecisionCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${health.completedCount} / 5 Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrecisionCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    PermissionChecklistRow(
                        title = "1. Usage Access",
                        description = "Required for deterministic UsageEvents screen-on & session accuracy.",
                        granted = health.usageAccessGranted,
                        onOpenSettings = onOpenUsageAccess,
                        testTag = "perm_usage_access_btn"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionChecklistRow(
                        title = "2. Notification Access",
                        description = "Records only package + timestamp to calculate 30s hijack rates.",
                        granted = health.notificationAccessGranted,
                        onOpenSettings = onOpenNotificationAccess,
                        testTag = "perm_notification_access_btn"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionChecklistRow(
                        title = "3. Display Over Other Apps",
                        description = "Supports instant Mindful Friction breathing pause overlays.",
                        granted = health.overlayGranted,
                        onOpenSettings = onOpenOverlayAccess,
                        testTag = "perm_overlay_access_btn"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionChecklistRow(
                        title = "4. Accessibility Service (Optional)",
                        description = "Detects restricted app launches for Focus Mode & Bedtime guards.",
                        granted = health.accessibilityGranted,
                        onOpenSettings = onOpenAccessibilityAccess,
                        testTag = "perm_accessibility_btn"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionChecklistRow(
                        title = "5. Battery Optimization Exemption",
                        description = "Prevents OEM battery killers from halting 3-hour Room archival sync.",
                        granted = health.batteryOptimizationIgnored,
                        onOpenSettings = onOpenBatteryOptimization,
                        testTag = "perm_battery_opt_btn"
                    )
                }
            }
        }

        // Day Start Hour (Night Owl Customization 00:00 – 05:00)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Custom Day Start Hour", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Night owls can shift the daily reset boundary up to 05:00 AM so late-night sessions stay grouped with the previous evening.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (0..5).forEach { hour ->
                            FilterChip(
                                selected = uiState.settings.dayStartHour == hour,
                                onClick = { onSetDayStartHour(hour) },
                                label = { Text(TimeFormatters.formatHourLabel(hour)) },
                                modifier = Modifier.testTag("day_start_hour_$hour")
                            )
                        }
                    }
                }
            }
        }

        // Appearance, Friction & Sample Preview Toggles
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Display & Telemetry Mode", style = MaterialTheme.typography.titleMedium)

                    SettingsSwitchRow(
                        title = "True AMOLED Pure Black (#000000)",
                        subtitle = "Pure black surfaces with subtle card outlines for OLED screens.",
                        checked = uiState.settings.amoledBlack,
                        onCheckedChange = onSetAmoledBlack,
                        testTag = "toggle_amoled_black"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Material You Dynamic Color",
                        subtitle = "Adopt wallpaper accent tones on Android 12+.",
                        checked = uiState.settings.dynamicColor,
                        onCheckedChange = onSetDynamicColor,
                        testTag = "toggle_dynamic_color"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Preview with Sample Data",
                        subtitle = "Inspect 30 days of sample sessions immediately; switches off automatically when Usage Access is granted.",
                        checked = uiState.settings.sampleDataMode,
                        onCheckedChange = onToggleSampleMode,
                        testTag = "toggle_sample_data_mode"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("Default Mindful Pause Duration", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10).forEach { sec ->
                            FilterChip(
                                selected = uiState.settings.defaultFrictionSeconds == sec,
                                onClick = { onSetFrictionSeconds(sec) },
                                label = { Text("${sec}s Breathing Pause") }
                            )
                        }
                    }
                }
            }
        }

        // Smart App Exclusions List
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Excluded from Screen Time", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Active default Home Launcher and System UI are auto-excluded. Raw event logs are never deleted when excluding an app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.excludedAppRows.isEmpty()) {
                        Text(
                            text = "No apps currently excluded. Long-press any app on the Today tab to exclude it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.excludedAppRows.take(8).forEach { pref ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pref.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (pref.isSystemAutoExcluded) "Auto-excluded System / Launcher" else pref.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = pref.isExcludedFromScreenTime,
                                    onCheckedChange = { onToggleExcludeApp(pref.packageName, it) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1-Tap JSON & CSV Offline Backup / Restore
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Offline Archive Backup & Restore", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Export your permanent Room database to JSON or CSV via Android Storage Access Framework — zero storage permissions required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_json_button")
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = onExportCsv,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_csv_button")
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_backup_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import JSON or CSV Archive")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun PermissionChecklistRow(
    title: String,
    description: String,
    granted: Boolean,
    onOpenSettings: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = if (granted) "Granted" else "Action needed",
                tint = if (granted) ElectricMint else TelemetryAmber,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        OutlinedButton(
            onClick = onOpenSettings,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag(testTag)
        ) {
            Text(if (granted) "Manage" else "Grant")
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
