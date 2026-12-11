package ir.pricebar.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

/**
 * گرفتن قیمتها با سیستم Failover:
 * برای هر دارایی، منابع از بالا به پایین امتحان میشوند و اولین منبع سالم استفاده میشود.
 */
object PriceFetcher {

    class Result(val value: Double, val change: Double?)

    /** همهی داراییها را بهروز میکند و وضعیت منابع را ذخیره میکند */
    fun fetchAll(ctx: Context): List<Quote> {
        val assets = AssetStore.load(ctx)
        val prev = Prefs(ctx).cachedQuotes.associateBy { it.key }
        val cache = HashMap<String, Any>()   // هر آدرس در هر دور فقط یک بار دانلود میشود
        val now = System.currentTimeMillis()
        val out = ArrayList<Quote>()

        for (a in assets) {
            var got: Result? = null
            for (p in a.providers) {
                if (!p.enabled) continue
                if (got != null) {
                    if (p.status == Provider.STATUS_ACTIVE) p.status = Provider.STATUS_OK
                    continue
                }
                try {
                    val r = fetchProvider(p, cache)
                    got = r
                    p.status = Provider.STATUS_ACTIVE
                    p.error = ""
                    p.lastValue = r.value
                } catch (e: Exception) {
                    p.status = Provider.STATUS_FAILED
                    p.error = shortError(e)
                }
                p.checkedAt = now
            }
            val g = got
            val old = prev[a.id]
            out.add(
                Quote(
                    key = a.id, label = a.name, emoji = Icons.glyph(a.icon),
                    value = g?.value ?: old?.value, unit = a.unit,
                    changePct = if (g != null) g.change else old?.changePct,
                    stale = g == null, decimals = a.decimals,
                    inNotif = a.showInNotif, short = a.short
                )
            )
        }
        AssetStore.saveStatuses(ctx, assets)
        return out
    }

    /** یک منبع را امتحان میکند؛ در صورت خطا Exception با پیام کوتاه فارسی میدهد */
    fun fetchProvider(p: Provider, cache: MutableMap<String, Any>?): Result {
        val cached = cache?.get(p.url)
        if (cached is Exception) throw cached
        val root: Any = cached ?: try {
            JsonPath.parseRoot(httpGet(p.url)).also { cache?.put(p.url, it) }
        } catch (e: Exception) {
            cache?.put(p.url, e)
            throw e
        }
        val raw = JsonPath.resolve(root, p.path).value
        val num = JsonPath.toNumber(raw) ?: throw PathException("مقدار عدد نیست")
        val value = num * p.factor
        if (!value.isFinite() || value <= 0.0) throw PathException("عدد نامعتبر")

        var chg: Double? = null
        if (p.changePath.isNotBlank()) {
            try {
                val h = JsonPath.resolve(root, p.changePath)
                var c = JsonPath.toNumber(h.value)
                val parent = h.parent
                // tgju درصد را بدون علامت میدهد و جهت را در فیلد dt مینویسد
                if (c != null && parent is JSONObject && parent.optString("dt") == "low") c = -abs(c)
                chg = c
            } catch (e: Exception) {
                chg = null
            }
        }
        return Result(value, chg)
    }

    /** ترکیب قیمتهای ذخیرهشده با تنظیمات فعلی داراییها (ترتیب، نام، آیکون) */
    fun merge(ctx: Context, quotes: List<Quote>): List<Quote> {
        val m = quotes.associateBy { it.key }
        return AssetStore.load(ctx).map { a ->
            val q = m[a.id]
            Quote(
                key = a.id, label = a.name, emoji = Icons.glyph(a.icon),
                value = q?.value, unit = a.unit, changePct = q?.changePct,
                stale = q?.stale ?: false, decimals = a.decimals,
                inNotif = a.showInNotif, short = a.short
            )
        }
    }

    fun anyFresh(list: List<Quote>) = list.any { !it.stale && it.value != null }

    fun shortError(e: Exception): String = when (e) {
        is java.net.SocketTimeoutException -> "تایماوت"
        is java.net.UnknownHostException -> "دامنه پیدا نشد / اینترنت قطع"
        is javax.net.ssl.SSLException -> "خطای SSL"
        is java.net.ConnectException -> "اتصال برقرار نشد"
        is PathException -> e.message ?: "مسیر نامعتبر"
        is org.json.JSONException -> "JSON نامعتبر"
        is java.io.IOException -> {
            val m = e.message ?: ""
            if (m.startsWith("HTTP")) m else "خطای شبکه"
        }
        else -> e.javaClass.simpleName
    }

    /** درخواست HTTP ساده. فشردهسازی gzip را خود اندروید انجام میدهد. */
    fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) PriceBar/3.0")
            c.setRequestProperty("Accept", "application/json, text/plain, */*")
            val code = c.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
