package com.express.pickup

import com.express.pickup.core.Code128Encoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Code128EncoderTest {
    @Test
    fun roundTripsArbitraryExclusiveCodes() {
        val samples = listOf("A12BC345", "B98XY765", "YD-2026-99", "\$EX12345\$", "99887766")
        for (sample in samples) {
            val encoded = Code128Encoder.encodeCode128B(sample)
            assertEquals(sample, Code128Encoder.decodeCode128BFromWidths(encoded.widths))
            assertTrue(encoded.totalModules > 0)
        }
    }

    @Test
    fun normalizeAndValidateExclusiveCodes() {
        assertEquals("A12BC345", Code128Encoder.normalizeExclusiveCode("  a 12 bc 345 "))
        assertTrue(Code128Encoder.isValidCode128B("A12BC345"))
        assertFalse(Code128Encoder.isValidCode128B("A"))
        assertFalse(Code128Encoder.isValidCode128B("中文码"))
    }
}
