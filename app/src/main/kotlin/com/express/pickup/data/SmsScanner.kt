package com.express.pickup.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.express.pickup.PickupMessageStore
import com.express.pickup.core.RawMessageRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Purely local SMS inbox scanner. Reads only SMS within the configured time window and cutoff.
 */
object SmsScanner {
    private const val MAX_SMS_ROWS = 300

    data class ScanResult(
        val records: List<RawMessageRecord> = emptyList(),
        val errorMessage: String? = null,
    )

    fun hasSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun scanInbox(context: Context, days: Int): ScanResult = withContext(Dispatchers.IO) {
        if (!hasSmsPermission(context)) {
            return@withContext ScanResult(errorMessage = "未获取短信读取权限，请在系统应用权限中开启读取短信")
        }
        val appContext = context.applicationContext
        val safeDays = PickupMessageStore.clampSmsScanDays(days)
        val records = mutableListOf<RawMessageRecord>()
        try {
            val daysCutoff = System.currentTimeMillis() - (safeDays * 86_400_000L)
            val ignoreBefore = PickupMessageStore.getSmsIgnoreBeforeTs(appContext)
            val cutoff = max(daysCutoff, ignoreBefore)
            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
            )
            appContext.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(cutoff.toString()),
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val addressCol = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyCol = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateCol = cursor.getColumnIndex(Telephony.Sms.DATE)
                var count = 0
                while (cursor.moveToNext() && count < MAX_SMS_ROWS) {
                    count++
                    val body = if (bodyCol >= 0) cursor.getString(bodyCol) else null
                    if (!PickupMessageStore.looksLikePickupMessage(body)) continue
                    records.add(
                        RawMessageRecord(
                            source = "sms",
                            address = if (addressCol >= 0) cursor.getString(addressCol).orEmpty() else "",
                            body = body.orEmpty(),
                            date = if (dateCol >= 0) cursor.getLong(dateCol) else System.currentTimeMillis(),
                        ),
                    )
                }
            }
            PickupMessageStore.setLastSmsSyncTs(appContext, System.currentTimeMillis())
            ScanResult(records = records)
        } catch (_: SecurityException) {
            ScanResult(errorMessage = "未获取短信读取权限，请在系统应用权限中开启读取短信")
        } catch (_: Throwable) {
            ScanResult(errorMessage = "短信扫描失败，请稍后重试")
        }
    }
}
