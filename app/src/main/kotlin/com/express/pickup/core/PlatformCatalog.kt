package com.express.pickup.core

import java.net.URLEncoder

enum class PlatformGroup {
    IDENTITY,
    PICKUP,
}

data class PlatformLaunchChain(
    val packageName: String,
    val uris: List<String>,
)

data class PlatformEntry(
    val id: String,
    val brand: String,
    val glyph: String,
    val shortName: String,
    val name: String,
    val detail: String,
    val chains: List<PlatformLaunchChain>,
    val primaryUri: String,
    val webUrl: String? = null,
    val toast: String,
    val homeToast: String? = null,
    val actionLabel: String? = null,
    val brandColorHex: Long,
) {
    val packages: List<String> get() = chains.map { it.packageName }
}

/**
 * Platform deep-link catalog for Identity Codes (淘宝/拼多多/菜鸟) and Live Pickup (8 platforms).
 */
object PlatformCatalog {
    private const val TB_IDENTITY_H5 =
        "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true"
    private const val TB_PENDING_H5 =
        "https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/last-mile-fe/m-end-school-tab/home"
    private const val KS_ORDER_H5 =
        "https://app.kwaixiaodian.com/page/kwaishop-trade-order-list-app?layoutType=4&hyId=kwaishopOrder"
    private const val PDD_PACKAGE_H5 =
        "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0"
    private const val CAINIAO_IDENTITY_H5 =
        "https://page.cainiao.com/cn-app-web/identity-code/index.html#/"
    private const val PDD_SCHEME = "pinduoduo://com.xunmeng.pinduoduo/mdkd/package"
    private const val JD_ORDER_URI =
        "openjd://virtual?params=%7B%22category%22%3A%22jump%22%2C%22des%22%3A%22orderlist%22%7D"
    private const val DEWU_ORDER_PATH = "m.dewu.com/router/order/buyer/orderList?tabId=0"

    private fun encodeUrl(url: String): String =
        URLEncoder.encode(url, "UTF-8").replace("+", "%20")

    private fun taobaoChain(h5: String): PlatformLaunchChain {
        val query = "m.taobao.com/tbopen/index.html?h5Url=${encodeUrl(h5)}"
        return PlatformLaunchChain(
            packageName = "com.taobao.taobao",
            uris = listOf("taobao://$query", "tbopen://$query"),
        )
    }

    val ALLOWED_EXTERNAL_PACKAGES: Set<String> = setOf(
        "com.taobao.taobao",
        "com.tmall.wireless",
        "com.xunmeng.pinduoduo",
        "com.jingdong.app.mall",
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite",
        "com.smile.gifmaker",
        "com.kuaishou.nebula",
        "com.shizhuang.duapp",
        "com.cainiao.wireless",
        "com.xingin.xhs",
    )

    val identityEntries: List<PlatformEntry> by lazy {
        val tbChain = taobaoChain(TB_IDENTITY_H5)
        listOf(
            PlatformEntry(
                id = "taobao-code",
                brand = "taobao",
                glyph = "淘",
                shortName = "淘宝",
                name = "淘宝身份码",
                detail = "驿站扫码 · 动态身份码",
                chains = listOf(tbChain),
                primaryUri = tbChain.uris[1],
                webUrl = TB_IDENTITY_H5,
                toast = "已请求打开淘宝身份码",
                actionLabel = "出示",
                brandColorHex = 0xFFFF5000,
            ),
            PlatformEntry(
                id = "pdd-code",
                brand = "pinduoduo",
                glyph = "拼",
                shortName = "拼多多",
                name = "拼多多身份码",
                detail = "多多驿站 · 动态身份码",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.xunmeng.pinduoduo",
                        uris = listOf(
                            "$PDD_SCHEME?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
                            "$PDD_SCHEME?tab=ID_CODE&entry_source=11",
                            PDD_SCHEME,
                        ),
                    ),
                ),
                primaryUri = "$PDD_SCHEME?tab=ID_CODE&entry_source=11",
                webUrl = PDD_PACKAGE_H5,
                toast = "已请求打开多多驿站身份码",
                actionLabel = "出示",
                brandColorHex = 0xFFE02E24,
            ),
            PlatformEntry(
                id = "cainiao-code",
                brand = "cainiao",
                glyph = "菜",
                shortName = "菜鸟",
                name = "菜鸟身份码",
                detail = "菜鸟驿站 · 出库身份码",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.cainiao.wireless",
                        uris = listOf(
                            "cainiao://router/station_code",
                            "cainiao://desktop/station_code",
                        ),
                    ),
                ),
                primaryUri = "cainiao://router/station_code",
                webUrl = CAINIAO_IDENTITY_H5,
                toast = "已请求打开菜鸟身份码",
                homeToast = "已打开菜鸟首页，请点首页“取件码”出示身份码",
                actionLabel = "出示",
                brandColorHex = 0xFF0077FF,
            ),
        )
    }

    val pickupEntries: List<PlatformEntry> by lazy {
        val tbChain = taobaoChain(TB_PENDING_H5)
        val encodedKs = encodeUrl(KS_ORDER_H5)
        listOf(
            PlatformEntry(
                id = "taobao-query",
                brand = "taobao",
                glyph = "淘",
                shortName = "淘宝",
                name = "淘宝待取",
                detail = "待取包裹",
                chains = listOf(tbChain),
                primaryUri = tbChain.uris[1],
                webUrl = TB_PENDING_H5,
                toast = "已请求打开淘宝待取列表，下拉可刷新",
                brandColorHex = 0xFFFF5000,
            ),
            PlatformEntry(
                id = "pdd-query",
                brand = "pinduoduo",
                glyph = "拼",
                shortName = "拼多多",
                name = "拼多多待取",
                detail = "驿站包裹",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.xunmeng.pinduoduo",
                        uris = listOf("$PDD_SCHEME?tab=PACKAGE&entry_source=11", PDD_SCHEME),
                    ),
                ),
                primaryUri = "$PDD_SCHEME?tab=PACKAGE&entry_source=11",
                webUrl = PDD_PACKAGE_H5,
                toast = "已请求打开多多驿站包裹列表",
                brandColorHex = 0xFFE02E24,
            ),
            PlatformEntry(
                id = "cainiao-query",
                brand = "cainiao",
                glyph = "菜",
                shortName = "菜鸟",
                name = "菜鸟待取",
                detail = "驿站包裹",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.cainiao.wireless",
                        uris = listOf("cainiao://client.main"),
                    ),
                ),
                primaryUri = "cainiao://client.main",
                toast = "已请求打开菜鸟查看待取包裹",
                homeToast = "已打开菜鸟首页，请在首页查看待取包裹",
                brandColorHex = 0xFF0077FF,
            ),
            PlatformEntry(
                id = "jd-query",
                brand = "jd",
                glyph = "京",
                shortName = "京东",
                name = "京东待取",
                detail = "订单物流",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.jingdong.app.mall",
                        uris = listOf(JD_ORDER_URI),
                    ),
                ),
                primaryUri = JD_ORDER_URI,
                webUrl = "https://order.jd.com/center/list.action",
                toast = "已请求打开京东订单，点开订单可查看取件码",
                brandColorHex = 0xFFE1251B,
            ),
            PlatformEntry(
                id = "douyin-query",
                brand = "douyin",
                glyph = "抖",
                shortName = "抖音",
                name = "抖音待取",
                detail = "商城订单",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.ss.android.ugc.aweme",
                        uris = listOf("snssdk1128://ecom_order_list", "snssdk1128://wallet"),
                    ),
                    PlatformLaunchChain(
                        packageName = "com.ss.android.ugc.aweme.lite",
                        uris = listOf("snssdk2329://ecom_order_list", "snssdk2329://wallet"),
                    ),
                ),
                primaryUri = "snssdk1128://ecom_order_list",
                toast = "已请求打开抖音订单列表，可看待收货与物流",
                brandColorHex = 0xFF1C1C1E,
            ),
            PlatformEntry(
                id = "ks-query",
                brand = "kuaishou",
                glyph = "快",
                shortName = "快手",
                name = "快手待取",
                detail = "小店订单",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.smile.gifmaker",
                        uris = listOf("kwai://webview?url=$encodedKs"),
                    ),
                    PlatformLaunchChain(
                        packageName = "com.kuaishou.nebula",
                        uris = listOf("ksnebula://webview?url=$encodedKs"),
                    ),
                ),
                primaryUri = "kwai://webview?url=$encodedKs",
                webUrl = KS_ORDER_H5,
                toast = "已请求打开快手小店订单列表",
                brandColorHex = 0xFFFF4906,
            ),
            PlatformEntry(
                id = "xhs-query",
                brand = "xiaohongshu",
                glyph = "书",
                shortName = "小红书",
                name = "小红书待取",
                detail = "市集订单",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.xingin.xhs",
                        uris = listOf("xhsdiscover://rn/lancer-order/order/list"),
                    ),
                ),
                primaryUri = "xhsdiscover://rn/lancer-order/order/list",
                webUrl = "https://www.xiaohongshu.com/",
                toast = "已请求打开小红书订单列表",
                brandColorHex = 0xFFFF2442,
            ),
            PlatformEntry(
                id = "dewu-query",
                brand = "dewu",
                glyph = "得",
                shortName = "得物",
                name = "得物待取",
                detail = "买家订单",
                chains = listOf(
                    PlatformLaunchChain(
                        packageName = "com.shizhuang.duapp",
                        uris = listOf("9dewuapp://$DEWU_ORDER_PATH", "dewuapp://$DEWU_ORDER_PATH"),
                    ),
                ),
                primaryUri = "9dewuapp://$DEWU_ORDER_PATH",
                webUrl = "https://m.dewu.com/",
                toast = "已请求打开得物订单列表",
                brandColorHex = 0xFF00C7C7,
            ),
        )
    }

    fun getOrderedEntries(group: PlatformGroup, savedIds: List<String>): List<PlatformEntry> {
        val base = when (group) {
            PlatformGroup.IDENTITY -> identityEntries
            PlatformGroup.PICKUP -> pickupEntries
        }
        if (savedIds.isEmpty()) return base
        val byId = base.associateBy { it.id }
        val ordered = mutableListOf<PlatformEntry>()
        for (id in savedIds) {
            val hit = byId[id]
            if (hit != null && hit !in ordered) ordered.add(hit)
        }
        for (entry in base) {
            if (entry !in ordered) ordered.add(entry)
        }
        return ordered
    }
}
