package com.express.pickup.core

/**
 * Pure offline express SMS and notification parser, noise filter, and sign-off detector.
 * Ported directly from parser.js with full behavioral parity.
 */
object PickupParser {
    private val STRONG_CODE_KEYWORD_RE = Regex(
        """(?:取件码|提货码|取货码|开箱码|取件密码|提货密码|取货密码|凭码|货架号|提件码|自提码)""",
    )
    private val EXPRESS_CONTEXT_RE = Regex(
        """(?:取件码|提货码|取货码|开箱码|取件密码|提货密码|取货密码|凭码|货架号|提件码|自提码|快递柜|智能柜|驿站|菜鸟|丰巢|蜂巢|兔喜|易递通|妈妈驿站|熊猫快收|驿收发|驿小哥|溪鸟|蓝店|小兵驿站|速递易|格格货栈|快递超市|代收点|快递点|快件|包裹|快递已到|已到站|已入库|已入柜|已存放|存放至|已放至|请及时取|待取件|待领取|已签收|已取件|已取出|已出站|已出库|已领取)""",
    )
    private val SIGNED_OFF_RE = Regex(
        """(?:已签收|签收成功|已取件|取件成功|已领取|领取成功|已取出|取出成功|已出库|已出站|已完成取件|取走成功|已成功(?:领取|取件|取出|签收|出库|出站)|成功(?:领取|取件|取出|签收)|您已取走|已被取走|本人签收|门卫签收|代收签收|驿站签收|已自提|已从.{0,12}取出|包裹已.{0,8}签收|快件已.{0,8}签收|快递已.{0,8}签收)""",
    )
    private val NOT_SIGNED_OFF_GUARD_RE = Regex(
        """(?:未签收|待签收|尚未签收|未取件|待取件|尚未取件|未领取|待领取)""",
    )
    private val OTP_REJECT_RE = Regex(
        """(?:验证码|校验码|动态码|动态密码|登录密码|支付密码|交易密码|安全码|短信码|确认码|授权码|随机码|口令|切勿泄露|请勿向他人泄露|打死也不要告诉|非本人操作|登录验证|修改密码|重置密码|绑定手机|解绑)""",
    )
    private val FINANCE_REJECT_RE = Regex(
        """(?:尾号\d{4}.*(?:消费|支出|收入|转入|转出|余额|还款|扣款)|信用卡账单|还款日|最低还款|话费余额|流量提醒)""",
    )

    private data class BrandPattern(val name: String, val regex: Regex)

    private val BRAND_PATTERNS = listOf(
        BrandPattern("易递通", Regex("易递通")),
        BrandPattern("菜鸟驿站", Regex("菜鸟驿站|菜鸟")),
        BrandPattern("丰巢", Regex("丰巢|蜂巢")),
        BrandPattern("兔喜生活", Regex("兔喜(?:生活|快递超市|驿站)?")),
        BrandPattern("妈妈驿站", Regex("妈妈驿站")),
        BrandPattern("熊猫快收", Regex("熊猫快收")),
        BrandPattern("驿收发", Regex("驿收发")),
        BrandPattern("速递易", Regex("速递易|近邻宝|格格货栈")),
        BrandPattern("小兵驿站", Regex("小兵驿站")),
        BrandPattern("溪鸟", Regex("溪鸟")),
        BrandPattern("拼多多驿站", Regex("多多买菜|拼多多")),
        BrandPattern("京东快递", Regex("京东(?:快递|物流|派送|自提柜|智能柜)?")),
        BrandPattern("顺丰", Regex("顺丰(?:速运|快递)?")),
        BrandPattern("中通", Regex("中通(?:快递)?")),
        BrandPattern("圆通", Regex("圆通(?:速递|快递)?")),
        BrandPattern("韵达", Regex("韵达(?:快递)?")),
        BrandPattern("申通", Regex("申通(?:快递)?")),
        BrandPattern("极兔", Regex("极兔(?:速递|快递)?")),
        BrandPattern("邮政EMS", Regex("邮政|EMS", RegexOption.IGNORE_CASE)),
        BrandPattern("德邦", Regex("德邦(?:快递|物流)?")),
    )

    private val STATION_BRANDS = setOf(
        "易递通", "菜鸟驿站", "丰巢", "兔喜生活", "妈妈驿站",
        "熊猫快收", "驿收发", "速递易", "小兵驿站", "溪鸟", "拼多多驿站",
    )
    private val CARRIER_BRANDS = setOf(
        "京东快递", "顺丰", "中通", "圆通", "韵达", "申通", "极兔", "邮政EMS", "德邦",
    )

    private val TRACKING_PREFIX_RE = Regex(
        """^(?:SF|YT|ZT|YD|ST|JT|JD|JDV|EMS|DPK|KK|DB|YZ|CN|CAINIAO)\d{7,}$""",
        RegexOption.IGNORE_CASE,
    )
    private val PHONE_RE = Regex("""^1[3-9]\d{9}$""")
    private val HOTLINE_RE = Regex("""^(?:400|800|95\d{3}|10\d{3,6})""")
    private val DATE_LIKE_RE = Regex("""^(?:20\d{2}[-/.]\d{1,2}(?:[-/.]\d{1,2})?|\d{1,2}[:：]\d{2})$""")
    private val FORBIDDEN_BEFORE_RE = Regex(
        """(?:验证码|校验码|动态码|手机号|手机|电话|热线|客服|联系|单号|运单号|快递单号|订单号|尾号|查询|详询|致电|拨打|回复|密码重置)\s*[:：为是]?\s*$""",
    )

    private val EXPLICIT_RE = Regex(
        """(?:取件码|提货码|取货码|开箱码|取件密码|提货密码|取货密码|提件码|自提码|货架号|凭码)\s*(?:为|是|[:：])?\s*[\(\[【「《"']?\s*([A-Za-z0-9][A-Za-z0-9\-*]*(?:(?:\s*[\)\]】」》"']?\s*[、,，/&＆和及]\s*[\(\[【「《"']?\s*|\s+)[A-Za-z0-9][A-Za-z0-9\-*]*)*)""",
    )
    private val PING_RE = Regex(
        """凭\s*[\(\[【「《"']?\s*([A-Za-z0-9]{1,5}(?:-[A-Za-z0-9]{1,6}){1,3}|[A-Za-z]?\d{4,8})\s*[\)\]】」》"']?\s*(?:到|去|至|领取|取件|取货|自取|在|扫码|开箱|可)""",
    )
    private val HYPHEN_RE = Regex(
        """(?:^|[^A-Za-z0-9-*])([A-Za-z]{0,3}\d{1,4}-[A-Za-z0-9]{1,5}(?:-[A-Za-z0-9]{1,6})?)(?=$|[^A-Za-z0-9-*])""",
    )
    private val FALLBACK_CONTEXT_RE = Regex(
        """(?:快递柜|智能柜|丰巢|蜂巢|驿站|菜鸟|兔喜|易递通|妈妈驿站|熊猫快收|已入柜|已到站|已存放)""",
    )
    private val FALLBACK_RE = Regex(
        """(?:编号|编码|密码|码)\s*(?:为|是|[:：])?\s*[\(\[【「《"']?\s*([A-Za-z]{0,3}\d{4,8})""",
    )
    private val FIELD_PLACE_RE = Regex(
        """(?:驿站名称|取件地点|取件地址|自提点|代收点|存放地点|柜机地址|收货点|站点)\s*[:：]\s*([^\n，。,;；]{2,20})""",
    )
    private val INLINE_PLACE_RE = Regex(
        """(?:已到达|已到|已存放在|存放在|已存放至|存放至|已存入|存入|已放入|放入|已放至|放至|放于|已放在|放在|已投递至|投递至|已投递到|投递到|请到|到|至)([^\n，。,;；：:]{2,18}?(?:驿站|智能柜|快递柜|丰巢柜|蜂巢柜|自提柜|快递超市|超市|代收点|服务站|快递点|快递站|门卫室|门卫处|收发室|菜鸟点))""",
    )
    private val BRACKET_TAG_RE = Regex("""[【\[]([^】\]]{2,14})[】\]]""")
    private val TRIM_PUNCT_RE = Regex("""^[\[\(【（'"`]+|[\]\)】）'"`，。,.；;!！?？]+$""")
    private val DASH_SPACE_RE = Regex("""\s*-\s*""")
    private val MULTI_SPACE_RE = Regex("""\s+""")
    private val DIGIT_RE = Regex("""\d""")
    private val CANDIDATE_SHAPE_RE = Regex("""^[A-Z0-9][A-Z0-9\- ]*[A-Z0-9]$""")
    private val DIGITS_ONLY_RE = Regex("""^\d+$""")
    private val YEAR_ONLY_RE = Regex("""^20\d{2}$""")
    private val GROUP_SPLIT_RE = Regex("""\s*[\)\]】」》"']?\s*[、,，/&＆和及]\s*[\(\[【「《"']?\s*""")
    private val LETTER_SPACE_DIGITS_RE = Regex("""^[A-Za-z]\s+\d{2,6}$""")
    private val SINGLE_LETTER_RE = Regex("""^[A-Za-z]$""")
    private val DIGITS_2_6_RE = Regex("""^\d{2,6}$""")
    private val DIGITS_1_2_RE = Regex("""^\d{1,2}$""")
    private val CLEAN_PREFIX_RE = Regex(
        """^(?:已到达|已到|到达|已存放在|存放在|已存放至|存放至|已存入|存入|已放入|放入|已放至|放至|放于|已放在|放在|已投递至|投递至|已投递到|投递到|请到|到|至|在|前往)\s*""",
    )
    private val CLEAN_SUFFIX_RE = Regex("""(?:领取|取件|自取|签收|取货|包裹|快件|快递(?!(?:柜|超市|驿站|点|站))).*$""")
    private val CLEAN_PUNCT_TAIL_RE = Regex("""[，。,.；;！!？?（(].*$""")
    private val BRACKET_SPLIT_RE = Regex("""(?=(?:^|\n)\s*[【\[])""")
    private val BRACKET_OPEN_RE = Regex("""[【\[]""")

    fun toHalfWidth(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch in '\uFF01'..'\uFF5E' -> sb.append((ch.code - 0xFEE0).toChar())
                ch == '\u3000' -> sb.append(' ')
                ch == '－' || ch == '—' || ch == '–' || ch == '﹣' -> sb.append('-')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalizePickupCode(raw: String?): String =
        toHalfWidth(raw)
            .trim()
            .replace(TRIM_PUNCT_RE, "")
            .replace(DASH_SPACE_RE, "-")
            .replace(MULTI_SPACE_RE, " ")
            .uppercase()

    fun dedupKey(code: String?): String =
        normalizePickupCode(code).replace(MULTI_SPACE_RE, "").lowercase()

    fun isValidCandidateCode(raw: String?, beforeText: String?): Boolean {
        if (raw.orEmpty().contains('*') || raw.orEmpty().contains('＊')) return false
        val code = normalizePickupCode(raw)
        if (code.length !in 3..20) return false
        if (!DIGIT_RE.containsMatchIn(code)) return false
        if (!CANDIDATE_SHAPE_RE.matches(code)) return false
        if (!beforeText.isNullOrEmpty()) {
            val tail = if (beforeText.length > 16) beforeText.takeLast(16) else beforeText
            if (FORBIDDEN_BEFORE_RE.containsMatchIn(tail)) return false
        }

        val compact = code.replace(Regex("""[\s-]"""), "")
        if (compact.length !in 3..16) return false
        if (PHONE_RE.matches(compact)) return false
        if (HOTLINE_RE.containsMatchIn(compact) && compact.length >= 8) return false
        if (TRACKING_PREFIX_RE.matches(compact)) return false
        if (DATE_LIKE_RE.matches(code)) return false
        if (DIGITS_ONLY_RE.matches(compact)) {
            val minDigits = if ('-' in code) 3 else 4
            if (compact.length < minDigits || compact.length > 9) return false
        }
        if (YEAR_ONLY_RE.matches(compact)) return false
        if (compact.count { it.isDigit() } < 2) return false
        return true
    }

    fun looksLikeExpressMessage(text: String?): Boolean {
        val normalized = toHalfWidth(text)
        if (normalized.isBlank()) return false
        val hasStrongKeyword = STRONG_CODE_KEYWORD_RE.containsMatchIn(normalized)
        val hasExpressContext = EXPRESS_CONTEXT_RE.containsMatchIn(normalized)
        if (!hasExpressContext) return false
        if (!hasStrongKeyword &&
            (OTP_REJECT_RE.containsMatchIn(normalized) || FINANCE_REJECT_RE.containsMatchIn(normalized))
        ) {
            return false
        }
        return true
    }

    fun isSignedOffMessage(text: String?): Boolean {
        val normalized = toHalfWidth(text)
        if (normalized.isBlank()) return false
        if (NOT_SIGNED_OFF_GUARD_RE.containsMatchIn(normalized)) return false
        return SIGNED_OFF_RE.containsMatchIn(normalized)
    }

    private fun cleanStationName(raw: String?): String {
        var s = raw.orEmpty().trim()
            .replace(Regex("""^[【\[]|[】\]]$"""), "")
            .replace(CLEAN_PREFIX_RE, "")
            .replace(CLEAN_SUFFIX_RE, "")
            .replace(CLEAN_PUNCT_TAIL_RE, "")
            .replace(MULTI_SPACE_RE, " ")
            .trim()
        if (s.length > 16) s = s.take(16)
        return s
    }

    fun extractLabel(text: String?, sourceApp: String = ""): String {
        val normalized = toHalfWidth(text)
        val foundStations = mutableListOf<String>()
        val foundCarriers = mutableListOf<String>()

        for (brand in BRAND_PATTERNS) {
            if (brand.regex.containsMatchIn(normalized)) {
                if (brand.name in STATION_BRANDS && brand.name !in foundStations) {
                    foundStations.add(brand.name)
                } else if (brand.name in CARRIER_BRANDS && brand.name !in foundCarriers) {
                    foundCarriers.add(brand.name)
                }
            }
        }

        var place = ""
        val fieldMatch = FIELD_PLACE_RE.find(normalized)
        if (fieldMatch != null) {
            place = cleanStationName(fieldMatch.groupValues[1])
        }
        if (place.isEmpty()) {
            val placeMatch = INLINE_PLACE_RE.find(normalized)
            if (placeMatch != null) {
                place = cleanStationName(placeMatch.groupValues[1])
            }
        }

        val headerTag = BRACKET_TAG_RE.find(normalized)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val station = foundStations.firstOrNull().orEmpty()
        val carrier = foundCarriers.firstOrNull().orEmpty()

        val label = when {
            place.isNotEmpty() -> when {
                carrier.isNotEmpty() && carrier !in place && (carrier.length + place.length + 3) <= 24 ->
                    "$carrier · $place"
                station.isNotEmpty() && station !in place && (station.length + place.length + 3) <= 24 ->
                    "$station · $place"
                else -> place
            }
            carrier.isNotEmpty() && station.isNotEmpty() -> "$carrier · $station"
            station.isNotEmpty() -> station
            carrier.isNotEmpty() -> if (Regex("快递柜|智能柜|丰巢|蜂巢|自提柜").containsMatchIn(normalized)) {
                "$carrier · 智能柜"
            } else {
                "$carrier · 快递驿站"
            }
            headerTag.isNotEmpty() && !Regex("通知|提醒|服务|消息|短信").containsMatchIn(headerTag) -> headerTag
            Regex("快递柜|智能柜|自提柜|开箱码").containsMatchIn(normalized) -> "智能柜"
            Regex("门卫|收发室|保安").containsMatchIn(normalized) -> "门卫处"
            sourceApp.isNotEmpty() && Regex("微信|易递通|菜鸟|丰巢|拼多多|京东|顺丰|兔喜").containsMatchIn(sourceApp) ->
                "${sourceApp}取件"
            else -> "快递驿站"
        }

        return label.take(24)
    }

    private fun extractCodesFromSingleMessage(messageText: String): List<String> {
        val normalized = toHalfWidth(messageText)
        if (!looksLikeExpressMessage(normalized)) return emptyList()

        val results = mutableListOf<String>()
        val seen = HashSet<String>()
        fun pushIfValid(raw: String, beforeText: String) {
            val code = normalizePickupCode(raw)
            if (!isValidCandidateCode(code, beforeText)) return
            val key = dedupKey(code)
            if (seen.add(key)) {
                results.add(code)
            }
        }

        for (match in EXPLICIT_RE.findAll(normalized)) {
            val start = match.range.first
            val before = normalized.substring(maxOf(0, start - 20), start)
            val listPart = match.groupValues[1]
            val rawGroups = listPart.split(GROUP_SPLIT_RE)
            for (group in rawGroups) {
                val trimmedGroup = group.trim()
                if (trimmedGroup.isEmpty()) continue
                if (LETTER_SPACE_DIGITS_RE.matches(trimmedGroup)) {
                    pushIfValid(trimmedGroup, before)
                    continue
                }
                val tokens = trimmedGroup.split(MULTI_SPACE_RE)
                var idx = 0
                while (idx < tokens.size) {
                    val token = tokens[idx]
                    if (token.isEmpty()) {
                        idx++
                        continue
                    }
                    if (SINGLE_LETTER_RE.matches(token) &&
                        idx + 1 < tokens.size &&
                        DIGITS_2_6_RE.matches(tokens[idx + 1])
                    ) {
                        pushIfValid("$token ${tokens[idx + 1]}", before)
                        idx += 2
                        continue
                    }
                    if (!DIGIT_RE.containsMatchIn(token)) break
                    pushIfValid(token, before)
                    idx++
                }
            }
        }

        if (results.isEmpty()) {
            for (match in PING_RE.findAll(normalized)) {
                val end = match.range.last + 1
                if (end < normalized.length && normalized[end] == '*') continue
                val start = match.range.first
                val before = normalized.substring(maxOf(0, start - 20), start)
                pushIfValid(match.groupValues[1], before)
            }
        }

        if (results.isEmpty()) {
            for (match in HYPHEN_RE.findAll(normalized)) {
                val group1 = match.groupValues[1]
                val idx = match.range.first + (match.value.length - group1.length)
                val endIdx = idx + group1.length
                if (endIdx < normalized.length && normalized[endIdx] == '*') continue
                if (idx > 0 && normalized[idx - 1] == '*') continue
                val before = normalized.substring(maxOf(0, idx - 20), idx)
                val segs = group1.split('-')
                val looksLikeMonthDay = segs.size == 2 &&
                    DIGITS_1_2_RE.matches(segs[0]) &&
                    DIGITS_1_2_RE.matches(segs[1]) &&
                    segs[0].toInt() <= 12 &&
                    segs[1].toInt() <= 31
                if (looksLikeMonthDay) continue
                pushIfValid(group1, before)
            }
        }

        if (results.isEmpty() &&
            !OTP_REJECT_RE.containsMatchIn(normalized) &&
            !FINANCE_REJECT_RE.containsMatchIn(normalized) &&
            FALLBACK_CONTEXT_RE.containsMatchIn(normalized)
        ) {
            for (match in FALLBACK_RE.findAll(normalized)) {
                val end = match.range.last + 1
                if (end < normalized.length && normalized[end] == '*') continue
                val start = match.range.first
                val before = normalized.substring(maxOf(0, start - 20), start)
                pushIfValid(match.groupValues[1], before)
            }
        }

        return results
    }

    private fun splitMessages(rawText: String?): List<String> {
        val text = rawText.orEmpty().replace(Regex("\r\n?"), "\n").trim()
        if (text.isEmpty()) return emptyList()

        val paragraphs = text.split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotEmpty() }
        val chunks = mutableListOf<String>()

        for (para in paragraphs) {
            val bracketStarts = BRACKET_OPEN_RE.findAll(para).count()
            if (bracketStarts > 1) {
                val parts = para.split(BRACKET_SPLIT_RE).map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size > 1) {
                    chunks.addAll(parts)
                    continue
                }
            }

            val lines = para.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            val codeLines = lines.count { STRONG_CODE_KEYWORD_RE.containsMatchIn(toHalfWidth(it)) }
            if (lines.size > 1 && codeLines > 1) {
                chunks.addAll(lines)
            } else {
                chunks.add(para)
            }
        }

        return chunks
    }

    fun parseMessagesDetailed(
        rawText: String?,
        source: String = "paste",
        sourceApp: String = "",
        timestamp: Long = System.currentTimeMillis(),
    ): ParseResult {
        val chunks = splitMessages(rawText)
        val arrivals = mutableListOf<ParsedArrival>()
        val completed = mutableListOf<ParsedCompleted>()
        val seenArrivals = HashSet<String>()
        val seenCompleted = HashSet<String>()

        for (chunk in chunks) {
            val extracted = extractCodesFromSingleMessage(chunk)
            if (extracted.isEmpty()) continue
            val signedOff = isSignedOffMessage(chunk)
            val snippet = chunk.replace(MULTI_SPACE_RE, " ").take(80)

            if (signedOff) {
                for (code in extracted) {
                    val key = dedupKey(code)
                    if (!seenCompleted.add(key)) continue
                    completed.add(
                        ParsedCompleted(
                            code = code,
                            source = source,
                            sourceApp = sourceApp,
                            timestamp = timestamp,
                            snippet = snippet,
                        ),
                    )
                }
                continue
            }

            val label = extractLabel(chunk, sourceApp)
            for (code in extracted) {
                val key = dedupKey(code)
                if (!seenArrivals.add(key)) continue
                arrivals.add(
                    ParsedArrival(
                        code = code,
                        label = label,
                        source = source,
                        sourceApp = sourceApp,
                        timestamp = timestamp,
                        snippet = snippet,
                    ),
                )
            }
        }

        return ParseResult(arrivals = arrivals, completed = completed)
    }

    fun parseMessages(
        rawText: String?,
        source: String = "paste",
        sourceApp: String = "",
        timestamp: Long = System.currentTimeMillis(),
    ): List<ParsedArrival> = parseMessagesDetailed(rawText, source, sourceApp, timestamp).arrivals

    fun parseRecordsDetailed(records: List<RawMessageRecord>): ParseResult {
        if (records.isEmpty()) return ParseResult(emptyList(), emptyList())
        val arrivalsMap = LinkedHashMap<String, ParsedArrival>()
        val completedMap = LinkedHashMap<String, ParsedCompleted>()

        for (rec in records) {
            val primaryBody = rec.text.ifBlank { rec.body }
            val combined = listOf(rec.title, primaryBody).filter { it.isNotBlank() }.joinToString("\n")
            val ts = rec.timestamp ?: rec.date ?: System.currentTimeMillis()
            val detailed = parseMessagesDetailed(
                rawText = combined,
                source = rec.source.ifBlank { "notification" },
                sourceApp = rec.app.ifBlank { rec.address },
                timestamp = ts,
            )
            for (item in detailed.completed) {
                val key = dedupKey(item.code)
                val prev = completedMap[key]
                if (prev == null || item.timestamp > prev.timestamp) {
                    completedMap[key] = item
                }
            }
            for (item in detailed.arrivals) {
                val key = dedupKey(item.code)
                val prev = arrivalsMap[key]
                if (prev == null || item.timestamp > prev.timestamp) {
                    arrivalsMap[key] = item
                }
            }
        }

        return ParseResult(
            arrivals = arrivalsMap.values.toList(),
            completed = completedMap.values.toList(),
        )
    }

    fun parseRecords(records: List<RawMessageRecord>): List<ParsedArrival> =
        parseRecordsDetailed(records).arrivals
}
