package com.express.pickup.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.express.pickup.core.PlatformCatalog
import com.express.pickup.core.PlatformEntry
import java.util.Locale

/**
 * Handles external platform deep-link fallback chains, clipboard access, and Android settings intents.
 */
object PlatformLauncher {
    data class LaunchOutcome(
        val success: Boolean,
        val message: String,
    )

    fun openPlatformEntry(context: Context, entry: PlatformEntry): LaunchOutcome {
        val openedDirect = entry.chains.any { chain ->
            chain.uris.any { uri -> openExternalUri(context, uri, chain.packageName, httpOnly = false) }
        }
        if (openedDirect) {
            return LaunchOutcome(true, entry.toast)
        }

        val openedHome = entry.packages.any { pkg -> openInstalledApp(context, pkg) }
        if (openedHome) {
            val defaultHomeToast = if ("身份码" in entry.name) {
                "已打开${entry.shortName}首页，请在应用内查看身份码"
            } else {
                "已打开${entry.shortName}首页，请在应用内查看订单与物流"
            }
            return LaunchOutcome(true, entry.homeToast ?: defaultHomeToast)
        }

        if (openExternalUri(context, entry.primaryUri, targetPackage = null, httpOnly = false)) {
            return LaunchOutcome(true, entry.toast)
        }

        val webUrl = entry.webUrl
        if (!webUrl.isNullOrBlank() && openExternalUri(context, webUrl, targetPackage = null, httpOnly = true)) {
            return LaunchOutcome(true, "${entry.shortName}应用跳转未成功，已改用浏览器打开")
        }

        return LaunchOutcome(false, "暂时无法打开${entry.shortName}，请确认已安装并可正常启动")
    }

    private fun openInstalledApp(context: Context, packageName: String): Boolean {
        if (packageName !in PlatformCatalog.ALLOWED_EXTERNAL_PACKAGES) return false
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun openExternalUri(
        context: Context,
        rawUri: String?,
        targetPackage: String?,
        httpOnly: Boolean,
    ): Boolean {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        if (targetPackage != null && targetPackage !in PlatformCatalog.ALLOWED_EXTERNAL_PACKAGES) {
            return false
        }
        return try {
            val parsed = Uri.parse(trimmed)
            val scheme = parsed.scheme?.lowercase(Locale.ROOT).orEmpty()
            if (scheme.isEmpty()) return false
            if (scheme in setOf("javascript", "file", "content", "data", "android-app")) return false
            if (httpOnly && scheme != "http" && scheme != "https") return false
            val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                if (!targetPackage.isNullOrEmpty()) setPackage(targetPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun copyToClipboard(context: Context, text: String): Boolean = try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("快递取件", text))
        clipboard != null
    } catch (_: Throwable) {
        false
    }

    fun readClipboardText(context: Context): String = try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = if (clipboard?.hasPrimaryClip() == true) clipboard.primaryClip else null
        val raw = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
        } else {
            ""
        }
        if (raw.length <= 4000) raw else ""
    } catch (_: Throwable) {
        ""
    }

    fun openNotificationListenerSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            openAppDetailsSettings(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Throwable) {
                // Ignore if settings activity is unavailable.
            }
        }
    }
}
