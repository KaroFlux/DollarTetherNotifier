package ir.pricebar.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * گرفتن قیمتها از منابع رایگان و بدون کلید:
 *  - tgju      → دلار، تتر (پشتیبان)، بیتکوین، طلای اونس، نفت برنت
 *  - والکس     → تتر (قیمت آخرین معامله)
 *  - Yahoo     → شاخص S&P 500
 * اگر یک منبع خراب باشد، بقیه کار میکنند و قیمت قبلی آن مورد با علامت «قطع» میماند.
 */
object PriceFetcher {

    private const val TGJU = "https://call1.tgju.org/ajax.json"
    private const val WALLEX_USDT = "https://api.wallex.ir/v1/trades?symbol=USDTTMN"
    private const val WALLEX_BTC = "https://api.wallex.ir/v1/trades?symbol=BTCUSDT"
    private const val YAHOO_SPX =
        "https://query1.finance.yahoo.com/v8/finance/chart/%5EGSPC?interval=1d&range=1d"

    /** ترتیب و مشخصات مواردی که نمایش داده میشوند */
    val TEMPLATE = listOf(
        Quote("usd", "دلار", "💵", null, "تومان", null),
        Quote("usdt", "تتر", "🪙", null, "تومان", null),
        Quote("btc", "بیتکوین", "₿", null, "$", null),
        Quote("gold", "طلای اونس", "🥇", null, "$", null),
        Quote("brent", "نفت برنت", "🛢", null, "$", null),
        Quote("spx", "S&P 500", "📈", null, "", null)
    )

    /** همهی قیمتها را میگیرد. previous = آخرین قیمتهای ذخیرهشده */
    fun fetchAll(previous: List<Quote>): List<Quote> {
        val fresh = HashMap<String, Pair<Double, Double?>>() // key → (قیمت، درصد تغییر)

        // ---------- tgju ----------
        try {
            val cur = JSONObject(get(TGJU)).getJSONObject("current")
            tgju(cur, "price_dollar_rl")?.let { fresh["usd"] = Pair(it.first / 10.0, it.second) }
            tgju(cur, "crypto-tether-irr")?.let { fresh["usdt"] = Pair(it.first / 10.0, it.second) }
            tgju(cur, "crypto-bitcoin")?.let { fresh["btc"] = it }
            tgju(cur, "ons")?.let { fresh["gold"] = it }
            tgju(cur, "oil_brent")?.let { fresh["brent"] = it }
        } catch (e: Exception) { }

        // ---------- والکس: تتر دقیقتر (آخرین معامله) ----------
        try {
            val p = lastWallexPrice(WALLEX_USDT)
            // درصد تغییر را از tgju نگه میداریم چون والکس در این آدرس نمیدهد
            fresh["usdt"] = Pair(p, fresh["usdt"]?.second)
        } catch (e: Exception) { }

        // ---------- والکس: بیتکوین، فقط اگر tgju جواب نداد ----------
        if (!fresh.containsKey("btc")) {
            try { fresh["btc"] = Pair(lastWallexPrice(WALLEX_BTC), null) } catch (e: Exception) { }
        }

        // ---------- Yahoo: S&P 500 ----------
        try {
            val meta = JSONObject(get(YAHOO_SPX))
                .getJSONObject("chart").getJSONArray("result")
                .getJSONObject(0).getJSONObject("meta")
            val price = meta.getDouble("regularMarketPrice")
            val chg = if (meta.has("regularMarketChangePercent")) {
                meta.getDouble("regularMarketChangePercent")
            } else if (meta.has("chartPreviousClose")) {
                val prev = meta.getDouble("chartPreviousClose")
                if (prev > 0) (price - prev) / prev * 100 else null
            } else null
            fresh["spx"] = Pair(price, chg)
        } catch (e: Exception) { }

        // ---------- ترکیب با قیمتهای قبلی ----------
        val prevMap = previous.associateBy { it.key }
        return TEMPLATE.map { t ->
            val f = fresh[t.key]
            if (f != null) {
                t.copy(value = f.first, changePct = f.second, stale = false)
            } else {
                val old = prevMap[t.key]
                t.copy(value = old?.value, changePct = old?.changePct, stale = true)
            }
        }
    }

    /** آیا حداقل یک قیمت تازه گرفته شد */
    fun anyFresh(list: List<Quote>) = list.any { !it.stale && it.value != null }

    /** خواندن یک مورد از tgju: p = قیمت (ممکن است کاما داشته باشد)، dp = درصد، dt = جهت */
    private fun tgju(cur: JSONObject, key: String): Pair<Double, Double?>? {
        val o = cur.optJSONObject(key) ?: return null
        val p = o.optString("p").replace(",", "").trim().toDoubleOrNull() ?: return null
        if (p <= 0) return null
        val dp = o.optString("dp").replace(",", "").toDoubleOrNull()
        val chg = when {
            dp == null -> null
            o.optString("dt") == "low" -> -kotlin.math.abs(dp)
            else -> kotlin.math.abs(dp)
        }
        return Pair(p, chg)
    }

    private fun lastWallexPrice(url: String): Double {
        val trades = JSONObject(get(url)).getJSONObject("result").getJSONArray("latestTrades")
        val p = trades.getJSONObject(0).getString("price").toDouble()
        require(p > 0)
        return p
    }

    /** درخواست HTTP ساده. فشردهسازی gzip را خود اندروید انجام میدهد. */
    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) PriceBar/1.0")
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode !in 200..299) throw Exception("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
