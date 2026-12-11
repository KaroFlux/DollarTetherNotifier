package ir.pricebar.app

import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import org.json.JSONArray
import org.json.JSONObject

/** یک گره در نمای درختی JSON (فرزندها فقط وقتی لازم شوند ساخته میشوند) */
class JsonNode(val key: String, val path: String, val value: Any?, val depth: Int) {
    var expanded = false
    private var kids: List<JsonNode>? = null

    val isContainer: Boolean get() = value is JSONObject || value is JSONArray

    fun size(): Int {
        val v = value
        return when (v) {
            is JSONObject -> v.length()
            is JSONArray -> v.length()
            else -> 0
        }
    }

    fun children(): List<JsonNode> {
        val ready = kids
        if (ready != null) return ready
        val out = ArrayList<JsonNode>()
        val v = value
        if (v is JSONObject) {
            val iter = v.keys()
            while (iter.hasNext()) {
                val k = iter.next()
                out.add(JsonNode(k, JsonPath.childKey(path, k), v.opt(k), depth + 1))
            }
        } else if (v is JSONArray) {
            for (i in 0 until v.length()) {
                out.add(JsonNode("[$i]", JsonPath.childIndex(path, i), v.opt(i), depth + 1))
            }
        }
        kids = out
        return out
    }
}

object JsonTree {
    private val C_KEY = Color.parseColor("#82AAFF")
    private val C_STR = Color.parseColor("#C3E88D")
    private val C_NUM = Color.parseColor("#F78C6C")
    private val C_BOOL = Color.parseColor("#C792EA")
    private val C_MUTED = Color.parseColor("#78909C")

    /** ردیفهای قابل مشاهده با توجه به باز/بسته بودن گرهها */
    fun visible(root: JsonNode): List<JsonNode> {
        val out = ArrayList<JsonNode>()
        for (c in root.children()) add(c, out)
        return out
    }

    private fun add(n: JsonNode, out: MutableList<JsonNode>) {
        out.add(n)
        if (n.expanded && n.isContainer) for (c in n.children()) add(c, out)
    }

    /** جستجو در مسیر و مقدار همهی برگها */
    fun search(root: JsonNode, query: String, limit: Int = 300): List<JsonNode> {
        val needle = query.lowercase()
        val out = ArrayList<JsonNode>()
        val stack = ArrayList<JsonNode>()
        val top = root.children()
        for (i in top.indices.reversed()) stack.add(top[i])
        var visited = 0
        while (stack.isNotEmpty() && out.size < limit && visited < 200_000) {
            val n = stack.removeAt(stack.size - 1)
            visited++
            if (n.isContainer) {
                val ch = n.children()
                for (i in ch.indices.reversed()) stack.add(ch[i])
            } else if (n.path.lowercase().contains(needle) || raw(n.value).lowercase().contains(needle)) {
                out.add(n)
            }
        }
        return out
    }

    fun raw(v: Any?): String = if (v == null || v == JSONObject.NULL) "null" else v.toString()

    private fun clip(s: String) = if (s.length > 120) s.substring(0, 120) + "…" else s

    private fun span(sb: SpannableStringBuilder, s: String, color: Int, bold: Boolean = false) {
        val start = sb.length
        sb.append(s)
        sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (bold) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** متن رنگی یک ردیف؛ در حالت جستجو مسیر کامل نمایش داده میشود */
    fun rowText(n: JsonNode, fullPath: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        val name = if (fullPath) n.path else n.key
        if (n.isContainer) {
            span(sb, if (n.expanded) "▾ " else "▸ ", C_MUTED)
            span(sb, name, C_KEY, true)
            span(sb, if (n.value is JSONArray) "  [${n.size()}]" else "  {${n.size()}}", C_MUTED)
        } else {
            span(sb, "$name: ", C_KEY)
            val v = n.value
            when (v) {
                is String -> span(sb, "\"" + clip(v) + "\"", C_STR)
                is Number -> span(sb, v.toString(), C_NUM)
                is Boolean -> span(sb, v.toString(), C_BOOL)
                else -> span(sb, "null", C_BOOL)
            }
        }
        return sb
    }
}
