package com.focusguard.app.core.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import com.focusguard.app.data.local.entity.AppLimitEntity

enum class PickerCategory(val label: String) {
    ALL("All"),
    MOST_USED("Most Used"),
    SOCIAL_VIDEO("Social & Video"),
    GAMES("Games"),
    BROWSERS("Browsers")
}

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val category: PickerCategory,
    val isPreHighlighted: Boolean
)

object InstalledAppsHelper {

    private val preHighlightedPackages = setOf(
        "com.instagram.android",
        "com.google.android.youtube",
        "com.snapchat.android",
        "com.reddit.frontpage",
        "com.twitter.android",
        "com.zhiliaoapp.musically",
        "com.facebook.katana",
        "com.netflix.mediaclient"
    )

    private val criticalSystemPackages = setOf(
        "com.android.settings",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.systemui",
        "com.android.phone"
    )

    private val socialVideoHints = listOf(
        "instagram", "youtube", "snapchat", "reddit", "twitter", "musically",
        "tiktok", "facebook", "netflix", "twitch", "threads", "pinterest",
        "hotstar", "primevideo", "disney", "discord", "telegram", "whatsapp", "reels", "shorts"
    )

    private val browserHints = listOf(
        "chrome", "firefox", "brave", "opera", "duckduckgo", "edge", "browser", "sbrowser", "kiwi", "via"
    )

    private val gameHints = listOf(
        "game", "pubg", "bgmi", "cod", "freefire", "roblox", "minecraft", "supercell",
        "clash", "candy", "genshin", "chess", "ludo", "valorant", "ea.", "ubisoft", "gameloft"
    )

    fun classifyApp(packageName: String, appInfo: ApplicationInfo?): PickerCategory {
        val lower = packageName.lowercase()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            appInfo != null &&
            appInfo.category == ApplicationInfo.CATEGORY_GAME
        ) {
            return PickerCategory.GAMES
        }
        return when {
            gameHints.any { lower.contains(it) } -> PickerCategory.GAMES
            browserHints.any { lower.contains(it) } -> PickerCategory.BROWSERS
            socialVideoHints.any { lower.contains(it) } -> PickerCategory.SOCIAL_VIDEO
            else -> PickerCategory.ALL
        }
    }

    fun scanInstalledAppInfos(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val ownPackage = context.packageName
        return runCatching {
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == ownPackage || pkg in criticalSystemPackages) return@mapNotNull null
                    val label = info.loadLabel(pm).toString().ifBlank { pkg }
                    val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        category = classifyApp(pkg, appInfo),
                        isPreHighlighted = pkg in preHighlightedPackages
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun scanLaunchableApps(context: Context): List<AppLimitEntity> {
        return scanInstalledAppInfos(context).map { info ->
            AppLimitEntity(
                packageName = info.packageName,
                appName = info.appName,
                isDistractionApp = info.isPreHighlighted,
                softLimitMinutes = 20,
                hardLimitMinutes = 30,
                dailyCapMinutes = 60,
                cooldownMinutes = 5,
                isPreHighlighted = info.isPreHighlighted
            )
        }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            context.packageManager.getApplicationInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }
}
