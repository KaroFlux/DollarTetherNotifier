package ir.pricebar.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(10)

/** یک منبع (لینک API) برای گرفتن قیمت یک دارایی */
class Provider(
    var id: String,
    var name: String,
    var url: String,
    var path: String,              // مسیر فیلد قیمت در JSON، مثل current.price_dollar_rl.p
    var changePath: String = "",   // مسیر فیلد درصد تغییر (اختیاری)
    var factor: Double = 1.0,      // ضریب؛ مثلاً ریال به تومان = 0.1
    var enabled: Boolean = true,
    var status: String = STATUS_IDLE,
    var error: String = "",
    var lastValue: Double? = null,
    var checkedAt: Long = 0L
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("name", name); o.put("url", url); o.put("path", path)
        o.put("changePath", changePath); o.put("factor", factor); o.put("enabled", enabled)
        o.put("status", status); o.put("error", error); o.put("checkedAt", checkedAt)
        val lv = lastValue
        if (lv != null && lv.isFinite()) o.put("lastValue", lv)
        return o
    }

    companion object {
        const val STATUS_IDLE = "idle"      // تست نشده
        const val STATUS_ACTIVE = "active"  // در حال استفاده
        const val STATUS_OK = "ok"          // سالم، رزرو
        const val STATUS_FAILED = "failed"  // خراب / قطع

        fun fromJson(o: JSONObject): Provider {
            val f = o.optDouble("factor", 1.0)
            return Provider(
                id = o.optString("id").ifEmpty { newId() },
                name = o.optString("name"),
                url = o.optString("url"),
                path = o.optString("path"),
                changePath = o.optString("changePath"),
                factor = if (f.isFinite() && f != 0.0) f else 1.0,
                enabled = o.optBoolean("enabled", true),
                status = o.optString("status", STATUS_IDLE),
                error = o.optString("error"),
                lastValue = if (o.has("lastValue")) o.optDouble("lastValue") else null,
                checkedAt = o.optLong("checkedAt", 0L)
            )
        }
    }
}

/** یک دارایی (دلار، تتر، طلا، …) با لیست منابع به ترتیب اولویت */
class Asset(
    var id: String,
    var name: String,
    var short: String,         // برچسب کوتاه برای حالت جمعشده و صفحهی قفل
    var icon: String,          // کلید آیکون در Icons
    var unit: String,
    var decimals: Int = 0,
    var showInNotif: Boolean = true,
    val providers: MutableList<Provider> = mutableListOf()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("name", name); o.put("short", short); o.put("icon", icon)
        o.put("unit", unit); o.put("decimals", decimals); o.put("showInNotif", showInNotif)
        val arr = JSONArray()
        for (p in providers) arr.put(p.toJson())
        o.put("providers", arr)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): Asset {
            val a = Asset(
                id = o.optString("id").ifEmpty { newId() },
                name = o.optString("name"),
                short = o.optString("short"),
                icon = o.optString("icon", "money"),
                unit = o.optString("unit"),
                decimals = o.optInt("decimals", 0).coerceIn(0, 8),
                showInNotif = o.optBoolean("showInNotif", true)
            )
            val arr = o.optJSONArray("providers")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val po = arr.optJSONObject(i) ?: continue
                    a.providers.add(Provider.fromJson(po))
                }
            }
            return a
        }
    }
}
