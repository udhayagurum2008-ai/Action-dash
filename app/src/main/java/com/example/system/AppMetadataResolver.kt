package com.example.system

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.local.AppPreferenceEntity

data class ResolvedAppInfo(
    val packageName: String,
    val displayName: String,
    val category: String,
    val isDefaultExcluded: Boolean
)

/**
 * Resolves installed app names, categories, and automatically detects the active default Home Launcher
 * and System UI packages using Play-compliant <queries> intents on Android API 29-36.
 */
class AppMetadataResolver(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    fun detectDefaultSystemExcludedPackages(): Set<String> {
        val excluded = mutableSetOf(
            "com.android.systemui",
            "android",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.oneplus.launcher",
            context.packageName
        )

        // Dynamically detect the active default Home Launcher
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolvedHome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        resolvedHome?.activityInfo?.packageName?.let { excluded.add(it) }
        return excluded
    }

    fun getInstalledLauncherApps(): List<ResolvedAppInfo> {
        val systemExcluded = detectDefaultSystemExcludedPackages()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val unique = LinkedHashMap<String, ResolvedAppInfo>()
        for (resolveInfo in activities) {
            val pkg = resolveInfo.activityInfo?.packageName ?: continue
            if (unique.containsKey(pkg)) continue
            val label = resolveInfo.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
                ?: prettifyPackageName(pkg)
            val category = classifyPackage(pkg, resolveInfo.activityInfo?.applicationInfo)
            unique[pkg] = ResolvedAppInfo(
                packageName = pkg,
                displayName = label,
                category = category,
                isDefaultExcluded = pkg in systemExcluded
            )
        }
        return unique.values.sortedBy { it.displayName.lowercase() }
    }

    fun resolveSinglePackage(packageName: String): AppPreferenceEntity {
        val systemExcluded = detectDefaultSystemExcludedPackages()
        val appInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        }.getOrNull()

        val label = appInfo?.let { pm.getApplicationLabel(it).toString() }
            ?.takeIf { it.isNotBlank() }
            ?: knownDisplayName(packageName)
            ?: prettifyPackageName(packageName)

        val category = classifyPackage(packageName, appInfo)
        val isAutoExcluded = packageName in systemExcluded
        return AppPreferenceEntity(
            packageName = packageName,
            displayName = label,
            category = category,
            isExcludedFromScreenTime = isAutoExcluded,
            isSystemAutoExcluded = isAutoExcluded
        )
    }

    fun classifyPackage(packageName: String, appInfo: ApplicationInfo?): String {
        val lower = packageName.lowercase()
        when {
            lower.contains("instagram") || lower.contains("tiktok") || lower.contains("musically") ||
                lower.contains("twitter") || lower.contains("reddit") || lower.contains("facebook") ||
                lower.contains("snapchat") || lower.contains("threads") -> return CATEGORY_SOCIAL

            lower.contains("youtube") || lower.contains("netflix") || lower.contains("spotify") ||
                lower.contains("twitch") || lower.contains("disney") || lower.contains("primevideo") ||
                lower.contains("podcast") -> return CATEGORY_ENTERTAINMENT

            lower.contains("whatsapp") || lower.contains("telegram") || lower.contains("signal") ||
                lower.contains("discord") || lower.contains("slack") || lower.contains("messaging") ||
                lower.contains("mms") || lower.contains("dialer") -> return CATEGORY_COMMUNICATION

            lower.contains("docs") || lower.contains("notion") || lower.contains("obsidian") ||
                lower.contains("calendar") || lower.contains("gmail") || lower.contains("outlook") ||
                lower.contains("drive") || lower.contains("todoist") || lower.contains("github") ||
                lower.contains("chrome") || lower.contains("firefox") -> return CATEGORY_PRODUCTIVITY

            lower.contains("game") || lower.contains("supercell") || lower.contains("minecraft") ||
                lower.contains("roblox") || lower.contains("chess") -> return CATEGORY_GAMES

            lower.contains("maps") || lower.contains("clock") || lower.contains("deskclock") ||
                lower.contains("calculator") || lower.contains("settings") || lower.contains("camera") ->
                return CATEGORY_UTILITIES
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            return when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> CATEGORY_SOCIAL
                ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> CATEGORY_ENTERTAINMENT
                ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationInfo.CATEGORY_NEWS -> CATEGORY_PRODUCTIVITY
                ApplicationInfo.CATEGORY_GAME -> CATEGORY_GAMES
                ApplicationInfo.CATEGORY_MAPS -> CATEGORY_UTILITIES
                else -> CATEGORY_OTHER
            }
        }
        return CATEGORY_OTHER
    }

    private fun knownDisplayName(pkg: String): String? = when (pkg) {
        "com.instagram.android" -> "Instagram"
        "com.google.android.youtube" -> "YouTube"
        "com.reddit.frontpage" -> "Reddit"
        "com.twitter.android" -> "X"
        "com.whatsapp" -> "WhatsApp"
        "com.Slack" -> "Slack"
        "com.spotify.music" -> "Spotify"
        "com.android.chrome" -> "Chrome"
        "md.obsidian" -> "Obsidian"
        "com.google.android.gm" -> "Gmail"
        "com.google.android.apps.maps" -> "Google Maps"
        "com.chess" -> "Chess.com"
        "com.zhiliaoapp.musically" -> "TikTok"
        "com.google.android.deskclock" -> "Clock"
        else -> null
    }

    private fun prettifyPackageName(pkg: String): String {
        val segment = pkg.substringAfterLast('.').ifBlank { pkg }
        return segment.replaceFirstChar { it.uppercase() }
    }

    companion object {
        const val CATEGORY_SOCIAL = "Social"
        const val CATEGORY_ENTERTAINMENT = "Entertainment"
        const val CATEGORY_PRODUCTIVITY = "Productivity"
        const val CATEGORY_COMMUNICATION = "Communication"
        const val CATEGORY_GAMES = "Games"
        const val CATEGORY_UTILITIES = "Utilities"
        const val CATEGORY_OTHER = "Other"

        val ALL_CATEGORIES = listOf(
            CATEGORY_SOCIAL,
            CATEGORY_ENTERTAINMENT,
            CATEGORY_PRODUCTIVITY,
            CATEGORY_COMMUNICATION,
            CATEGORY_GAMES,
            CATEGORY_UTILITIES,
            CATEGORY_OTHER
        )
    }
}
