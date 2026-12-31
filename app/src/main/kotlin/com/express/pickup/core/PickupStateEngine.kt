package com.express.pickup.core

import java.util.UUID

/**
 * Pure domain state engine implementing deduplication, auto-signoff, history, and anti-resurrection.
 */
object PickupStateEngine {
    const val HANDLED_TTL_MS = 35L * 86_400_000L
    const val CLIPBOARD_SUPPRESS_MS = 7L * 86_400_000L
    const val CLOCK_SKEW_MS = 60_000L
    const val MAX_PENDING_CODES = 100
    const val MAX_HISTORY_ITEMS = 60
    const val MAX_HANDLED_ENTRIES = 300
    const val MAX_EXCLUSIVE_CODES = 20

    data class PickupState(
        val codes: List<PickupCodeItem> = emptyList(),
        val history: List<PickedHistoryItem> = emptyList(),
        val handledMap: Map<String, Long> = emptyMap(),
    )

    data class SignOffOutcome(
        val state: PickupState,
        val clearedCount: Int,
        val recordedCount: Int,
    )

    data class ImportOutcome(
        val state: PickupState,
        val addedCount: Int,
        val duplicateCount: Int,
        val skippedHandledCount: Int,
        val addedItems: List<PickupCodeItem>,
    )

    fun newId(): String = UUID.randomUUID().toString()

    fun pruneHandledMap(sourceMap: Map<String, Long>, now: Long = System.currentTimeMillis()): Map<String, Long> {
        val cutoff = now - HANDLED_TTL_MS
        return sourceMap.entries
            .filter { (key, ts) -> key.isNotEmpty() && ts >= cutoff }
            .sortedByDescending { it.value }
            .take(MAX_HANDLED_ENTRIES)
            .associate { it.key to it.value }
    }

    fun recordHandled(
        handledMap: Map<String, Long>,
        rawCode: String,
        handledAt: Long = System.currentTimeMillis(),
        now: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        val key = PickupParser.dedupKey(rawCode)
        if (key.isEmpty()) return handledMap
        val mutable = handledMap.toMutableMap()
        val prev = mutable[key] ?: 0L
        mutable[key] = maxOf(prev, handledAt)
        return pruneHandledMap(mutable, now)
    }

    fun unmarkHandled(handledMap: Map<String, Long>, rawCode: String): Map<String, Long> {
        val key = PickupParser.dedupKey(rawCode)
        if (key.isEmpty() || !handledMap.containsKey(key)) return handledMap
        return handledMap - key
    }

    fun isBlockedByHandled(
        handledMap: Map<String, Long>,
        rawCode: String,
        messageTs: Long,
        source: String = "sms",
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val key = PickupParser.dedupKey(rawCode)
        val handledAt = handledMap[key] ?: return false
        if (handledAt <= 0L) return false
        if (source == "clipboard") {
            return (now - handledAt) < CLIPBOARD_SUPPRESS_MS
        }
        return messageTs <= handledAt + CLOCK_SKEW_MS
    }

    fun hasSavedCode(codes: List<PickupCodeItem>, rawCode: String): Boolean {
        val key = PickupParser.dedupKey(rawCode)
        return key.isNotEmpty() && codes.any { PickupParser.dedupKey(it.code) == key }
    }

    private fun prependHistory(
        history: List<PickedHistoryItem>,
        item: PickupCodeItem,
        reason: String,
        handledAt: Long,
    ): List<PickedHistoryItem> {
        val key = PickupParser.dedupKey(item.code)
        val filtered = history.filter { PickupParser.dedupKey(it.code) != key }
        val entry = PickedHistoryItem(
            id = newId(),
            code = item.code,
            label = item.label,
            source = item.source,
            reason = if (reason == "auto_signed") "auto_signed" else "picked",
            createdAt = if (item.createdAt > 0L) item.createdAt else handledAt,
            handledAt = handledAt,
        )
        return (listOf(entry) + filtered).take(MAX_HISTORY_ITEMS)
    }

    fun applyCompletedItems(
        state: PickupState,
        completedItems: List<ParsedCompleted>,
        now: Long = System.currentTimeMillis(),
    ): SignOffOutcome {
        if (completedItems.isEmpty()) return SignOffOutcome(state, 0, 0)
        val codes = state.codes.toMutableList()
        var history = state.history
        var handled = state.handledMap
        var clearedCount = 0
        var recordedCount = 0

        for (entry in completedItems) {
            val normalizedCode = PickupParser.normalizePickupCode(entry.code)
            if (normalizedCode.isEmpty()) continue
            val key = PickupParser.dedupKey(normalizedCode)
            val ts = if (entry.timestamp > 0L) entry.timestamp else now
            handled = recordHandled(handled, normalizedCode, ts, now)
            recordedCount++

            val idx = codes.indexOfFirst { PickupParser.dedupKey(it.code) == key }
            if (idx >= 0) {
                val activeItem = codes[idx]
                if (activeItem.createdAt <= ts + CLOCK_SKEW_MS) {
                    codes.removeAt(idx)
                    history = prependHistory(history, activeItem, "auto_signed", ts)
                    clearedCount++
                }
            }
        }

        return SignOffOutcome(
            state = PickupState(codes = codes, history = history, handledMap = handled),
            clearedCount = clearedCount,
            recordedCount = recordedCount,
        )
    }

    fun importParsedItems(
        state: PickupState,
        items: List<ParsedArrival>,
        fallbackSource: String = "paste",
        respectHandled: Boolean = true,
        now: Long = System.currentTimeMillis(),
    ): ImportOutcome {
        if (items.isEmpty()) {
            return ImportOutcome(state, 0, 0, 0, emptyList())
        }
        val existingKeys = state.codes.map { PickupParser.dedupKey(it.code) }.toMutableSet()
        val addedItems = mutableListOf<PickupCodeItem>()
        var duplicateCount = 0
        var skippedHandledCount = 0
        var handled = state.handledMap

        val sorted = items.sortedByDescending { it.timestamp }
        for (entry in sorted) {
            val normalizedCode = PickupParser.normalizePickupCode(entry.code)
            if (normalizedCode.isEmpty()) continue
            val key = PickupParser.dedupKey(normalizedCode)
            if (key in existingKeys) {
                duplicateCount++
                continue
            }
            val source = entry.source.ifBlank { fallbackSource }
            val ts = if (entry.timestamp > 0L) entry.timestamp else now
            if (respectHandled && isBlockedByHandled(handled, normalizedCode, ts, source, now)) {
                skippedHandledCount++
                continue
            }
            if (!respectHandled) {
                handled = unmarkHandled(handled, normalizedCode)
            }
            existingKeys.add(key)
            addedItems.add(
                PickupCodeItem(
                    id = newId(),
                    code = normalizedCode,
                    label = entry.label.ifBlank { "快递驿站" }.trim().take(24),
                    source = source,
                    createdAt = ts,
                ),
            )
        }

        if (addedItems.isEmpty()) {
            return ImportOutcome(state, 0, duplicateCount, skippedHandledCount, emptyList())
        }

        val retainedAdded = addedItems.take(MAX_PENDING_CODES)
        val updatedCodes = (retainedAdded + state.codes).take(MAX_PENDING_CODES)
        return ImportOutcome(
            state = state.copy(codes = updatedCodes, handledMap = handled),
            addedCount = retainedAdded.size,
            duplicateCount = duplicateCount,
            skippedHandledCount = skippedHandledCount,
            addedItems = retainedAdded,
        )
    }

    fun markCodePicked(
        state: PickupState,
        id: String,
        now: Long = System.currentTimeMillis(),
    ): PickupState {
        val target = state.codes.find { it.id == id } ?: return state
        return PickupState(
            codes = state.codes.filterNot { it.id == id },
            history = prependHistory(state.history, target, "picked", now),
            handledMap = recordHandled(state.handledMap, target.code, now, now),
        )
    }

    fun markAllPicked(
        state: PickupState,
        now: Long = System.currentTimeMillis(),
    ): Pair<PickupState, Int> {
        if (state.codes.isEmpty()) return state to 0
        var history = state.history
        var handled = state.handledMap
        val count = state.codes.size
        for (item in state.codes.asReversed()) {
            history = prependHistory(history, item, "picked", now)
            handled = recordHandled(handled, item.code, now, now)
        }
        return PickupState(codes = emptyList(), history = history, handledMap = handled) to count
    }

    fun deleteCode(
        state: PickupState,
        id: String,
        now: Long = System.currentTimeMillis(),
    ): PickupState {
        val target = state.codes.find { it.id == id } ?: return state
        return state.copy(
            codes = state.codes.filterNot { it.id == id },
            handledMap = recordHandled(state.handledMap, target.code, now, now),
        )
    }

    fun restoreFromHistory(
        state: PickupState,
        historyId: String,
        now: Long = System.currentTimeMillis(),
    ): Pair<PickupState, PickedHistoryItem?> {
        val entry = state.history.find { it.id == historyId } ?: return state to null
        val updatedHistory = state.history.filterNot { it.id == historyId }
        val updatedHandled = unmarkHandled(state.handledMap, entry.code)
        val updatedCodes = if (hasSavedCode(state.codes, entry.code)) {
            state.codes
        } else {
            val restored = PickupCodeItem(
                id = newId(),
                code = entry.code,
                label = entry.label,
                source = entry.source,
                createdAt = if (entry.createdAt > 0L) entry.createdAt else now,
            )
            (listOf(restored) + state.codes).take(MAX_PENDING_CODES)
        }
        return PickupState(
            codes = updatedCodes,
            history = updatedHistory,
            handledMap = updatedHandled,
        ) to entry
    }

    fun buildExclusiveDisplayNames(items: List<ExclusiveCodeItem>): Map<String, String> {
        val unnamedCount = items.count { it.label.isBlank() }
        var unnamedIndex = 0
        val result = LinkedHashMap<String, String>(items.size)
        for (item in items) {
            if (item.label.isNotBlank()) {
                result[item.id] = item.label
            } else {
                unnamedIndex++
                result[item.id] = if (unnamedCount > 1) "专属码 $unnamedIndex" else "专属码"
            }
        }
        return result
    }
}
