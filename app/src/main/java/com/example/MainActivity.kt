package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.dashboard.AppDetailScreen
import com.example.ui.dashboard.TodayScreen
import com.example.ui.focus.FocusScreen
import com.example.ui.insights.InsightsScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.PulseZeroTheme
import com.example.ui.viewmodel.PulseZeroViewModel
import com.example.worker.UsageSyncWorker
import kotlinx.serialization.Serializable

@Serializable data object TodayRoute
@Serializable data object InsightsRoute
@Serializable data object FocusRoute
@Serializable data object SettingsRoute
@Serializable data class AppDetailRoute(val packageName: String)

private data class TopLevelTab(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as PulseZeroApplication
        val factory = PulseZeroViewModel.Factory(app.container.repository)

        setContent {
            val viewModel: PulseZeroViewModel = viewModel(factory = factory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            PulseZeroTheme(
                amoledBlack = uiState.settings.amoledBlack,
                dynamicColor = uiState.settings.dynamicColor
            ) {
                PulseZeroRoot(
                    viewModel = viewModel,
                    onLaunchIntent = { intent ->
                        runCatching { startActivity(intent) }
                    }
                )
            }
        }
    }
}

@Composable
private fun PulseZeroRoot(
    viewModel: PulseZeroViewModel,
    onLaunchIntent: (Intent) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as PulseZeroApplication
    val permissionChecker = app.container.permissionChecker
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }

    // Refresh permission health & ingest live events every time user returns from Android Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndSync()
                UsageSyncWorker.enqueueImmediateSync(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Zero-permission SAF Backup Launchers
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportJsonBackup(it) } }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let { viewModel.exportCsvBackup(it) } }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importBackup(it) } }

    val tabs = remember {
        listOf(
            TopLevelTab(TodayRoute, "Today", Icons.Filled.Today, Icons.Outlined.Today, "nav_tab_today"),
            TopLevelTab(InsightsRoute, "Insights", Icons.Filled.Insights, Icons.Outlined.Insights, "nav_tab_insights"),
            TopLevelTab(FocusRoute, "Focus", Icons.Filled.SelfImprovement, Icons.Outlined.SelfImprovement, "nav_tab_focus"),
            TopLevelTab(SettingsRoute, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_settings")
        )
    }

    val isAppDetail = currentDestination?.hasRoute<AppDetailRoute>() == true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail && !isAppDetail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail && !isAppDetail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = TodayRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        composable<TodayRoute> {
                            TodayScreen(
                                uiState = uiState,
                                onGrantUsageAccess = {
                                    onLaunchIntent(permissionChecker.usageAccessSettingsIntent())
                                },
                                onToggleSampleMode = viewModel::toggleSampleDataMode,
                                onSyncNow = viewModel::syncLiveNow,
                                onSelectHour = viewModel::selectHourFilter,
                                onSelectSort = viewModel::setSortOrder,
                                onOpenAppDetail = { pkg ->
                                    navController.navigate(AppDetailRoute(pkg))
                                },
                                onToggleExcludeApp = viewModel::toggleAppExcluded,
                                onChangeAppCategory = viewModel::updateAppCategory
                            )
                        }

                        composable<InsightsRoute> {
                            InsightsScreen(
                                uiState = uiState,
                                onOpenAppDetail = { pkg ->
                                    navController.navigate(AppDetailRoute(pkg))
                                }
                            )
                        }

                        composable<FocusRoute> {
                            FocusScreen(
                                uiState = uiState,
                                onSaveRule = viewModel::saveFocusRule,
                                onToggleRule = viewModel::toggleFocusRule,
                                onActivateStrictLock = viewModel::activateStrictLock,
                                onDeleteRule = viewModel::deleteFocusRule,
                                onGrantMindfulPass = viewModel::grantMindfulPass
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                uiState = uiState,
                                onOpenUsageAccess = {
                                    onLaunchIntent(permissionChecker.usageAccessSettingsIntent())
                                },
                                onOpenNotificationAccess = {
                                    onLaunchIntent(permissionChecker.notificationListenerSettingsIntent())
                                },
                                onOpenOverlayAccess = {
                                    onLaunchIntent(permissionChecker.overlaySettingsIntent())
                                },
                                onOpenAccessibilityAccess = {
                                    onLaunchIntent(permissionChecker.accessibilitySettingsIntent())
                                },
                                onOpenBatteryOptimization = {
                                    onLaunchIntent(permissionChecker.batteryOptimizationSettingsIntent())
                                },
                                onSetDayStartHour = viewModel::setDayStartHour,
                                onSetAmoledBlack = viewModel::setAmoledBlack,
                                onSetDynamicColor = viewModel::setDynamicColor,
                                onToggleSampleMode = viewModel::toggleSampleDataMode,
                                onSetFrictionSeconds = viewModel::setDefaultFrictionSeconds,
                                onToggleExcludeApp = viewModel::toggleAppExcluded,
                                onExportJson = {
                                    exportJsonLauncher.launch("pulsezero_archive_${uiState.todayDayKey}.json")
                                },
                                onExportCsv = {
                                    exportCsvLauncher.launch("pulsezero_archive_${uiState.todayDayKey}.csv")
                                },
                                onImportBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/csv", "text/plain", "*/*"))
                                }
                            )
                        }

                        composable<AppDetailRoute> { entry ->
                            val route = entry.toRoute<AppDetailRoute>()
                            val detail = remember(route.packageName, uiState) {
                                viewModel.buildAppDetail(route.packageName)
                            }
                            AppDetailScreen(
                                detail = detail,
                                onBack = { navController.popBackStack() },
                                onToggleExclude = { excluded ->
                                    viewModel.toggleAppExcluded(route.packageName, excluded)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
