package ir.pricebar.app

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class PathException(msg: String) : Exception(msg)

/**
 * مسیر ساده در JSON، مثل:
 *   current.price_dollar_rl.p
 *   result.latestTrades[0].price
 *   data["key.with.dots"].value
 */
object JsonPath {
    sealed class Seg {
        class Key(val k: String) : Seg()
        class Index(val i: Int) : Seg()
    }

    class Hit(val value: Any?, val parent: Any?)

    fun parse(path: String): List<Seg> {
        var s = path.trim()
        if (s.startsWith("$")) s = s.substring(1)
        val out = ArrayList<Seg>()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '.') {
                if (sb.isNotEmpty()) { out.add(Seg.Key(sb.toString())); sb.setLength(0) }
                i++
            } else if (ch == '[') {
                if (sb.isNotEmpty()) { out.add(Seg.Key(sb.toString())); sb.setLength(0) }
                val quoted = i + 1 < s.length && (s[i + 1] == '"' || s[i + 1] == '\'')
                if (quoted) {
                    val q = s[i + 1]
                    val end = s.indexOf("$q]", i + 2)
                    if (end < 0) throw PathException("براکت بسته نشده")
                    out.add(Seg.Key(s.substring(i + 2, end).replace("\\\"", "\"")))
                    i = end + 2
                } else {
                    val end = s.indexOf(']', i)
                    if (end < 0) throw PathException("براکت بسته نشده")
                    val n = s.substring(i + 1, end).trim().toIntOrNull()
                        ?: throw PathException("اندیس نامعتبر")
                    out.add(Seg.Index(n))
                    i = end + 1
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        if (sb.isNotEmpty()) out.add(Seg.Key(sb.toString()))
        if (out.isEmpty()) throw PathException("مسیر خالی است")
        return out
    }

    fun resolve(root: Any, path: String): Hit {
        var cur: Any? = root
        var parent: Any? = null
        for (seg in parse(path)) {
            parent = cur
            cur = when (seg) {
                is Seg.Key -> {
                    val o = cur as? JSONObject ?: throw PathException("«${seg.k}» پیدا نشد")
                    if (!o.has(seg.k)) throw PathException("«${seg.k}» پیدا نشد")
                    o.opt(seg.k)
                }
                is Seg.Index -> {
                    val a = cur as? JSONArray ?: throw PathException("انتظار لیست بود")
                    if (seg.i < 0 || seg.i >= a.length()) throw PathException("اندیس ${seg.i} وجود ندارد")
                    a.opt(seg.i)
                }
            }
        }
        return Hit(cur, parent)
    }

    /** متن پاسخ را به JSON تبدیل میکند */
    fun parseRoot(text: String): Any {
        val v = JSONTokener(text.trim()).nextValue()
        if (v is JSONObject || v is JSONArray) return v
        throw PathException("پاسخ JSON نیست")
    }

    /** تبدیل مقدار به عدد: "2,910,000"، "۲۹۱٬۰۰۰"، 85.47 و … */
    fun toNumber(v: Any?): Double? {
        if (v == null || v == JSONObject.NULL) return null
        if (v is Number) return v.toDouble().takeIf { it.isFinite() }
        if (v !is String) return null
        val sb = StringBuilder()
        for (ch in v) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                '.', '٫' -> sb.append('.')
                '-', '−' -> if (sb.isEmpty()) sb.append('-')
                else -> { }
            }
        }
        return sb.toString().toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** ساخت مسیر فرزند برای نمای درختی */
    fun childKey(parent: String, key: String): String {
        val simple = key.isNotEmpty() && key.none {
            it == '.' || it == '[' || it == ']' || it == '"' || it == '\'' || it.isWhitespace()
        }
        val seg = if (simple) ".$key" else "[\"" + key.replace("\"", "\\\"") + "\"]"
        return if (parent.isEmpty()) seg.removePrefix(".") else parent + seg
    }

    fun childIndex(parent: String, index: Int): String = "$parent[$index]"
}
