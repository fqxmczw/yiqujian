package com.express.pickup

import com.express.pickup.core.ExclusiveCodeItem
import com.express.pickup.core.ParsedArrival
import com.express.pickup.core.ParsedCompleted
import com.express.pickup.core.PickupStateEngine
import com.express.pickup.core.PickupStateEngine.PickupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickupStateEngineTest {
    @Test
    fun pickedCodeBlocksOldSmsResurrectionAndAllowsRestore() {
        val tArrival = 1_730_000_000_000L
        val tPicked = tArrival + 120_000L
        val arrival = ParsedArrival("8-2-3065", "菜鸟驿站", "sms", "", tArrival, "")

        val imported = PickupStateEngine.importParsedItems(
            state = PickupState(),
            items = listOf(arrival),
            now = tArrival,
        )
        assertEquals(1, imported.addedCount)
        val id = imported.state.codes.first().id

        val pickedState = PickupStateEngine.markCodePicked(imported.state, id, now = tPicked)
        assertTrue(pickedState.codes.isEmpty())
        assertEquals(1, pickedState.history.size)

        // Same old SMS must not resurrect
        val rescan = PickupStateEngine.importParsedItems(
            state = pickedState,
            items = listOf(arrival),
            respectHandled = true,
            now = tPicked + 10_000L,
        )
        assertEquals(0, rescan.addedCount)
        assertEquals(1, rescan.skippedHandledCount)

        // Restoring from history unmarks handled and returns code to pending
        val (restored, restoredEntry) = PickupStateEngine.restoreFromHistory(
            pickedState,
            pickedState.history.first().id,
            now = tPicked + 20_000L,
        )
        assertEquals("8-2-3065", restoredEntry?.code)
        assertEquals(1, restored.codes.size)
        assertTrue(restored.history.isEmpty())
    }

    @Test
    fun autoSignOffClearsMatchingPendingCodeIntoHistory() {
        val tArrival = 1_730_000_000_000L
        val tSigned = tArrival + 300_000L
        val imported = PickupStateEngine.importParsedItems(
            state = PickupState(),
            items = listOf(ParsedArrival("A12-3045", "易递通", "notification", "微信", tArrival, "")),
            now = tArrival,
        )
        val signOff = PickupStateEngine.applyCompletedItems(
            state = imported.state,
            completedItems = listOf(ParsedCompleted("A12-3045", "notification", "微信", tSigned, "")),
            now = tSigned,
        )
        assertEquals(1, signOff.clearedCount)
        assertTrue(signOff.state.codes.isEmpty())
        assertEquals("auto_signed", signOff.state.history.first().reason)
    }

    @Test
    fun buildExclusiveDisplayNamesNumbersMultipleUnnamedItems() {
        val items = listOf(
            ExclusiveCodeItem("1", "AAA111", ""),
            ExclusiveCodeItem("2", "BBB222", "家人"),
            ExclusiveCodeItem("3", "CCC333", ""),
        )
        val names = PickupStateEngine.buildExclusiveDisplayNames(items)
        assertEquals("专属码 1", names["1"])
        assertEquals("家人", names["2"])
        assertEquals("专属码 2", names["3"])
    }

    @Test
    fun importParsedItemsCapsAddedCountAtMaxPending() {
        val batch = (1..105).map { idx ->
            ParsedArrival("1-2-${1000 + idx}", "递管家快递柜", "notification", "拼多多", 1_730_000_000_000L + idx, "")
        }
        val outcome = PickupStateEngine.importParsedItems(PickupState(), batch)
        assertEquals(PickupStateEngine.MAX_PENDING_CODES, outcome.state.codes.size)
        assertEquals(PickupStateEngine.MAX_PENDING_CODES, outcome.addedCount)
    }
}
