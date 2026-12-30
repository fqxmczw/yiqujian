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

/**
 * Captures express pickup notifications (WeChat, SMS, Cainiao, HiveBox, etc.) locally on-device.
 */
class PickupNotificationService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
            if (sbn == null) return
            if (!PickupMessageStore.isNotifyCaptureEnabled(this)) return
            val pkg = sbn.packageName
            if (pkg.isNullOrEmpty() || packageName == pkg) return
            if (sbn.isOngoing) return

            val notification = sbn.notification ?: return
            val extras = notification.extras ?: return

            val title = charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE))
            val body = buildNotificationBody(extras)
            if (body.isEmpty() && title.isEmpty()) return

            val combined = if (title.isEmpty()) body else "$title\n$body"
            val knownApp = KNOWN_PACKAGES[pkg]
            val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            val hasCodeKeyword = PickupMessageStore.hasStrongPickupKeyword(combined)
            if (isGroupSummary && !hasCodeKeyword) return
            val accepted = if (knownApp != null) {
                PickupMessageStore.looksLikePickupMessage(combined)
            } else {
                hasCodeKeyword
            }
            if (!accepted) return

            val appLabel = knownApp ?: "通知"
            val postTime = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis()
            PickupMessageStore.enqueue(this, "notification", appLabel, title, body, postTime)
        } catch (_: Throwable) {
            // Never crash notification listener on malformed OEM payloads.
        }
    }

    override fun onListenerDisconnected() {
        try {
            requestRebind(ComponentName(this, PickupNotificationService::class.java))
        } catch (_: Throwable) {
            // Android may rebind after the next system notification instead.
        }
    }

    companion object {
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
        )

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

        private fun buildNotificationBody(extras: Bundle): String {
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
