package ir.pricebar.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** ذخیرهی داراییها و منابع در حافظهی گوشی */
object AssetStore {
    private const val KEY = "assets_v3"
    private val lock = Any()

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("pricebar", Context.MODE_PRIVATE)

    fun load(ctx: Context): MutableList<Asset> {
        synchronized(lock) {
            val s = sp(ctx).getString(KEY, null)
            if (s.isNullOrEmpty()) {
                val d = Catalog.defaultAssets()
                saveRaw(ctx, d)
                return d
            }
            return try {
                parse(JSONArray(s))
            } catch (e: Exception) {
                Catalog.defaultAssets()
            }
        }
    }

    fun save(ctx: Context, list: List<Asset>) {
        synchronized(lock) { saveRaw(ctx, list) }
    }

    private fun saveRaw(ctx: Context, list: List<Asset>) {
        val arr = JSONArray()
        for (a in list) arr.put(a.toJson())
        sp(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    private fun parse(arr: JSONArray): MutableList<Asset> {
        val out = ArrayList<Asset>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(Asset.fromJson(o))
        }
        return out
    }

    /** فقط وضعیت منابع را بهروز میکند تا تغییرات همزمان کاربر از بین نرود */
    fun saveStatuses(ctx: Context, fetched: List<Asset>) {
        synchronized(lock) {
            val byId = HashMap<String, Provider>()
            for (a in fetched) for (p in a.providers) byId[p.id] = p
            val current = load(ctx)
            for (a in current) for (p in a.providers) {
                val f = byId[p.id] ?: continue
                p.status = f.status
                p.error = f.error
                p.lastValue = f.lastValue
                p.checkedAt = f.checkedAt
            }
            saveRaw(ctx, current)
        }
    }

    fun resetToDefaults(ctx: Context) = save(ctx, Catalog.defaultAssets())

    // ---------- پشتیبانگیری و بازیابی ----------

    fun exportJson(ctx: Context): String {
        val prefs = Prefs(ctx)
        val arr = JSONArray()
        for (a in load(ctx)) {
            val o = a.toJson()
            val ps = o.optJSONArray("providers")
            if (ps != null) for (i in 0 until ps.length()) {
                val p = ps.getJSONObject(i)
                p.remove("status"); p.remove("error"); p.remove("lastValue"); p.remove("checkedAt")
            }
            arr.put(o)
        }
        val root = JSONObject()
        root.put("app", "PriceBar")
        root.put("version", 3)
        root.put("interval", prefs.intervalMin)
        root.put("theme", prefs.themeIndex)
        root.put("assets", arr)
        return root.toString(2)
    }

    /** true اگر بازیابی موفق بود */
    fun importJson(ctx: Context, text: String): Boolean {
        return try {
            val root = JSONObject(text.trim())
            val list = parse(root.getJSONArray("assets"))
            if (list.isEmpty()) return false
            save(ctx, list)
            val prefs = Prefs(ctx)
            val iv = root.optInt("interval", prefs.intervalMin)
            if (iv in Prefs.INTERVALS) prefs.intervalMin = iv
            prefs.themeIndex = root.optInt("theme", prefs.themeIndex)
            true
        } catch (e: Exception) {
            false
        }
    }
}
