package com.express.pickup

import com.express.pickup.core.PickupParser
import com.express.pickup.core.RawMessageRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PickupParserTest {
    @Test
    fun extractsPickupCodesAndLabelsFromChineseExpressTemplates() {
        data class Case(val text: String, val codes: List<String>, val labelIncludes: String)

        val cases = listOf(
            Case(
                text = "【菜鸟驿站】您的包裹已到幸福小区菜鸟驿站，凭取件码8-2-3065领取，客服13800138000",
                codes = listOf("8-2-3065"),
                labelIncludes = "幸福小区菜鸟驿站",
            ),
            Case(
                text = "【丰巢】请凭取件码 654321 到东门丰巢柜取件，运单号SF1234567890123",
                codes = listOf("654321"),
                labelIncludes = "东门丰巢柜",
            ),
            Case(
                text = "包裹入站通知\n取件码：A12-3045\n驿站名称：北门易递通驿站\n快递公司：中通快递",
                codes = listOf("A12-3045"),
                labelIncludes = "北门易递通驿站",
            ),
            Case(
                text = "【兔喜生活】您有2个中通包裹已到阳光花园兔喜快递超市，取件码：5-3-1028、5-3-1029",
                codes = listOf("5-3-1028", "5-3-1029"),
                labelIncludes = "阳光花园",
            ),
            Case(
                text = "【妈妈驿站】您的圆通快件已到达南门妈妈驿站，凭 1-2-3 领取",
                codes = listOf("1-2-3"),
                labelIncludes = "南门妈妈驿站",
            ),
            Case(
                text = "【拼多多】您的包裹已存放在东区智能柜，开箱码：Ａ ９０３６",
                codes = listOf("A 9036"),
                labelIncludes = "东区智能柜",
            ),
            Case(
                text = "【京东快递】您的包裹已放入西门自提柜，提货码为839201，请24小时内取件",
                codes = listOf("839201"),
                labelIncludes = "京东",
            ),
        )

        for (item in cases) {
            val parsed = PickupParser.parseMessages(item.text)
            assertEquals("Failed for: ${item.text}", item.codes, parsed.map { it.code })
            assertTrue(
                "Expected label '${parsed[0].label}' to include '${item.labelIncludes}'",
                parsed[0].label.contains(item.labelIncludes),
            )
        }
    }

    @Test
    fun batchParsesMultiplePastedMessagesAndDeduplicates() {
        val batch = listOf(
            "【菜鸟驿站】您的包裹已到北门菜鸟驿站，取件码：12-3-4567",
            "【丰巢】请凭取件码 908172 到东门丰巢柜取件",
            "【菜鸟驿站】重复提醒：取件码 12-3-4567 请及时领取",
        ).joinToString("\n")

        val parsed = PickupParser.parseMessages(batch)
        assertEquals(listOf("12-3-4567", "908172"), parsed.map { it.code })
    }

    @Test
    fun rejectsOtpBankAlertsAndNonPickupNotifications() {
        val nonPickup = listOf(
            "【淘宝】验证码 849201，15分钟内有效，切勿泄露给他人",
            "【菜鸟】您的登录验证码为 392014，请勿向他人泄露",
            "【驿小哥】您的登录验证码为838714，请勿向他人泄露",
            "【顺丰速运】您的登录动态密码为 582910，5分钟内有效",
            "【招商银行】您尾号8821的储蓄卡消费128.00元，余额9988.00元",
            "【顺丰速运】您的快件SF1234567890123已发出，快递员电话13912345678，预计11-25送达",
            "【菜鸟驿站】您的包裹已于2026-11-24签收，详询4001234567",
        )

        for (text in nonPickup) {
            val parsed = PickupParser.parseMessages(text)
            assertTrue("Should have rejected: $text", parsed.isEmpty())
        }
    }

    @Test
    fun parseRecordsHandlesStructuredAndroidNotificationAndSmsPayloads() {
        val records = listOf(
            RawMessageRecord(
                source = "notification",
                app = "微信",
                title = "易递通",
                text = "包裹到站提醒：取件码 36-4-1029，请到南门驿站领取",
                timestamp = 1730000000000L,
            ),
            RawMessageRecord(
                source = "sms",
                address = "10690000",
                body = "【顺丰】您的快件已存入丰巢柜，取件码884721",
                date = 1730000005000L,
            ),
        )
        val parsed = PickupParser.parseRecords(records)
        assertEquals(listOf("36-4-1029", "884721"), parsed.map { it.code })
        assertEquals("notification", parsed[0].source)
        assertEquals("sms", parsed[1].source)
    }

    @Test
    fun extractsPickupCodeFromYixiaogeWithAddressNumbers() {
        val text = "您好，您的顺丰快递4172已到学府路88号校内16宿舍楼后面快递服务中心（人工货架），可凭S3-6-1849到店大学快递中心店提取。"
        val records = listOf(
            RawMessageRecord(source = "sms", body = "【驿小哥】$text"),
            RawMessageRecord(source = "notification", app = "通知", title = "驿小哥", text = text),
        )
        for (record in records) {
            val parsed = PickupParser.parseRecordsDetailed(listOf(record))
            assertEquals(record.source, listOf("S3-6-1849"), parsed.arrivals.map { it.code })
            assertEquals(record.source, parsed.arrivals[0].source)
            assertTrue(parsed.completed.isEmpty())
        }
    }

    @Test
    fun detectsSignedOffMessagesAndNeverImportsThemAsPending() {
        val signedOffMsgs = listOf(
            "【菜鸟驿站】您的包裹（取件码8-2-3065）已签收，如有疑问请联系驿站",
            "【易递通】签收通知：取件码 A12-3045 已出站，感谢使用",
            "【丰巢】您的快件（取件码 654321）已取出，欢迎下次使用",
            "【兔喜生活】您的包裹取件码 5-3-1028 已成功领取",
        )
        for (msg in signedOffMsgs) {
            assertTrue("Expected signed-off: $msg", PickupParser.isSignedOffMessage(msg))
            val res = PickupParser.parseMessagesDetailed(msg)
            assertEquals("Should not import signed-off as arrival: $msg", 0, res.arrivals.size)
            assertEquals("Should extract completed code: $msg", 1, res.completed.size)
        }

        val arrival = "【易递通】您的包裹已到北门驿站，请凭取件码 9-4-1120 用于高拍仪签收"
        assertFalse(PickupParser.isSignedOffMessage(arrival))
        val arrivalRes = PickupParser.parseMessagesDetailed(arrival)
        assertEquals(listOf("9-4-1120"), arrivalRes.arrivals.map { it.code })
        assertTrue(arrivalRes.completed.isEmpty())
    }

    @Test
    fun parseRecordsDetailedKeepsNewestTimestampRegardlessOfOrder() {
        val tOld = 1730000000000L
        val tNew = 1730100000000L
        val ascending = listOf(
            RawMessageRecord(source = "sms", body = "【菜鸟驿站】您的包裹已到北门驿站，取件码 1-2-3045", date = tOld),
            RawMessageRecord(source = "sms", body = "【菜鸟驿站】您的新包裹已到北门驿站，取件码 1-2-3045", date = tNew),
            RawMessageRecord(source = "sms", body = "【丰巢】取件码 654321 已取出", date = tOld),
            RawMessageRecord(source = "sms", body = "【丰巢】取件码 654321 已取出", date = tNew),
        )
        val detailed = PickupParser.parseRecordsDetailed(ascending)
        assertEquals(1, detailed.arrivals.size)
        assertEquals(tNew, detailed.arrivals[0].timestamp)
        assertEquals(1, detailed.completed.size)
        assertEquals(tNew, detailed.completed[0].timestamp)
    }

    @Test
    fun extractsBracketedPinduoduoAndLockerCodesAndPreservesLockerSuffix() {
        val original = "您的商品已存放至递管家快递柜，请凭取件码（L10-20）及时取件，今日共1个快递待取。"
        val parsedOriginal = PickupParser.parseRecords(
            listOf(
                RawMessageRecord(
                    source = "notification",
                    app = "拼多多",
                    title = "商品待取件提醒",
                    text = original,
                ),
            ),
        )
        assertEquals(listOf("L10-20"), parsedOriginal.map { it.code })
        assertEquals("递管家快递柜", parsedOriginal[0].label)

        val numericParen = "您的商品已存放至递管家快递柜，请凭取件码（654321）及时取件，今日共1个快递待取。"
        assertEquals(listOf("654321"), PickupParser.parseMessages(numericParen).map { it.code })

        val twoLetterParen = "您的商品已存放至递管家快递柜，请凭取件码（LK10-20）及时取件，今日共1个快递待取。"
        assertEquals(listOf("LK10-20"), PickupParser.parseMessages(twoLetterParen).map { it.code })

        val mixedParen = "您的商品已存放至递管家快递柜，请凭取件码L10-20、（L10-21）及时取件，今日共2个快递待取。"
        assertEquals(listOf("L10-20", "L10-21"), PickupParser.parseMessages(mixedParen).map { it.code })

        val fullwidthParen = "您的商品已存放至递管家快递柜，请凭取件码（Ｌ１０－２０）及时取件。"
        assertEquals(listOf("L10-20"), PickupParser.parseMessages(fullwidthParen).map { it.code })

        val masked = "您的商品已存放至递管家快递柜，请凭取件码（L10-20**）及时取件。"
        assertTrue(PickupParser.parseMessages(masked).isEmpty())
    }
}
