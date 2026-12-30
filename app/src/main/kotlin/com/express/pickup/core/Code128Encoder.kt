package com.express.pickup.core

/**
 * ISO/IEC 15417 Code 128B encoder and decoder, ported directly from barcode.js.
 */
object Code128Encoder {
    val CODE128_PATTERNS: List<String> = listOf(
        "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
        "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
        "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
        "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
        "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
        "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
        "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
        "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
        "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
        "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
        "114131", "311141", "411131", "211412", "211214", "211232", "2331112",
    )

    private const val START_B = 104
    private const val STOP = 106

    private val patternToSymbol: Map<String, Int> by lazy {
        CODE128_PATTERNS.withIndex().associate { (index, pattern) -> pattern to index }
    }

    data class EncodedBarcode(
        val text: String,
        val symbols: List<Int>,
        val widths: IntArray,
        val totalModules: Int,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is EncodedBarcode) return false
            return text == other.text &&
                symbols == other.symbols &&
                widths.contentEquals(other.widths) &&
                totalModules == other.totalModules
        }

        override fun hashCode(): Int {
            var result = text.hashCode()
            result = 31 * result + symbols.hashCode()
            result = 31 * result + widths.contentHashCode()
            result = 31 * result + totalModules
            return result
        }
    }

    fun normalizeExclusiveCode(raw: String?): String =
        raw.orEmpty().trim().replace(Regex("\\s+"), "").uppercase()

    fun isValidCode128B(text: String): Boolean {
        if (text.length !in 2..32) return false
        for (ch in text) {
            val code = ch.code
            if (code < 32 || code > 126) return false
        }
        return true
    }

    fun encodeCode128B(text: String): EncodedBarcode {
        require(text.isNotEmpty()) { "Barcode text cannot be empty" }
        val symbols = ArrayList<Int>(text.length + 3)
        symbols.add(START_B)
        var checksum = START_B

        for (i in text.indices) {
            val charCode = text[i].code
            require(charCode in 32..126) { "Unsupported Code 128B character: ${text[i]}" }
            val sym = charCode - 32
            symbols.add(sym)
            checksum += sym * (i + 1)
        }

        symbols.add(checksum % 103)
        symbols.add(STOP)

        val widthsList = ArrayList<Int>(symbols.size * 6 + 1)
        var totalModules = 0
        for (sym in symbols) {
            val pattern = CODE128_PATTERNS[sym]
            for (ch in pattern) {
                val w = ch - '0'
                widthsList.add(w)
                totalModules += w
            }
        }

        return EncodedBarcode(
            text = text,
            symbols = symbols,
            widths = widthsList.toIntArray(),
            totalModules = totalModules,
        )
    }

    fun decodeCode128BFromWidths(widths: IntArray): String {
        require(widths.size >= 19 && (widths.size - 7) % 6 == 0) {
            "Invalid Code 128 width sequence"
        }
        val symbols = ArrayList<Int>((widths.size - 7) / 6)
        var i = 0
        while (i < widths.size - 7) {
            val pat = buildString(6) {
                for (j in 0 until 6) append(widths[i + j])
            }
            val sym = patternToSymbol[pat] ?: throw IllegalArgumentException("Unknown pattern: $pat")
            symbols.add(sym)
            i += 6
        }
        val stopPat = buildString(7) {
            for (j in widths.size - 7 until widths.size) append(widths[j])
        }
        require(patternToSymbol[stopPat] == STOP) { "Missing stop pattern" }
        require(symbols.firstOrNull() == START_B) { "Not Code 128B" }

        var checksum = START_B
        val output = StringBuilder(symbols.size - 2)
        for (idx in 1 until symbols.size - 1) {
            val sym = symbols[idx]
            checksum += sym * idx
            output.append((sym + 32).toChar())
        }
        val expectedCheck = checksum % 103
        val actualCheck = symbols.last()
        require(expectedCheck == actualCheck) { "Checksum mismatch" }
        return output.toString()
    }
}
