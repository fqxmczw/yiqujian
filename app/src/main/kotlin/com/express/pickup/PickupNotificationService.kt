package com.express.pickup

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import java.lang.ref.WeakReference

/**
 * Captures express pickup notifications (WeChat, SMS, Pinduoduo, Cainiao, HiveBox, etc.) locally on-device.
 * Supports standard Notification extras, tickerText, custom RemoteViews (e.g. ColorOS/Pinduoduo),
 * active status-bar rescanning on connect/app focus, and automatic rebind on OEM ROMs.
 */
class PickupNotificationService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        activeInstance = WeakReference(this)
        scanActiveNotifications()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        isConnected = true
        activeInstance = WeakReference(this)
        processNotification(sbn)
    }

    override fun onListenerDisconnected() {
        isConnected = false
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        try {
            requestRebind(ComponentName(this, PickupNotificationService::class.java))
        } catch (_: Throwable) {
            // Android may rebind after the next system notification instead.
        }
    }

    fun scanActiveNotifications(): Int {
        if (!PickupMessageStore.isNotifyCaptureEnabled(this)) return 0
        val active = try {
            activeNotifications
        } catch (_: Throwable) {
            return 0
        } ?: return 0

        var captured = 0
        for (sbn in active) {
            if (processNotification(sbn)) captured++
        }
        return captured
    }

    private fun processNotification(sbn: StatusBarNotification?): Boolean {
        try {
            if (sbn == null) return false
            if (!PickupMessageStore.isNotifyCaptureEnabled(this)) return false
            val pkg = sbn.packageName
            if (pkg.isNullOrEmpty() || packageName == pkg) return false

            val notification = sbn.notification ?: return false
            val extras = notification.extras ?: Bundle.EMPTY

            val title = buildNotificationTitle(extras)
            val body = buildNotificationBody(notification, extras, pkg)
            if (body.isEmpty() && title.isEmpty()) return false

            val combined = when {
                title.isEmpty() -> body
                body.isEmpty() -> title
                else -> "$title\n$body"
            }

            val knownApp = KNOWN_PACKAGES[pkg]
            val hasCodeKeyword = PickupMessageStore.hasStrongPickupKeyword(combined)

            if (sbn.isOngoing) {
                val hasProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0
                if (hasProgress || !hasCodeKeyword) return false
            }

            val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            if (isGroupSummary && !hasCodeKeyword) return false

            val accepted = if (knownApp != null) {
                PickupMessageStore.looksLikePickupMessage(combined)
            } else {
                hasCodeKeyword
            }
            if (!accepted) return false

            val appLabel = knownApp ?: "通知"
            val postTime = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis()
            val effectiveTitle = if (body.isEmpty()) "" else title
            val effectiveBody = body.ifEmpty { title }
            return PickupMessageStore.enqueue(
                this,
                "notification",
                appLabel,
                effectiveTitle,
                effectiveBody,
                postTime,
            )
        } catch (_: Throwable) {
            // Never crash notification listener on malformed OEM payloads.
            return false
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotificationBody(notification: Notification, extras: Bundle, pkg: String): String {
        val sb = StringBuilder()
        appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_BIG_TEXT)))
        appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT)))
        appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)))
        appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_INFO_TEXT)))
        appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)))
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (lines != null) {
            for (line in lines) {
                appendUniqueLine(sb, charSeqToString(line))
            }
        }
        appendMessagingStyleLines(sb, extras)
        appendUniqueLine(sb, charSeqToString(notification.tickerText))

        // On ColorOS / OEM ROMs, apps like Pinduoduo may render the pickup code inside custom RemoteViews.
        if (!PickupMessageStore.hasStrongPickupKeyword(sb.toString())) {
            val remoteViewsList = listOfNotNull(
                notification.bigContentView,
                notification.contentView,
                notification.headsUpContentView,
            )
            for (rv in remoteViewsList) {
                extractRemoteViewsText(pkg, rv).forEach { line ->
                    appendUniqueLine(sb, line)
                }
            }
        }
        return sb.toString().trim()
    }

    private fun extractRemoteViewsText(pkg: String, remoteViews: RemoteViews): List<String> {
        val extracted = mutableListOf<String>()
        try {
            val targetContext = try {
                createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
            } catch (_: Throwable) {
                this
            }
            val parent = FrameLayout(targetContext)
            val root = remoteViews.apply(targetContext, parent)
            collectTextViews(root, extracted)
        } catch (_: Throwable) {
            // Custom OEM RemoteViews may reference private resources; ignore safely.
        }
        return extracted
    }

    private fun collectTextViews(view: View?, out: MutableList<String>) {
        if (view == null || out.size >= 24) return
        if (view is TextView) {
            val text = view.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) out.add(text)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }

    companion object {
        @Volatile
        private var isConnected: Boolean = false

        @Volatile
        private var activeInstance: WeakReference<PickupNotificationService>? = null

        private val KNOWN_PACKAGES: Map<String, String> = mapOf(
            "com.tencent.mm" to "微信",
            "com.eg.android.AlipayGphone" to "支付宝",
            "com.android.mms" to "短信",
            "com.coloros.mms" to "短信",
            "com.oplus.mms" to "短信",
            "com.oppo.mms" to "短信",
            "com.oneplus.mms" to "短信",
            "com.google.android.apps.messaging" to "短信",
            "com.miui.mms" to "短信",
            "com.huawei.message" to "短信",
            "com.hihonor.mms" to "短信",
            "com.hihonor.message" to "短信",
            "com.vivo.message" to "短信",
            "com.meizu.mms" to "短信",
            "com.samsung.android.messaging" to "短信",
            "com.cainiao.wireless" to "菜鸟",
            "com.taobao.taobao" to "淘宝",
            "com.xunmeng.pinduoduo" to "拼多多",
            "com.jingdong.app.mall" to "京东",
            "com.sf.activity" to "顺丰",
            "com.fcbox.hivebox" to "丰巢",
            "com.zto.tuxi" to "兔喜",
            "com.kingdee.kuaidi100" to "快递100",
            "com.heytap.mcs" to "系统推送",
            "com.coloros.mcs" to "系统推送",
        )

        fun isServiceConnected(): Boolean = isConnected && activeInstance?.get() != null

        fun ensureBoundOrScan(context: Context): Int {
            if (!isAccessGranted(context)) return 0
            val instance = activeInstance?.get()
            if (isConnected && instance != null) {
                return instance.scanActiveNotifications()
            }
            try {
                requestRebind(
                    ComponentName(context.applicationContext, PickupNotificationService::class.java),
                )
            } catch (_: Throwable) {
                // Ignore if system declines immediate rebind.
            }
            return 0
        }

        fun isAccessGranted(context: Context?): Boolean {
            if (context == null) return false
            return try {
                val flat = Settings.Secure.getString(
                    context.contentResolver,
                    "enabled_notification_listeners",
                )
                if (TextUtils.isEmpty(flat)) return false
                val target = ComponentName(
                    context.applicationContext,
                    PickupNotificationService::class.java,
                )
                flat.split(":").any { name ->
                    name.isNotEmpty() && ComponentName.unflattenFromString(name) == target
                }
            } catch (_: Throwable) {
                false
            }
        }

        private fun buildNotificationTitle(extras: Bundle): String {
            val sb = StringBuilder()
            appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE_BIG)))
            appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE)))
            appendUniqueLine(sb, charSeqToString(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)))
            return sb.toString().trim()
        }

        @Suppress("DEPRECATION")
        private fun appendMessagingStyleLines(sb: StringBuilder, extras: Bundle) {
            try {
                val messages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
                } else {
                    extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                } ?: return
                for (message in messages) {
                    val item = message as? Bundle ?: continue
                    appendUniqueLine(sb, charSeqToString(item.getCharSequence("text")))
                    if (item.containsKey("sender")) {
                        appendUniqueLine(sb, charSeqToString(item.getCharSequence("sender")))
                    }
                }
            } catch (_: Throwable) {
                // Some OEMs replace framework notification extras with custom values.
            }
        }

        private fun appendUniqueLine(sb: StringBuilder, line: String) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return
            if (sb.indexOf(trimmed) >= 0) return
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(trimmed)
        }

        private fun charSeqToString(cs: CharSequence?): String = cs?.toString()?.trim().orEmpty()
    }
}
