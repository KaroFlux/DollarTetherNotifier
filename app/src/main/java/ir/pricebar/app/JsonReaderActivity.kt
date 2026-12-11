package ir.pricebar.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON Reader: پاسخ API را میگیرد (تست سلامت)، بهصورت درختی و رنگی نشان میدهد
 * و با زدن روی هر مقدار، مسیرش را انتخاب میکند.
 */
class JsonReaderActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var pretty: TextView
    private lateinit var prettyBox: ScrollView
    private lateinit var preview: TextView
    private lateinit var saveBtn: Button
    private var root: JsonNode? = null
    private var rawRoot: Any? = null
    private var rows: List<JsonNode> = emptyList()
    private var query = ""
    private var selected: JsonNode? = null
    private var factor = 1.0
    private val rowAdapter = RowAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val url = intent.getStringExtra("url") ?: run { finish(); return }
        val wanted = intent.getStringExtra("path") ?: ""
        factor = intent.getDoubleExtra("factor", 1.0)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(Ui.px(this@JsonReaderActivity, 12), Ui.px(this@JsonReaderActivity, 14),
                Ui.px(this@JsonReaderActivity, 12), Ui.px(this@JsonReaderActivity, 10))
        }
        page.addView(Ui.text(this, "🧾 JSON Reader", 19f, bold = true))
        page.addView(Ui.mono(this, url, Ui.MUTED, 11f, 2))
        status = Ui.text(this, "در حال دریافت…", 13f, Ui.YELLOW)
        page.addView(status)

        search = Ui.edit(this, "🔎 جستجو در کلید یا مقدار (مثلاً dollar)", "", ltr = true)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim() ?: ""
                refreshRows()
            }
        })
        page.addView(search)

        val modes = Ui.row(this)
        modes.addView(Ui.chip(this, "🌳 درختی") { showTree(true) })
        modes.addView(Ui.chip(this, "📄 متن مرتبشده") { showTree(false) })
        modes.addView(Ui.chip(this, "↻ دوباره") { load(url, wanted) })
        page.addView(modes)

        list = ListView(this).apply {
            adapter = rowAdapter
            divider = null
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = Ui.px(this@JsonReaderActivity, 6) }
            setOnItemClickListener { _, _, pos, _ -> onRow(pos) }
        }
        page.addView(list)

        pretty = TextView(this).apply {
            typeface = Typeface.MONOSPACE; textSize = 11f; setTextColor(Color.WHITE)
            textDirection = View.TEXT_DIRECTION_LTR; gravity = Gravity.LEFT
            setTextIsSelectable(true)
        }
        prettyBox = ScrollView(this).apply {
            addView(pretty)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        page.addView(prettyBox)

        val bar = Ui.card(this)
        preview = Ui.text(this, "روی یک مقدار بزنید تا مسیرش انتخاب شود.", 13f, Ui.MUTED)
        bar.addView(preview)
        saveBtn = Ui.button(this, "✓ ذخیرهی این مسیر") { done() }
        saveBtn.isEnabled = false
        saveBtn.alpha = 0.4f
        bar.addView(saveBtn)
        page.addView(bar)

        setContentView(page)
        load(url, wanted)
    }

    private fun load(url: String, wanted: String) {
        status.setTextColor(Ui.YELLOW)
        status.text = "در حال دریافت…"
        Thread {
            val t0 = System.currentTimeMillis()
            try {
                val text = PriceFetcher.httpGet(url)
                val r = JsonPath.parseRoot(text)
                val ms = System.currentTimeMillis() - t0
                val kb = maxOf(1, text.length / 1024)
                runOnUiThread { onLoaded(r, "✅ API سالم است • \u200E${kb}KB • ${ms}ms", wanted) }
            } catch (e: Exception) {
                runOnUiThread {
                    status.setTextColor(Ui.RED)
                    status.text = "❌ API جواب درست نداد: " + PriceFetcher.shortError(e)
                }
            }
        }.start()
    }

    private fun onLoaded(r: Any, msg: String, wanted: String) {
        rawRoot = r
        pretty.text = ""
        val rn = JsonNode("", "", r, 0)
        root = rn
        status.setTextColor(Ui.GREEN)
        status.text = msg
        val top = rn.children()
        if (top.size <= 3) for (c in top) if (c.isContainer) c.expanded = true
        selected = null
        if (wanted.isNotEmpty()) reveal(rn, wanted)
        refreshRows()
        val s = selected
        if (s != null) {
            val i = rows.indexOf(s)
            if (i >= 0) list.setSelection(maxOf(0, i - 3))
            showPreview(s)
        }
    }

    /** مسیر قبلی را باز میکند و همان فیلد را انتخاب میکند */
    private fun reveal(rn: JsonNode, path: String) {
        try {
            var cur = rn
            for (seg in JsonPath.parse(path)) {
                val want = when (seg) {
                    is JsonPath.Seg.Key -> seg.k
                    is JsonPath.Seg.Index -> "[${seg.i}]"
                }
                cur.expanded = true
                cur = cur.children().firstOrNull { it.key == want } ?: return
            }
            if (!cur.isContainer) selected = cur
        } catch (e: Exception) {
            selected = null
        }
    }

    private fun refreshRows() {
        val rn = root ?: return
        rows = if (query.length >= 2) JsonTree.search(rn, query) else JsonTree.visible(rn)
        rowAdapter.notifyDataSetChanged()
    }

    private fun onRow(pos: Int) {
        val n = rows.getOrNull(pos) ?: return
        if (n.isContainer) {
            n.expanded = !n.expanded
            refreshRows()
        } else {
            selected = n
            showPreview(n)
            rowAdapter.notifyDataSetChanged()
        }
    }

    private fun showPreview(n: JsonNode) {
        val num = JsonPath.toNumber(n.value)
        val sb = StringBuilder()
        sb.append("مسیر:  \u200E").append(n.path).append("\n")
        sb.append("مقدار انتخابشده:  \u200E").append(JsonTree.raw(n.value))
        if (num != null) {
            if (factor != 1.0) {
                sb.append("\nبا ضریب \u200E").append(factor).append(":  \u200E")
                    .append(NotificationHelper.format(num * factor, 2))
            }
            sb.append("\nذخیره شود؟")
        } else {
            sb.append("\n⚠ این مقدار عدد نیست؛ برای قیمت مناسب نیست.")
        }
        preview.setTextColor(Color.WHITE)
        preview.text = sb.toString()
        saveBtn.isEnabled = true
        saveBtn.alpha = 1f
    }

    private fun done() {
        val n = selected ?: return
        setResult(RESULT_OK, Intent().putExtra("path", n.path))
        finish()
    }

    private fun showTree(tree: Boolean) {
        list.visibility = if (tree) View.VISIBLE else View.GONE
        prettyBox.visibility = if (tree) View.GONE else View.VISIBLE
        if (tree || pretty.text.isNotEmpty()) return
        val r = rawRoot ?: return
        pretty.text = "در حال آمادهسازی…"
        Thread {
            val s = try {
                when (r) {
                    is JSONObject -> r.toString(2)
                    is JSONArray -> r.toString(2)
                    else -> r.toString()
                }
            } catch (e: Exception) { "" }
            val cut = if (s.length > 150_000) s.substring(0, 150_000) + "\n… (بقیه کوتاه شد؛ از نمای درختی استفاده کنید)" else s
            runOnUiThread { pretty.text = cut }
        }.start()
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount(): Int = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val ctx = this@JsonReaderActivity
            val tv = (convertView as? TextView) ?: TextView(ctx).apply {
                typeface = Typeface.MONOSPACE
                textSize = 12.5f
                textDirection = View.TEXT_DIRECTION_LTR
                gravity = Gravity.LEFT
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            }
            val n = rows[position]
            val searching = query.length >= 2
            val indent = if (searching) 0 else (n.depth - 1).coerceAtLeast(0)
            tv.setPadding(Ui.px(ctx, 8) + indent * Ui.px(ctx, 14), Ui.px(ctx, 7), Ui.px(ctx, 8), Ui.px(ctx, 7))
            tv.text = JsonTree.rowText(n, searching)
            tv.setBackgroundColor(if (n === selected) Color.parseColor("#2E3B44") else Color.TRANSPARENT)
            return tv
        }
    }
}
