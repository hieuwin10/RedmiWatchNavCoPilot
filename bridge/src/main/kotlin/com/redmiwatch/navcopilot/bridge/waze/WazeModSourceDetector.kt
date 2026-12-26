package com.redmiwatch.navcopilot.bridge.waze

import android.content.Context
import android.content.Intent
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference

/**
 * Discovers installed Waze Mod (IWazeModData AIDL) and WYN (sharealerts AIDL) hosts.
 */
object WazeModSourceDetector {
    const val ACTION_WAZE_BIND = "com.wazemod.api.action.BIND"
    const val ACTION_WAZE_REQUEST_ACCESS = "com.wazemod.api.action.REQUEST_ACCESS"
    const val EXTRA_BACKGROUND_SESSION = "com.wazemod.api.extra.BACKGROUND_SESSION"

    const val PKG_WYN = "com.wynauto.wyn"
    const val ACTION_WYN_BIND = "com.wynauto.wyn.sharealerts.BIND"
    const val ACTION_WYN_REQUEST_ACCESS = "com.wynauto.wyn.sharealerts.REQUEST_ACCESS"

    val WAZE_MOD_PACKAGES: List<String> = listOf(
        "com.waze",
        "com.chisadin.wazemod",
        "com.chisadin.linhtinh"
    )

    fun isWazeModPackage(pkg: String): Boolean = pkg in WAZE_MOD_PACKAGES
    fun isWynPackage(pkg: String): Boolean = pkg == PKG_WYN

    fun buildBindIntent(pkg: String): Intent =
        Intent(if (isWynPackage(pkg)) ACTION_WYN_BIND else ACTION_WAZE_BIND).setPackage(pkg)

    fun buildRequestAccessIntent(pkg: String, requestBackgroundSession: Boolean = true): Intent =
        Intent(if (isWynPackage(pkg)) ACTION_WYN_REQUEST_ACCESS else ACTION_WAZE_REQUEST_ACCESS)
            .setPackage(pkg)
            .apply {
                if (isWazeModPackage(pkg) && requestBackgroundSession) {
                    putExtra(EXTRA_BACKGROUND_SESSION, true)
                }
            }

    fun offersDataApi(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.queryIntentServices(buildBindIntent(pkg), 0).isNotEmpty()
    }.getOrDefault(false)

    fun detectAvailableSources(context: Context): List<String> {
        val found = mutableListOf<String>()
        for (pkg in WAZE_MOD_PACKAGES) {
            if (offersDataApi(context, pkg)) found.add(pkg)
        }
        if (offersDataApi(context, PKG_WYN)) found.add(PKG_WYN)
        return found
    }

    /** Pure-JVM host selection matching AUTO (prefer Waze Mod, fallback WYN), WAZE_MOD, or WYN. */
    fun pickHostPackage(
        availablePackages: List<String>,
        preference: RadarSourcePreference
    ): String? {
        val wazeHost = WAZE_MOD_PACKAGES.firstOrNull { it in availablePackages }
        val wynHost = PKG_WYN.takeIf { it in availablePackages }
        return when (preference) {
            RadarSourcePreference.AUTO -> wazeHost ?: wynHost
            RadarSourcePreference.WAZE_MOD -> wazeHost
            RadarSourcePreference.WYN -> wynHost
        }
    }
}
