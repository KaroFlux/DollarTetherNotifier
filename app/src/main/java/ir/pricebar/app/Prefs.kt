package ir.pricebar.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** یک قیمت آمادهی نمایش */
data class Quote(
    val key: String,
    val label: String,
    val emoji: String,
    val value: Double?,          // null یعنی هنوز قیمتی گرفته نشده
    val unit: String,
    val changePct: Double?,      // درصد تغییر روزانه
    val stale: Boolean = false,  // true یعنی همهی منابع این دارایی خطا دادند
    val decimals: Int = 0,
    val inNotif: Boolean = true,
    val short: String = ""
)

/** تنظیمات و حافظهی کوچک اپ */
class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext
        .getSharedPreferences("pricebar", Context.MODE_PRIVATE)

    /** فاصلهی بهروزرسانی به دقیقه (پیشفرض ۳۰) */
    var intervalMin: Int
        get() = sp.getInt("interval", 30)
        set(v) = sp.edit().putInt("interval", v).apply()

    /** شمارهی تم نوتیفیکیشن */
    var themeIndex: Int
        get() = sp.getInt("theme", 0)
        set(v) = sp.edit().putInt("theme", v).apply()

    /** آیا سرویس باید روشن باشد */
    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** زمان آخرین بهروزرسانی موفق */
    var lastUpdate: Long
        get() = sp.getLong("last_update", 0L)
        set(v) = sp.edit().putLong("last_update", v).apply()

    /** آخرین قیمتها، تا اگر اینترنت قطع شد همانها نمایش داده شوند */
    var cachedQuotes: List<Quote>
        get() = decode(sp.getString("quotes", null))
        set(v) = sp.edit().putString("quotes", encode(v)).apply()

    private fun encode(list: List<Quote>): String {
        val arr = JSONArray()
        for (q in list) {
            val o = JSONObject()
            o.put("key", q.key); o.put("label", q.label); o.put("emoji", q.emoji)
            o.put("unit", q.unit); o.put("stale", q.stale); o.put("dec", q.decimals)
            o.put("notif", q.inNotif); o.put("short", q.short)
            val v = q.value
            if (v != null && v.isFinite()) o.put("value", v)
            val c = q.changePct
            if (c != null && c.isFinite()) o.put("chg", c)
            arr.put(o)
        }
        return arr.toString()
    }

    private fun decode(s: String?): List<Quote> {
        if (s.isNullOrEmpty()) return emptyList()
        return try {
            val arr = JSONArray(s)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Quote(
                    key = o.getString("key"),
                    label = o.optString("label"),
                    emoji = o.optString("emoji"),
                    value = if (o.has("value")) o.getDouble("value") else null,
                    unit = o.optString("unit"),
                    changePct = if (o.has("chg")) o.getDouble("chg") else null,
                    stale = o.optBoolean("stale", false),
                    decimals = o.optInt("dec", 0),
                    inNotif = o.optBoolean("notif", true),
                    short = o.optString("short")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        /** گزینههای فاصلهی بهروزرسانی (دقیقه) */
        val INTERVALS = intArrayOf(5, 10, 15, 30, 60, 120)
    }
}
