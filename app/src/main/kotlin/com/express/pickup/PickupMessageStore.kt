package com.express.pickup

import android.content.Context
import android.content.SharedPreferences
import com.express.pickup.core.RawMessageRecord
import org.json.JSONArray
import org.json.JSONObject

/**
 * Purely local SharedPreferences store for captured notifications, shares, and auto-import settings.
 * Preserves the exact SharedPreferences name ("pickup_auto_import") and keys from v1.x for seamless upgrades.
 */
object PickupMessageStore {
    private const val PREFS_NAME = "pickup_auto_import"
    private const val KEY_PENDING = "pending_messages"
    private const val KEY_RECENT_HASHES = "recent_hashes"
    private const val KEY_SMS_AUTO_SYNC = "sms_auto_sync"
    private const val KEY_SMS_SCAN_DAYS = "sms_scan_days"
    private const val KEY_NOTIFY_ENABLED = "notify_enabled"
    private const val KEY_NOTIFY_COUNT = "notify_captured_count"
    private const val KEY_LAST_SMS_TS = "last_sms_sync_ts"
    private const val KEY_LAST_NOTIFY_TS = "last_notify_ts"
    private const val KEY_SMS_IGNORE_BEFORE = "sms_ignore_before_ts"
    private const val MAX_PENDING = 80
    private const val MAX_HASHES = 120

    private val STRONG_KEYWORDS = arrayOf(
        "取件码", "提货码", "取货码", "开箱码", "取件密码", "提货密码", "取货密码",
        "凭码", "货架号", "提件码", "自提码",
    )

    private val EXPRESS_KEYWORDS = arrayOf(
        "取件码", "提货码", "取货码", "开箱码", "取件密码", "提货密码", "取货密码",
        "凭码", "货架号", "提件码", "自提码", "快递柜", "智能柜", "驿站", "菜鸟",
        "丰巢", "蜂巢", "兔喜", "易递通", "妈妈驿站", "熊猫快收", "驿收发", "驿小哥", "溪鸟",
        "蓝店", "小兵驿站", "速递易", "格格货栈", "快递超市", "代收点", "快件",
        "包裹", "快递已到", "已到站", "已入库", "已入柜", "已存放", "已存放在",
        "已放入", "待取件", "待领取", "已签收", "签收成功", "已取件", "取件成功",
        "已取出", "已出站", "已出库", "已领取", "领取成功",
    )

    private val STRONG_STATION_KEYWORDS = arrayOf(
        "取件码", "提货码", "取货码", "开箱码", "取件密码", "凭码", "货架号",
        "易递通", "菜鸟驿站", "丰巢", "蜂巢", "兔喜", "妈妈驿站", "熊猫快收", "驿收发", "驿小哥", "快递柜",
    )

    private val OTP_KEYWORDS = arrayOf(
        "验证码", "校验码", "动态码", "动态密码", "登录密码", "支付密码",
        "交易密码", "安全码", "授权码", "切勿泄露", "请勿向他人泄露", "非本人操作",
    )

    fun interface OnPendingChangedListener {
        fun onPendingChanged()
    }

    @Volatile
    private var listener: OnPendingChangedListener? = null

    fun setListener(newListener: OnPendingChangedListener?) {
        listener = newListener
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun containsAny(text: String, keywords: Array<String>): Boolean =
        keywords.any { text.contains(it) }

    private fun containsDigit(text: String): Boolean {
        for (c in text) {
            if (c in '0'..'9' || c in '\uFF10'..'\uFF19') return true
        }
        return false
    }

    fun hasStrongPickupKeyword(text: String?): Boolean {
        if (text.isNullOrEmpty() || !containsDigit(text)) return false
        if (containsAny(text, STRONG_KEYWORDS)) return true
        return containsAny(text, STRONG_STATION_KEYWORDS) && !containsAny(text, OTP_KEYWORDS)
    }

    fun looksLikePickupMessage(text: String?): Boolean {
        if (text.isNullOrEmpty() || !containsDigit(text)) return false
        if (containsAny(text, STRONG_KEYWORDS)) return true
        return containsAny(text, EXPRESS_KEYWORDS) && !containsAny(text, OTP_KEYWORDS)
    }

    fun clampSmsScanDays(days: Int): Int =
        if (days == 1 || days == 3 || days == 7 || days == 14) days else 7

    @Synchronized
    fun enqueue(
        context: Context?,
        source: String?,
        app: String?,
        title: String?,
        text: String?,
        timestamp: Long,
    ): Boolean {
        if (context == null || text.isNullOrBlank()) return false
        val safeTitle = title?.trim().orEmpty()
        val safeText = text.trim()
        val safeApp = app?.trim().orEmpty()
        val safeSource = source ?: "notification"
        val ts = if (timestamp > 0L) timestamp else System.currentTimeMillis()

        val sp = prefs(context)
        val signature = "$safeSource|$safeTitle|$safeText"
        if (safeSource != "share" && isRecentDuplicate(sp, signature)) {
            return false
        }

        try {
            var pending = JSONArray(sp.getString(KEY_PENDING, "[]"))
            val item = JSONObject().apply {
                put("source", safeSource)
                put("app", safeApp)
                put("title", safeTitle)
                put("text", safeText)
                put("timestamp", ts)
            }
            pending.put(item)

            if (pending.length() > MAX_PENDING) {
                val trimmed = JSONArray()
                for (i in pending.length() - MAX_PENDING until pending.length()) {
                    trimmed.put(pending.get(i))
                }
                pending = trimmed
            }

            val editor = sp.edit().putString(KEY_PENDING, pending.toString())
            if (safeSource != "share") {
                recordRecentHash(sp, editor, signature)
            }
            if (safeSource == "notification") {
                editor.putInt(KEY_NOTIFY_COUNT, sp.getInt(KEY_NOTIFY_COUNT, 0) + 1)
                editor.putLong(KEY_LAST_NOTIFY_TS, ts)
            }
            editor.apply()
        } catch (_: Exception) {
            return false
        }

        listener?.onPendingChanged()
        return true
    }

    private fun isRecentDuplicate(sp: SharedPreferences, signature: String): Boolean {
        return try {
            val hash = Integer.toHexString(signature.hashCode()) + "_" + signature.length
            val hashes = JSONArray(sp.getString(KEY_RECENT_HASHES, "[]"))
            for (i in 0 until hashes.length()) {
                if (hash == hashes.optString(i)) return true
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun recordRecentHash(sp: SharedPreferences, editor: SharedPreferences.Editor, signature: String) {
        try {
            val hash = Integer.toHexString(signature.hashCode()) + "_" + signature.length
            var hashes = JSONArray(sp.getString(KEY_RECENT_HASHES, "[]"))
            hashes.put(hash)
            if (hashes.length() > MAX_HASHES) {
                val trimmed = JSONArray()
                for (i in hashes.length() - MAX_HASHES until hashes.length()) {
                    trimmed.put(hashes.get(i))
                }
                hashes = trimmed
            }
            editor.putString(KEY_RECENT_HASHES, hashes.toString())
        } catch (_: Exception) {
            // Ignore hash cache error.
        }
    }

    @Synchronized
    fun drainPendingRecords(context: Context): List<RawMessageRecord> {
        val sp = prefs(context)
        val raw = sp.getString(KEY_PENDING, "[]") ?: "[]"
        if (raw == "[]") return emptyList()
        sp.edit().putString(KEY_PENDING, "[]").apply()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        RawMessageRecord(
                            source = obj.optString("source", "notification"),
                            app = obj.optString("app", ""),
                            title = obj.optString("title", ""),
                            text = obj.optString("text", ""),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun getPendingCount(context: Context): Int = try {
        JSONArray(prefs(context).getString(KEY_PENDING, "[]")).length()
    } catch (_: Exception) {
        0
    }

    fun isSmsAutoSyncEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SMS_AUTO_SYNC, true)

    fun setSmsAutoSyncEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMS_AUTO_SYNC, enabled).apply()
    }

    fun getSmsScanDays(context: Context): Int =
        clampSmsScanDays(prefs(context).getInt(KEY_SMS_SCAN_DAYS, 7))

    fun setSmsScanDays(context: Context, days: Int) {
        prefs(context).edit().putInt(KEY_SMS_SCAN_DAYS, clampSmsScanDays(days)).apply()
    }

    fun isNotifyCaptureEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFY_ENABLED, true)

    fun setNotifyCaptureEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NOTIFY_ENABLED, enabled).apply()
    }

    fun getNotifyCapturedCount(context: Context): Int =
        prefs(context).getInt(KEY_NOTIFY_COUNT, 0)

    fun getLastSmsSyncTs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_SMS_TS, 0L)

    fun setLastSmsSyncTs(context: Context, ts: Long) {
        prefs(context).edit().putLong(KEY_LAST_SMS_TS, ts).apply()
    }

    fun getLastNotifyTs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_NOTIFY_TS, 0L)

    fun getSmsIgnoreBeforeTs(context: Context): Long =
        prefs(context).getLong(KEY_SMS_IGNORE_BEFORE, 0L)

    fun setSmsIgnoreBeforeTs(context: Context, ts: Long) {
        prefs(context).edit().putLong(KEY_SMS_IGNORE_BEFORE, maxOf(0L, ts)).apply()
    }
}
