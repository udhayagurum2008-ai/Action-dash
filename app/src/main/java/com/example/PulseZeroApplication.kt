package com.example

import android.app.Application
import android.content.Context
import com.example.data.backup.BackupManager
import com.example.data.local.PulseZeroDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.PulseZeroRepository
import com.example.engine.UsageAccuracyEngine
import com.example.system.AndroidUsageEventSource
import com.example.system.AppMetadataResolver
import com.example.system.PermissionHealthChecker
import com.example.worker.UsageSyncWorker

/**
 * Lightweight manual constructor-DI container providing all PulseZero singletons without
 * heavy runtime reflection or external network dependencies.
 */
class PulseZeroContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: PulseZeroDatabase = PulseZeroDatabase.getInstance(appContext)
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val permissionChecker: PermissionHealthChecker = PermissionHealthChecker(appContext)
    val appMetadataResolver: AppMetadataResolver = AppMetadataResolver(appContext)
    val usageEventSource: AndroidUsageEventSource = AndroidUsageEventSource(appContext)
    val usageAccuracyEngine: UsageAccuracyEngine = UsageAccuracyEngine()
    val backupManager: BackupManager = BackupManager(appContext, database)

    val repository: PulseZeroRepository = PulseZeroRepository(
        context = appContext,
        database = database,
        settingsRepository = settingsRepository,
        permissionChecker = permissionChecker,
        appMetadataResolver = appMetadataResolver,
        eventSource = usageEventSource,
        engine = usageAccuracyEngine,
        backupManager = backupManager
    )
}

class PulseZeroApplication : Application() {
    lateinit var container: PulseZeroContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = PulseZeroContainer(this)
        UsageSyncWorker.schedulePeriodicSync(this)
    }
}
