package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.system.AppMetadataResolver
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.HourlyActivityBarChart
import com.example.ui.format.TimeFormatters
import com.example.ui.theme.CategoryPalette
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TabularCompactStyle
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularMetricStyle
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.TelemetryCoral
import com.example.ui.viewmodel.AppSortOrder
import com.example.ui.viewmodel.AppUsageRow
import com.example.ui.viewmodel.PulseZeroUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    uiState: PulseZeroUiState,
    onGrantUsageAccess: () -> Unit,
    onToggleSampleMode: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onSelectHour: (Int?) -> Unit,
    onSelectSort: (AppSortOrder) -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onToggleExcludeApp: (String, Boolean) -> Unit,
    onChangeAppCategory: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var actionSheetApp by remember { mutableStateOf<AppUsageRow?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("today_dashboard_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Provenance Badge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "PulseZero",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = if (uiState.isShowingSampleData) {
                                TelemetryAmber.copy(alpha = 0.16f)
                            } else {
                                ElectricMint.copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (uiState.isShowingSampleData) "SAMPLE PREVIEW" else "OFFLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.isShowingSampleData) TelemetryAmber else ElectricMint,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val provenance = when {
                        uiState.isShowingSampleData -> "Sample 30-day dataset · Switch to live anytime"
                        uiState.earliestProvenanceDay != null -> "Exact session data since ${uiState.earliestProvenanceDay}"
                        else -> "Deterministic UsageEvents Engine · Zero internet"
                    }
                    Text(
                        text = provenance,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("sync_now_button")
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Sync UsageEvents now",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Guided Setup Banner when Usage Access is not yet granted
        if (!uiState.permissionHealth.usageAccessGranted) {
            item {
                UsageSetupBannerCard(
                    isSampleMode = uiState.isShowingSampleData,
                    onGrantUsageAccess = onGrantUsageAccess,
                    onToggleSampleMode = onToggleSampleMode
                )
            }
        }

        // Hero Metric Card: True Screen-On Time + Delta + Unlocks / Notifications / Phone-Free Pills
        item {
            HeroTelemetryCard(
                uiState = uiState,
                onClearHourFilter = { onSelectHour(null) }
            )
        }

        // Interactive 24-Hour Activity Bar Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Hourly Screen-On Activity",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiState.selectedHourFilter != null) {
                                    "Filtered to ${TimeFormatters.formatHourLabel(uiState.selectedHourFilter)} – ${
                                        TimeFormatters.formatHourLabel((uiState.selectedHourFilter + 1) % 24)
                                    }"
                                } else {
                                    "Tap any hour bar to inspect exact apps"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (uiState.selectedHourFilter != null) {
                            Surface(
                                onClick = { onSelectHour(null) },
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("clear_hour_filter_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = TimeFormatters.formatHourLabel(uiState.selectedHourFilter),
                                        style = TabularCompactStyle,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear hour filter",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    HourlyActivityBarChart(
                        hourlyMs = uiState.hourlyScreenOnMs,
                        selectedHour = uiState.selectedHourFilter,
                        onHourSelected = { hour -> onSelectHour(hour) }
                    )
                }
            }
        }

        // Category Donut Chart Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Category Breakdown",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    CategoryDonutChart(
                        categories = uiState.categoryBreakdown,
                        totalMs = uiState.appUsageRows.sumOf { it.durationMs }
                    )
                }
            }
        }

        // App Breakdown List Header + Sort Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "App Breakdown",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Long-press to exclude",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppSortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = uiState.appSortOrder == order,
                            onClick = { onSelectSort(order) },
                            label = { Text(order.label, style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.testTag("sort_chip_${order.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // App Breakdown Items
        if (uiState.appUsageRows.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.selectedHourFilter != null) {
                                "No foreground apps used during ${TimeFormatters.formatHourLabel(uiState.selectedHourFilter)}."
                            } else {
                                "No sessions archived yet for today."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.appUsageRows, key = { it.packageName }) { row ->
                AppUsageRowCard(
                    row = row,
                    onClick = { onOpenAppDetail(row.packageName) },
                    onLongPress = { actionSheetApp = row }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Long-press quick action sheet for App Exclusion & Category assignment
    actionSheetApp?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionSheetApp = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = target.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = target.packageName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Exclude from Screen Time",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Hides from totals while preserving raw session archive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = target.isExcluded,
                        onCheckedChange = { checked ->
                            onToggleExcludeApp(target.packageName, checked)
                            actionSheetApp = null
                        },
                        modifier = Modifier.testTag("sheet_exclude_toggle")
                    )
                }

                Text(
                    text = "Assign Category",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppMetadataResolver.ALL_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = target.category == cat,
                            onClick = {
                                onChangeAppCategory(target.packageName, cat)
                                actionSheetApp = null
                            },
                            label = { Text(cat) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun UsageSetupBannerCard(
    isSampleMode: Boolean,
    onGrantUsageAccess: () -> Unit,
    onToggleSampleMode: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    tint = ElectricMint,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Usage Access Needed for Live Data",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Grant Android Usage Access so PulseZero can compute exact Screen-On Time from UsageEvents, or turn on Sample Data Preview to inspect every chart immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onGrantUsageAccess,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("banner_grant_usage_button")
                ) {
                    Text("Grant Access")
                }
                OutlinedButton(
                    onClick = { onToggleSampleMode(!isSampleMode) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("banner_sample_toggle_button")
                ) {
                    Text(if (isSampleMode) "Exit Sample" else "Sample Data")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroTelemetryCard(
    uiState: PulseZeroUiState,
    onClearHourFilter: () -> Unit
) {
    val (deltaText, isImproved) = TimeFormatters.formatDeltaVsAverage(
        uiState.trueScreenOnMs,
        uiState.sevenDayAvgScreenOnMs
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ElectricMint.copy(alpha = 0.14f),
                            PrecisionCyan.copy(alpha = 0.04f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                        ),
                        radius = 580f
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (uiState.selectedHourFilter != null) {
                            "HOUR ${TimeFormatters.formatHourLabel(uiState.selectedHourFilter)} SCREEN-ON"
                        } else {
                            "TRUE SCREEN-ON TIME"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricMint
                    )
                    if (uiState.selectedHourFilter != null) {
                        Text(
                            text = "Tap to reset",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrecisionCyan,
                            modifier = Modifier.combinedClickable(onClick = onClearHourFilter)
                        )
                    }
                }

                Text(
                    text = TimeFormatters.formatDuration(uiState.trueScreenOnMs),
                    style = TabularHeroStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("hero_screen_on_time")
                )

                // Live delta vs 7-day rolling average
                if (uiState.selectedHourFilter == null) {
                    Surface(
                        color = if (isImproved) {
                            ElectricMint.copy(alpha = 0.14f)
                        } else {
                            TelemetryCoral.copy(alpha = 0.16f)
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = deltaText,
                            style = TabularCompactStyle,
                            color = if (isImproved) ElectricMint else TelemetryCoral,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Explicit Split-Screen / PiP Overlap note (Core Accuracy Engine highlight)
                if (uiState.totalAppOverlapMs >= 1000L && uiState.selectedHourFilter == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PrecisionCyan.copy(alpha = 0.11f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = "Split screen overlap",
                            tint = PrecisionCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Split-screen / PiP overlap: ${TimeFormatters.formatDurationCompact(uiState.totalAppOverlapMs)} excluded from Screen-On total",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrecisionCyan
                        )
                    }
                }

                // 3 Quick Telemetry Pills: Unlocks, Notifications, Longest Phone-Free Streak
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroMetricPill(
                        icon = Icons.Default.LockOpen,
                        label = "Unlocks",
                        value = uiState.unlockCount.toString(),
                        accent = PrecisionCyan,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        icon = Icons.Default.NotificationsActive,
                        label = "Notifs",
                        value = uiState.notificationCount.toString(),
                        accent = TelemetryAmber,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        icon = Icons.Default.SelfImprovement,
                        label = "Phone-Free",
                        value = TimeFormatters.formatDurationCompact(uiState.longestPhoneFreeMs),
                        accent = ElectricMint,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(
    icon: ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = TabularMetricStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppUsageRowCard(
    row: AppUsageRow,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val catColor = CategoryPalette.colorFor(row.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
            .testTag("app_usage_row_${row.packageName}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(catColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = row.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = catColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = row.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (row.isExcluded) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = "Excluded",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${row.category} · ${row.launchCount} launches · ${row.notificationCount} notifs · avg ${
                            TimeFormatters.formatDurationCompact(row.avgSessionMs)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = TimeFormatters.formatDurationCompact(row.durationMs),
                    style = TabularMetricStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "View sessions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            LinearProgressIndicator(
                progress = { row.shareOfForeground.coerceIn(0.03f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = catColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}
