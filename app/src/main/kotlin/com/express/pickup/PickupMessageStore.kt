package com.express.pickup

import android.content.Context
import android.content.SharedPreferences
import com.express.pickup.core.RawMessageRecord
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Purely local SharedPreferences store for captured notifications, shares, and auto-import settings.
 * Preserves the exact SharedPreferences name ("pickup_auto_import") and settings keys from v1.x.
 */
object PickupMessageStore {
    private const val PREFS_NAME = "pickup_auto_import"
    private const val KEY_PENDING = "pending_messages"
    private const val KEY_RECENT_HASHES_V2 = "recent_hashes_v2"
    private const val KEY_SMS_AUTO_SYNC = "sms_auto_sync"
    private const val KEY_SMS_SCAN_DAYS = "sms_scan_days"
    private const val KEY_NOTIFY_ENABLED = "notify_enabled"
    private const val KEY_NOTIFY_COUNT = "notify_captured_count"
    private const val KEY_LAST_SMS_TS = "last_sms_sync_ts"
    private const val KEY_LAST_NOTIFY_TS = "last_notify_ts"
    private const val KEY_SMS_IGNORE_BEFORE = "sms_ignore_before_ts"
    private const val MAX_PENDING = 80
    private const val MAX_HASHES = 120
    private const val DEDUP_WINDOW_MS = 12L * 3_600_000L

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
        if (context == null) return false
        val safeTitle = title?.trim().orEmpty()
        val safeText = text?.trim().orEmpty()
        if (safeTitle.isEmpty() && safeText.isEmpty()) return false

        val effectiveTitle = if (safeText.isEmpty()) "" else safeTitle
        val effectiveText = safeText.ifEmpty { safeTitle }
        val safeApp = app?.trim().orEmpty()
        val safeSource = source ?: "notification"
        val now = System.currentTimeMillis()
        val ts = if (timestamp > 0L) timestamp else now

        val sp = prefs(context)
        val signature = "$safeSource|$safeApp|$effectiveTitle|$effectiveText"
        val hash = sha256Hex(signature)
        if (safeSource != "share" && isRecentDuplicate(sp, hash, now)) {
            return false
        }

        try {
            var pending = parseJsonArraySafely(sp.getString(KEY_PENDING, "[]"))
            val item = JSONObject().apply {
                put("source", safeSource)
                put("app", safeApp)
                put("title", effectiveTitle)
                put("text", effectiveText)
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
                recordRecentHash(sp, editor, hash, now)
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

    private fun parseJsonArraySafely(raw: String?): JSONArray = try {
        if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
    } catch (_: Exception) {
        JSONArray()
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    private fun loadRecentHashMap(sp: SharedPreferences, now: Long): MutableMap<String, Long> {
        val map = LinkedHashMap<String, Long>()
        val raw = sp.getString(KEY_RECENT_HASHES_V2, null) ?: return map
        try {
            val obj = JSONObject(raw)
            val cutoff = now - DEDUP_WINDOW_MS
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val ts = obj.optLong(key, 0L)
                if (ts >= cutoff) {
                    map[key] = ts
                }
            }
        } catch (_: Exception) {
            // Reset corrupted hash cache safely.
        }
        return map
    }

    private fun isRecentDuplicate(sp: SharedPreferences, hash: String, now: Long): Boolean {
        val map = loadRecentHashMap(sp, now)
        val prevTs = map[hash] ?: return false
        return (now - prevTs) < DEDUP_WINDOW_MS
    }

    private fun recordRecentHash(
        sp: SharedPreferences,
        editor: SharedPreferences.Editor,
        hash: String,
        now: Long,
    ) {
        try {
            val map = loadRecentHashMap(sp, now)
            map[hash] = now
            val pruned = map.entries
                .sortedByDescending { it.value }
                .take(MAX_HASHES)
            val out = JSONObject()
            for ((k, v) in pruned) {
                out.put(k, v)
            }
            editor.putString(KEY_RECENT_HASHES_V2, out.toString())
        } catch (_: Exception) {
            // Ignore hash cache error.
        }
    }

    @Synchronized
    fun peekPendingRecords(context: Context): List<RawMessageRecord> {
        val sp = prefs(context)
        val raw = sp.getString(KEY_PENDING, "[]") ?: "[]"
        if (raw == "[]") return emptyList()
        val arr = try {
            JSONArray(raw)
        } catch (_: Exception) {
            sp.edit().putString(KEY_PENDING, "[]").apply()
            return emptyList()
        }
        return buildList(arr.length()) {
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
    }

    @Synchronized
    fun ackPendingRecords(context: Context, count: Int) {
        if (count <= 0) return
        val sp = prefs(context)
        val arr = parseJsonArraySafely(sp.getString(KEY_PENDING, "[]"))
        if (count >= arr.length()) {
            sp.edit().putString(KEY_PENDING, "[]").apply()
            return
        }
        val remaining = JSONArray()
        for (i in count until arr.length()) {
            remaining.put(arr.get(i))
        }
        sp.edit().putString(KEY_PENDING, remaining.toString()).apply()
    }

    @Synchronized
    fun drainPendingRecords(context: Context): List<RawMessageRecord> {
        val records = peekPendingRecords(context)
        if (records.isNotEmpty()) {
            ackPendingRecords(context, records.size)
        }
        return records
    }

    @Synchronized
    fun getPendingCount(context: Context): Int =
        parseJsonArraySafely(prefs(context).getString(KEY_PENDING, "[]")).length()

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

    private const val HEX_CHARS = "0123456789abcdef"
}
