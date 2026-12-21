package com.focusguard.app.core.apps

import android.content.Context
import android.content.Intent
import com.focusguard.app.data.local.entity.AppLimitEntity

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

    fun scanLaunchableApps(context: Context): List<AppLimitEntity> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val ownPackage = context.packageName

        return runCatching {
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == ownPackage) return@mapNotNull null
                    val label = info.loadLabel(pm).toString().ifBlank { pkg }
                    val highlighted = pkg in preHighlightedPackages
                    AppLimitEntity(
                        packageName = pkg,
                        appName = label,
                        isDistractionApp = highlighted,
                        softLimitMinutes = 10,
                        hardLimitMinutes = 15,
                        dailyCapMinutes = 30,
                        cooldownMinutes = 3,
                        isPreHighlighted = highlighted
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
        }.getOrDefault(emptyList())
    }
}
