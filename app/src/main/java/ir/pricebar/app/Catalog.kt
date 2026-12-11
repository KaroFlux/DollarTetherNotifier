package ir.pricebar.app

/**
 * منابع آماده (Built-in Providers) و قالب داراییها.
 * همهی این آدرسها رایگان و بدون کلید هستند و قبل از انتشار امتحان شدهاند
 * (بهجز نوبیتکس که از سرور خارج از ایران جواب نداد).
 */
object Catalog {
    private const val TGJU1 = "https://call1.tgju.org/ajax.json"
    private const val TGJU2 = "https://call2.tgju.org/ajax.json"
    private const val TGJU3 = "https://call3.tgju.org/ajax.json"
    private const val WALLEX_TRADES = "https://api.wallex.ir/v1/trades?symbol="
    private const val WALLEX_MARKETS = "https://api.wallex.ir/v1/markets"
    private const val YAHOO1 = "https://query1.finance.yahoo.com/v8/finance/chart/"
    private const val YAHOO2 = "https://query2.finance.yahoo.com/v8/finance/chart/"
    private const val YQ = "?interval=1d&range=1d"

    class Entry(
        val name: String,
        val url: String,
        val path: String,
        val changePath: String = "",
        val factor: Double = 1.0
    ) {
        fun toProvider() = Provider(newId(), name, url, path, changePath, factor)
    }

    class Group(
        val id: String,
        val name: String,
        val short: String,
        val icon: String,
        val unit: String,
        val decimals: Int,
        val providers: List<Entry>
    ) {
        fun toAsset() = Asset(
            id, name, short, icon, unit, decimals, true,
            providers.map { it.toProvider() }.toMutableList()
        )
    }

    /** کلید tgju؛ rial=true یعنی قیمت ریالی است و به تومان تبدیل میشود */
    private fun tgju(key: String, rial: Boolean, server: Int = 1): Entry {
        val url = when (server) { 2 -> TGJU2; 3 -> TGJU3; else -> TGJU1 }
        val title = "tgju" + (if (server > 1) " (سرور $server)" else "") + (if (rial) " • ریال→تومان" else "")
        return Entry(title, url, "current.$key.p", "current.$key.dp", if (rial) 0.1 else 1.0)
    }

    private fun yahoo(symbol: String, server2: Boolean = false) = Entry(
        "Yahoo Finance" + (if (server2) " (سرور ۲)" else ""),
        (if (server2) YAHOO2 else YAHOO1) + symbol + YQ,
        "chart.result[0].meta.regularMarketPrice",
        "chart.result[0].meta.regularMarketChangePercent"
    )

    private fun wallexTrade(symbol: String) =
        Entry("والکس (آخرین معامله)", WALLEX_TRADES + symbol, "result.latestTrades[0].price")

    private fun wallexMarket(symbol: String) = Entry(
        "والکس (آمار بازار)", WALLEX_MARKETS,
        "result.symbols.$symbol.stats.lastPrice", "result.symbols.$symbol.stats.24h_ch"
    )

    /** شش مورد اول، داراییهای پیشفرض هستند */
    val GROUPS: List<Group> = listOf(
        Group("usd", "دلار", "دلار", "usd", "تومان", 0, listOf(
            tgju("price_dollar_rl", true), tgju("price_dollar_rl", true, 2), tgju("price_dollar_rl", true, 3)
        )),
        Group("usdt", "تتر", "تتر", "tether", "تومان", 0, listOf(
            wallexTrade("USDTTMN"), wallexMarket("USDTTMN"), tgju("crypto-tether-irr", true),
            Entry("نوبیتکس", "https://api.nobitex.ir/market/stats?srcCurrency=usdt&dstCurrency=rls",
                "stats.usdt-rls.latest", "stats.usdt-rls.dayChange", 0.1)
        )),
        Group("btc", "بیتکوین", "BTC", "btc", "$", 0, listOf(
            tgju("crypto-bitcoin", false), wallexTrade("BTCUSDT"), yahoo("BTC-USD")
        )),
        Group("gold", "طلای اونس", "طلا", "gold", "$", 1, listOf(
            tgju("ons", false), yahoo("GC%3DF"), tgju("ons", false, 2)
        )),
        Group("brent", "نفت برنت", "برنت", "oil", "$", 2, listOf(
            tgju("oil_brent", false), yahoo("BZ%3DF"), tgju("oil_brent", false, 2)
        )),
        Group("spx", "S&P 500", "S&P", "chart_up", "", 1, listOf(
            yahoo("%5EGSPC"), yahoo("%5EGSPC", true)
        )),
        // ---------- قالبهای اضافه (پیشفرض فعال نیستند) ----------
        Group("eur", "یورو", "یورو", "euro", "تومان", 0, listOf(tgju("price_eur", true), tgju("price_eur", true, 2))),
        Group("gbp", "پوند", "پوند", "pound", "تومان", 0, listOf(tgju("price_gbp", true))),
        Group("aed", "درهم امارات", "درهم", "money", "تومان", 0, listOf(tgju("price_aed", true))),
        Group("try", "لیر ترکیه", "لیر", "money", "تومان", 0, listOf(tgju("price_try", true))),
        Group("geram18", "طلای ۱۸ عیار (گرم)", "طلا۱۸", "bar", "تومان", 0, listOf(tgju("geram18", true), tgju("geram18", true, 2))),
        Group("geram24", "طلای ۲۴ عیار (گرم)", "طلا۲۴", "bar", "تومان", 0, listOf(tgju("geram24", true))),
        Group("mesghal", "مثقال طلا", "مثقال", "bar", "تومان", 0, listOf(tgju("mesghal", true))),
        Group("sekee", "سکهی امامی", "سکه", "coin", "تومان", 0, listOf(tgju("sekee", true), tgju("sekee", true, 2))),
        Group("sekeb", "سکهی بهار آزادی", "بهار", "coin", "تومان", 0, listOf(tgju("sekeb", true))),
        Group("nim", "نیمسکه", "نیم", "coin", "تومان", 0, listOf(tgju("nim", true))),
        Group("rob", "ربعسکه", "ربع", "coin", "تومان", 0, listOf(tgju("rob", true))),
        Group("eth", "اتریوم", "ETH", "eth", "$", 0, listOf(tgju("crypto-ethereum", false), wallexTrade("ETHUSDT"))),
        Group("silver", "نقرهی اونس", "نقره", "silver", "$", 2, listOf(tgju("silver", false)))
    )

    fun defaultAssets(): MutableList<Asset> = GROUPS.take(6).map { it.toAsset() }.toMutableList()
}
