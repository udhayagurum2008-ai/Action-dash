package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.AppPreferenceEntity
import com.example.data.local.AppSessionEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.FocusRuleEntity
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PulseZeroDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader

@Serializable
data class PulseZeroBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val summaries: List<DailySummaryEntity>,
    val sessions: List<AppSessionEntity>,
    val notifications: List<NotificationLogEntity>,
    val focusRules: List<FocusRuleEntity>,
    val appPreferences: List<AppPreferenceEntity>
)

data class BackupOperationResult(
    val success: Boolean,
    val message: String
)

/**
 * 1-Tap Offline JSON & CSV Backup Manager using Android Storage Access Framework (SAF).
 * Requires zero broad storage permissions and never leaves the device.
 */
class BackupManager(
    private val context: Context,
    private val database: PulseZeroDatabase
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJson(uri: Uri): BackupOperationResult = withContext(Dispatchers.IO) {
        runCatching {
            val payload = PulseZeroBackupPayload(
                summaries = database.dailySummaryDao().getAllSummaries(),
                sessions = database.appSessionDao().getAllSessions(),
                notifications = database.notificationLogDao().getAllNotifications(),
                focusRules = database.focusRuleDao().getAllRules(),
                appPreferences = database.appPreferenceDao().getAllPreferences()
            )
            val serialized = json.encodeToString(payload)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(serialized.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open output stream")
            BackupOperationResult(
                success = true,
                message = "Exported ${payload.summaries.size} days & ${payload.sessions.size} sessions to JSON."
            )
        }.getOrElse { ex ->
            BackupOperationResult(false, "JSON export failed: ${ex.localizedMessage ?: "Unknown error"}")
        }
    }

    suspend fun exportCsv(uri: Uri): BackupOperationResult = withContext(Dispatchers.IO) {
        runCatching {
            val sessions = database.appSessionDao().getAllSessions()
            val summaries = database.dailySummaryDao().getAllSummaries()
            val sb = StringBuilder()
            sb.appendLine("# PULSEZERO_DAILY_SUMMARIES")
            sb.appendLine("dayKey,trueScreenOnMs,totalAppForegroundMs,totalAppOverlapMs,unlockCount,launchCount,notificationCount,zombieCheckCount,bingeSessionCount,longestPhoneFreeMs")
            for (s in summaries) {
                sb.appendLine(
                    "${s.dayKey},${s.trueScreenOnMs},${s.totalAppForegroundMs},${s.totalAppOverlapMs}," +
                        "${s.unlockCount},${s.launchCount},${s.notificationCount},${s.zombieCheckCount}," +
                        "${s.bingeSessionCount},${s.longestPhoneFreeMs}"
                )
            }
            sb.appendLine("# PULSEZERO_APP_SESSIONS")
            sb.appendLine("dayKey,packageName,startTimeMs,endTimeMs,durationMs,hourBucket,isLaunch,triggeredByNotification")
            for (sess in sessions) {
                val safePkg = sess.packageName.replace(",", "_")
                sb.appendLine(
                    "${sess.dayKey},$safePkg,${sess.startTimeMs},${sess.endTimeMs},${sess.durationMs}," +
                        "${sess.hourBucket},${sess.isLaunch},${sess.triggeredByNotification}"
                )
            }
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(sb.toString().toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open output stream")
            BackupOperationResult(
                success = true,
                message = "Exported ${summaries.size} days & ${sessions.size} session rows to CSV."
            )
        }.getOrElse { ex ->
            BackupOperationResult(false, "CSV export failed: ${ex.localizedMessage ?: "Unknown error"}")
        }
    }

    suspend fun importBackup(uri: Uri): BackupOperationResult = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            } ?: error("Unable to read selected file")

            val trimmed = text.trim()
            if (trimmed.startsWith("{")) {
                val payload = json.decodeFromString<PulseZeroBackupPayload>(trimmed)
                if (payload.summaries.isNotEmpty()) {
                    database.dailySummaryDao().upsertSummaries(payload.summaries)
                }
                if (payload.sessions.isNotEmpty()) {
                    val grouped = payload.sessions.groupBy { it.dayKey }
                    for ((dayKey, daySessions) in grouped) {
                        database.appSessionDao().replaceSessionsForDay(
                            dayKey,
                            daySessions.map { it.copy(id = 0L) }
                        )
                    }
                }
                if (payload.notifications.isNotEmpty()) {
                    database.notificationLogDao().insertAll(payload.notifications.map { it.copy(id = 0L) })
                }
                if (payload.focusRules.isNotEmpty()) {
                    database.focusRuleDao().insertRules(payload.focusRules.map { it.copy(id = 0L) })
                }
                if (payload.appPreferences.isNotEmpty()) {
                    database.appPreferenceDao().upsertPreferences(payload.appPreferences)
                }
                BackupOperationResult(
                    success = true,
                    message = "Restored ${payload.summaries.size} days, ${payload.sessions.size} sessions & ${payload.focusRules.size} rules."
                )
            } else {
                // Parse PulseZero CSV backup
                val lines = trimmed.lines().filter { it.isNotBlank() }
                var section = ""
                val importedSessions = mutableListOf<AppSessionEntity>()
                val importedSummaries = mutableListOf<DailySummaryEntity>()
                for (line in lines) {
                    if (line.startsWith("# PULSEZERO_DAILY_SUMMARIES")) {
                        section = "SUMMARY"
                        continue
                    }
                    if (line.startsWith("# PULSEZERO_APP_SESSIONS")) {
                        section = "SESSION"
                        continue
                    }
                    if (line.startsWith("dayKey,")) continue
                    val cols = line.split(",")
                    if (section == "SUMMARY" && cols.size >= 10) {
                        importedSummaries.add(
                            DailySummaryEntity(
                                dayKey = cols[0],
                                trueScreenOnMs = cols[1].toLongOrNull() ?: 0L,
                                totalAppForegroundMs = cols[2].toLongOrNull() ?: 0L,
                                totalAppOverlapMs = cols[3].toLongOrNull() ?: 0L,
                                hourlyScreenOnCsv = DailySummaryEntity.encodeHourly(LongArray(24)),
                                unlockCount = cols[4].toIntOrNull() ?: 0,
                                launchCount = cols[5].toIntOrNull() ?: 0,
                                notificationCount = cols[6].toIntOrNull() ?: 0,
                                zombieCheckCount = cols[7].toIntOrNull() ?: 0,
                                bingeSessionCount = cols[8].toIntOrNull() ?: 0,
                                longestPhoneFreeMs = cols[9].toLongOrNull() ?: 0L,
                                firstPickupMs = null,
                                lastPutdownMs = null,
                                isExact = true
                            )
                        )
                    } else if (section == "SESSION" && cols.size >= 8) {
                        importedSessions.add(
                            AppSessionEntity(
                                dayKey = cols[0],
                                packageName = cols[1],
                                startTimeMs = cols[2].toLongOrNull() ?: 0L,
                                endTimeMs = cols[3].toLongOrNull() ?: 0L,
                                durationMs = cols[4].toLongOrNull() ?: 0L,
                                hourBucket = cols[5].toIntOrNull() ?: 0,
                                isLaunch = cols[6].toBooleanStrictOrNull() ?: false,
                                triggeredByNotification = cols[7].toBooleanStrictOrNull() ?: false
                            )
                        )
                    }
                }
                if (importedSummaries.isNotEmpty()) {
                    database.dailySummaryDao().upsertSummaries(importedSummaries)
                }
                if (importedSessions.isNotEmpty()) {
                    importedSessions.groupBy { it.dayKey }.forEach { (dayKey, rows) ->
                        database.appSessionDao().replaceSessionsForDay(dayKey, rows)
                    }
                }
                BackupOperationResult(
                    success = true,
                    message = "Imported ${importedSummaries.size} days & ${importedSessions.size} sessions from CSV."
                )
            }
        }.getOrElse { ex ->
            BackupOperationResult(false, "Import failed: ${ex.localizedMessage ?: "Invalid backup format"}")
        }
    }
}
