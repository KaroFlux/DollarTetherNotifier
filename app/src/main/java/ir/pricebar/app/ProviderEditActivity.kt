package ir.pricebar.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** ساخت یا ویرایش یک منبع (لینک API) */
class ProviderEditActivity : Activity() {
    private lateinit var assetId: String
    private var providerId: String? = null
    private lateinit var name: EditText
    private lateinit var url: EditText
    private lateinit var path: EditText
    private lateinit var changePath: EditText
    private lateinit var factor: EditText
    private lateinit var result: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        assetId = intent.getStringExtra("asset") ?: run { finish(); return }
        providerId = intent.getStringExtra("provider")
        val asset = AssetStore.load(this).firstOrNull { it.id == assetId } ?: run { finish(); return }
        val p = asset.providers.firstOrNull { it.id == providerId }

        val root: LinearLayout = Ui.screen(this)
        root.addView(Ui.text(this, (if (p == null) "➕ منبع جدید" else "✏ ویرایش منبع") + " • " + asset.name, 20f, bold = true))

        root.addView(Ui.label(this, "نام منبع"))
        name = Ui.edit(this, "مثلاً: tgju یا صرافی فلان", p?.name ?: "")
        root.addView(name)

        root.addView(Ui.label(this, "آدرس API (باید JSON برگرداند)"))
        url = Ui.edit(this, "https://…", p?.url ?: "https://", ltr = true)
        root.addView(url)

        root.addView(Ui.label(this, "مسیر فیلد قیمت (JSON Path)"))
        path = Ui.edit(this, "مثلاً current.price_dollar_rl.p", p?.path ?: "", ltr = true)
        root.addView(path)
        root.addView(Ui.button(this, "🔍 باز کردن JSON و انتخاب فیلد قیمت") { openReader(REQ_PRICE, path) })

        root.addView(Ui.label(this, "مسیر درصد تغییر روزانه (اختیاری)"))
        changePath = Ui.edit(this, "خالی بگذارید اگر ندارد", p?.changePath ?: "", ltr = true)
        root.addView(changePath)
        root.addView(Ui.button(this, "🔍 انتخاب فیلد درصد تغییر از JSON") { openReader(REQ_CHANGE, changePath) })

        root.addView(Ui.label(this, "ضریب (قیمت × ضریب). برای تبدیل ریال به تومان: 0.1"))
        factor = Ui.edit(this, "1", fmtFactor(p?.factor ?: 1.0), number = true)
        root.addView(factor)

        result = Ui.text(this, "", 14f)
        root.addView(Ui.button(this, "🧪 تست این منبع") { test() })
        root.addView(result)
        root.addView(Ui.button(this, "💾 ذخیره") { save() })
    }

    private fun fmtFactor(f: Double): String =
        if (f == Math.floor(f)) f.toLong().toString() else f.toString()

    private fun factorValue(): Double {
        val f = factor.text.toString().trim().toDoubleOrNull() ?: 1.0
        return if (f.isFinite() && f != 0.0) f else 1.0
    }

    private fun urlValue() = url.text.toString().trim()

    private fun openReader(req: Int, field: EditText) {
        val u = urlValue()
        if (!u.startsWith("http://") && !u.startsWith("https://") || u.length < 12) {
            url.error = "آدرس معتبر وارد کنید"; return
        }
        val i = Intent(this, JsonReaderActivity::class.java)
            .putExtra("url", u)
            .putExtra("path", field.text.toString().trim())
            .putExtra("factor", factorValue())
        startActivityForResult(i, req)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        val picked = data.getStringExtra("path") ?: return
        when (requestCode) {
            REQ_PRICE -> path.setText(picked)
            REQ_CHANGE -> changePath.setText(picked)
        }
    }

    private fun draft() = Provider(
        id = providerId ?: newId(),
        name = name.text.toString().trim().ifEmpty { "منبع دلخواه" },
        url = urlValue(),
        path = path.text.toString().trim(),
        changePath = changePath.text.toString().trim(),
        factor = factorValue()
    )

    private fun test() {
        val p = draft()
        if (p.path.isEmpty()) { path.error = "مسیر قیمت لازم است"; return }
        result.setTextColor(Ui.MUTED)
        result.text = "در حال تست…"
        Thread {
            val out: Pair<Boolean, String> = try {
                val r = PriceFetcher.fetchProvider(p, null)
                val chg = r.change?.let { "   تغییر: " + String.format(java.util.Locale.US, "%.2f%%", it) } ?: ""
                Pair(true, "✅ سالم • قیمت: \u200E" + NotificationHelper.format(r.value, 2) + chg)
            } catch (e: Exception) {
                Pair(false, "❌ خطا: " + PriceFetcher.shortError(e))
            }
            runOnUiThread {
                result.setTextColor(if (out.first) Ui.GREEN else Ui.RED)
                result.text = out.second
            }
        }.start()
    }

    private fun save() {
        val d = draft()
        if (!d.url.startsWith("http")) { url.error = "آدرس لازم است"; return }
        if (d.path.isEmpty()) { path.error = "مسیر قیمت لازم است"; return }
        val list = AssetStore.load(this)
        val a = list.firstOrNull { it.id == assetId } ?: run { finish(); return }
        val old = a.providers.firstOrNull { it.id == providerId }
        if (old != null) {
            old.name = d.name; old.url = d.url; old.path = d.path
            old.changePath = d.changePath; old.factor = d.factor
            old.status = Provider.STATUS_IDLE; old.error = ""
        } else {
            a.providers.add(d)
        }
        AssetStore.save(this, list)
        Ui.toast(this, "ذخیره شد")
        PriceService.refreshAsync(applicationContext)
        finish()
    }

    companion object {
        private const val REQ_PRICE = 1
        private const val REQ_CHANGE = 2
    }
}
