package ir.pricebar.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

/** مدیریت منابع و ارزها: انتخاب دارایی از منوی کشویی و مدیریت منابع اولویتبندیشدهی آن */
class ProvidersActivity : Activity() {
    private lateinit var root: LinearLayout
    private var assets: MutableList<Asset> = mutableListOf()
    private var selectedId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = Ui.screen(this)
        selectedId = intent.getStringExtra("asset")
    }

    override fun onResume() { super.onResume(); reload(); render() }

    private fun reload() {
        assets = AssetStore.load(this)
        if (assets.none { it.id == selectedId }) selectedId = assets.firstOrNull()?.id
    }

    private fun save() = AssetStore.save(this, assets)
    private fun current(): Asset? = assets.firstOrNull { it.id == selectedId }

    private fun render() {
        root.removeAllViews()
        root.addView(Ui.text(this, "🧩 مدیریت منابع و ارزها", 21f, bold = true))

        // ---------- منوی کشویی داراییها ----------
        val pick = Ui.card(this)
        pick.addView(Ui.label(this, "دارایی"))
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            assets.map { Icons.glyph(it.icon) + "  " + it.name + if (it.showInNotif) "" else "  (مخفی)" }
        )
        val idx = assets.indexOfFirst { it.id == selectedId }
        if (idx >= 0) spinner.setSelection(idx, false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val a = assets.getOrNull(pos) ?: return
                if (a.id != selectedId) { selectedId = a.id; root.post { render() } }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        pick.addView(spinner)

        val a = current()
        val tools = Ui.row(this)
        tools.addView(Ui.chip(this, "➕ دارایی") { addAsset() })
        if (a != null) {
            tools.addView(Ui.chip(this, "✏") { AssetDialog.show(this, a) { save(); render() } })
            tools.addView(Ui.chip(this, "▲") { moveAsset(a, -1) })
            tools.addView(Ui.chip(this, "▼") { moveAsset(a, 1) })
            tools.addView(Ui.chip(this, "🗑") {
                Ui.confirm(this, "دارایی «${a.name}» و همهی منابعش حذف شود؟") {
                    assets.remove(a); selectedId = null; save(); reload(); render()
                }
            })
        }
        pick.addView(tools)
        root.addView(pick)

        if (a == null) {
            root.addView(Ui.text(this, "هیچ دارایی وجود ندارد. با «➕ دارایی» یکی بسازید.", 14f, Ui.MUTED))
            return
        }

        // ---------- منابع ----------
        root.addView(Ui.header(this, "منابع «${a.name}» به ترتیب اولویت"))
        root.addView(Ui.text(this, "اول منبع بالایی امتحان میشود؛ اگر خطا داد، خودکار سراغ بعدی میرود.", 13f, Ui.MUTED))
        if (a.providers.isEmpty()) root.addView(Ui.text(this, "هنوز منبعی اضافه نشده.", 14f, Ui.YELLOW))
        a.providers.forEachIndexed { i, p -> root.addView(providerCard(a, i, p)) }

        root.addView(Ui.button(this, "➕ منبع جدید (لینک دلخواه)") { editProvider(a, null) })
        root.addView(Ui.button(this, "📚 افزودن از منابع آماده") { addBuiltin(a) })
        root.addView(Ui.button(this, "🩺 تست سلامت همهی منابع این دارایی") { testAll(a) })
    }

    private fun providerCard(a: Asset, i: Int, p: Provider): View {
        val c = Ui.card(this)
        val top = Ui.row(this)
        top.addView(Ui.text(this, "${i + 1}. " + p.name.ifEmpty { "بینام" }, 15f, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        top.addView(statusBadge(p))
        c.addView(top)
        c.addView(Ui.mono(this, p.url, Ui.MUTED, 11f, 1))
        val lv = p.lastValue
        val valTxt = if (lv != null && lv.isFinite()) "   →  " + NotificationHelper.format(lv, a.decimals) else ""
        c.addView(Ui.mono(this, p.path + valTxt, Ui.ACCENT, 12f, 2))
        if (p.status == Provider.STATUS_FAILED && p.error.isNotEmpty()) {
            c.addView(Ui.text(this, "دلیل: " + p.error, 13f, Ui.RED))
        }
        if (p.checkedAt > 0) {
            val t = SimpleDateFormat("HH:mm", Locale.US).format(Date(p.checkedAt))
            c.addView(Ui.text(this, "آخرین بررسی: \u200E$t", 11f, Ui.MUTED))
        }
        val btns = Ui.row(this)
        btns.addView(Ui.chip(this, "▲") { moveProvider(a, i, -1) })
        btns.addView(Ui.chip(this, "▼") { moveProvider(a, i, 1) })
        btns.addView(Ui.chip(this, "✏ ویرایش") { editProvider(a, p) })
        btns.addView(Ui.chip(this, if (p.enabled) "⏸" else "▶") {
            p.enabled = !p.enabled; p.status = Provider.STATUS_IDLE; save(); render()
        })
        btns.addView(Ui.chip(this, "🗑") {
            Ui.confirm(this, "منبع «${p.name}» حذف شود؟") { a.providers.remove(p); save(); render() }
        })
        c.addView(btns)
        return c
    }

    private fun statusBadge(p: Provider): View = when {
        !p.enabled -> Ui.badge(this, "⏸ غیرفعال", Ui.MUTED)
        p.status == Provider.STATUS_ACTIVE -> Ui.badge(this, "● در حال استفاده", Ui.GREEN)
        p.status == Provider.STATUS_OK -> Ui.badge(this, "● سالم (رزرو)", Ui.TEAL)
        p.status == Provider.STATUS_FAILED -> Ui.badge(this, "● خراب / قطع", Ui.RED)
        else -> Ui.badge(this, "○ تستنشده", Ui.MUTED)
    }

    private fun moveProvider(a: Asset, i: Int, d: Int) {
        val j = i + d
        if (j < 0 || j >= a.providers.size) return
        Collections.swap(a.providers, i, j); save(); render()
    }

    private fun moveAsset(a: Asset, d: Int) {
        val i = assets.indexOf(a); val j = i + d
        if (i < 0 || j < 0 || j >= assets.size) return
        Collections.swap(assets, i, j); save(); render(); refreshNotif()
    }

    private fun editProvider(a: Asset, p: Provider?) {
        val i = Intent(this, ProviderEditActivity::class.java).putExtra("asset", a.id)
        if (p != null) i.putExtra("provider", p.id)
        startActivity(i)
    }

    private fun addAsset() {
        val have = assets.map { it.id }.toSet()
        val tpls = Catalog.GROUPS.filter { it.id !in have }
        val items = arrayOf("✏ دارایی دلخواه (خالی)") +
            tpls.map { Icons.glyph(it.icon) + "  " + it.name + "  (با منابع آماده)" }
        AlertDialog.Builder(this).setTitle("دارایی جدید").setItems(items) { _, w ->
            if (w == 0) {
                AssetDialog.show(this, null) { na ->
                    assets.add(na); selectedId = na.id; save(); render(); refreshNotif()
                }
            } else {
                val na = tpls[w - 1].toAsset()
                assets.add(na); selectedId = na.id; save(); render(); refreshNotif()
            }
        }.show()
    }

    private fun addBuiltin(a: Asset) {
        val own = Catalog.GROUPS.firstOrNull { it.id == a.id }
        val entries = ArrayList<Pair<String, Catalog.Entry>>()
        own?.providers?.forEach { entries.add(Pair("★ " + it.name, it)) }
        for (g in Catalog.GROUPS) {
            if (g === own) continue
            for (e in g.providers) entries.add(Pair(g.name + " • " + e.name, e))
        }
        AlertDialog.Builder(this).setTitle("منابع آماده (★ = مخصوص همین دارایی)")
            .setItems(entries.map { it.first }.toTypedArray()) { _, w ->
                a.providers.add(entries[w].second.toProvider())
                save(); render(); Ui.toast(this, "به آخر لیست اضافه شد")
            }.show()
    }

    private class TestOut(val id: String, val r: PriceFetcher.Result?, val err: String?)

    private fun testAll(a: Asset) {
        Ui.toast(this, "در حال تست ${a.providers.size} منبع…")
        val assetId = a.id
        val snapshot = a.providers.toList()
        Thread {
            val cache = HashMap<String, Any>()
            val res = snapshot.map { p ->
                try { TestOut(p.id, PriceFetcher.fetchProvider(p, cache), null) }
                catch (e: Exception) { TestOut(p.id, null, PriceFetcher.shortError(e)) }
            }
            runOnUiThread { applyTest(assetId, res) }
        }.start()
    }

    private fun applyTest(assetId: String, res: List<TestOut>) {
        reload()
        val cur = assets.firstOrNull { it.id == assetId } ?: return
        val now = System.currentTimeMillis()
        var activeSet = false
        for (p in cur.providers) {
            val t = res.firstOrNull { it.id == p.id } ?: continue
            p.checkedAt = now
            val r = t.r
            if (r != null) {
                p.lastValue = r.value; p.error = ""
                p.status = if (p.enabled && !activeSet) { activeSet = true; Provider.STATUS_ACTIVE } else Provider.STATUS_OK
            } else {
                p.status = Provider.STATUS_FAILED; p.error = t.err ?: ""
            }
        }
        save(); render()
        val ok = res.count { it.r != null }
        Ui.toast(this, "سالم: $ok از ${res.size}")
        refreshNotif()
    }

    private fun refreshNotif() {
        PriceService.refreshAsync(applicationContext)
    }
}
