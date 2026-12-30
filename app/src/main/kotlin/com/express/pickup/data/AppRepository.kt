package com.express.pickup.data

import android.content.Context
import android.content.SharedPreferences
import com.express.pickup.core.Code128Encoder
import com.express.pickup.core.ExclusiveCodeItem
import com.express.pickup.core.IllustrationSettings
import com.express.pickup.core.PickedHistoryItem
import com.express.pickup.core.PickupCodeItem
import com.express.pickup.core.PickupStateEngine
import com.express.pickup.core.PlatformOrderState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Purely local repository storing app data in SharedPreferences and image files in filesDir.
 */
class AppRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val barcodeDir: File = File(appContext.filesDir, "barcodes").apply { mkdirs() }
    val illustrationFile: File = File(appContext.filesDir, "custom_illustration.jpg")

    fun loadExclusiveCodes(): List<ExclusiveCodeItem> = runCatching {
        val raw = prefs.getString(KEY_EXCLUSIVE_CODES, null) ?: return emptyList()
        json.decodeFromString<List<ExclusiveCodeItem>>(raw)
            .filter { it.id.isNotBlank() && it.code.isNotBlank() }
            .map { item ->
                val validPath = if (item.imagePath.isNotBlank() && File(item.imagePath).exists()) {
                    item.imagePath
                } else {
                    ""
                }
                item.copy(
                    code = Code128Encoder.normalizeExclusiveCode(item.code),
                    imagePath = validPath,
                )
            }
            .take(PickupStateEngine.MAX_EXCLUSIVE_CODES)
    }.getOrDefault(emptyList())

    fun saveExclusiveCodes(items: List<ExclusiveCodeItem>) {
        prefs.edit()
            .putString(KEY_EXCLUSIVE_CODES, json.encodeToString(items.take(PickupStateEngine.MAX_EXCLUSIVE_CODES)))
            .apply()
    }

    fun loadPickupCodes(): List<PickupCodeItem> = runCatching {
        val raw = prefs.getString(KEY_PICKUP_CODES, null) ?: return emptyList()
        json.decodeFromString<List<PickupCodeItem>>(raw)
            .filter { it.id.isNotBlank() && it.code.isNotBlank() }
            .take(PickupStateEngine.MAX_PENDING_CODES)
    }.getOrDefault(emptyList())

    fun savePickupCodes(items: List<PickupCodeItem>) {
        prefs.edit()
            .putString(KEY_PICKUP_CODES, json.encodeToString(items.take(PickupStateEngine.MAX_PENDING_CODES)))
            .apply()
    }

    fun loadPickedHistory(): List<PickedHistoryItem> = runCatching {
        val raw = prefs.getString(KEY_PICKED_HISTORY, null) ?: return emptyList()
        json.decodeFromString<List<PickedHistoryItem>>(raw)
            .filter { it.id.isNotBlank() && it.code.isNotBlank() }
            .take(PickupStateEngine.MAX_HISTORY_ITEMS)
    }.getOrDefault(emptyList())

    fun savePickedHistory(items: List<PickedHistoryItem>) {
        prefs.edit()
            .putString(KEY_PICKED_HISTORY, json.encodeToString(items.take(PickupStateEngine.MAX_HISTORY_ITEMS)))
            .apply()
    }

    fun loadHandledMap(): Map<String, Long> = runCatching {
        val raw = prefs.getString(KEY_HANDLED_MAP, null) ?: return emptyMap()
        PickupStateEngine.pruneHandledMap(json.decodeFromString<Map<String, Long>>(raw))
    }.getOrDefault(emptyMap())

    fun saveHandledMap(handledMap: Map<String, Long>) {
        val pruned = PickupStateEngine.pruneHandledMap(handledMap)
        prefs.edit()
            .putString(KEY_HANDLED_MAP, json.encodeToString(pruned))
            .apply()
    }

    fun loadIllustrationSettings(): IllustrationSettings = runCatching {
        val raw = prefs.getString(KEY_ILLUSTRATION, null) ?: return IllustrationSettings()
        val parsed = json.decodeFromString<IllustrationSettings>(raw)
        val validPath = if (parsed.imagePath.isNotBlank() && File(parsed.imagePath).exists()) {
            parsed.imagePath
        } else {
            ""
        }
        parsed.copy(imagePath = validPath)
    }.getOrDefault(IllustrationSettings())

    fun saveIllustrationSettings(settings: IllustrationSettings) {
        prefs.edit()
            .putString(KEY_ILLUSTRATION, json.encodeToString(settings))
            .apply()
    }

    fun loadPlatformOrder(): PlatformOrderState = runCatching {
        val raw = prefs.getString(KEY_PLATFORM_ORDER, null) ?: return PlatformOrderState()
        json.decodeFromString<PlatformOrderState>(raw)
    }.getOrDefault(PlatformOrderState())

    fun savePlatformOrder(order: PlatformOrderState) {
        prefs.edit()
            .putString(KEY_PLATFORM_ORDER, json.encodeToString(order))
            .apply()
    }

    fun deleteFileQuietly(path: String) {
        if (path.isBlank()) return
        try {
            val f = File(path)
            if (f.exists() && f.canonicalPath.startsWith(appContext.filesDir.canonicalPath)) {
                f.delete()
            }
        } catch (_: Throwable) {
            // Ignore cleanup failure.
        }
    }

    companion object {
        private const val PREFS_NAME = "yiqujian_store_v2"
        private const val KEY_EXCLUSIVE_CODES = "exclusive_codes"
        private const val KEY_PICKUP_CODES = "pickup_codes"
        private const val KEY_PICKED_HISTORY = "picked_history"
        private const val KEY_HANDLED_MAP = "handled_map"
        private const val KEY_ILLUSTRATION = "illustration_settings"
        private const val KEY_PLATFORM_ORDER = "platform_order"
    }
}
