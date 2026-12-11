package ir.pricebar.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** ابزارهای مشترک برای ساخت ظاهر صفحهها */
object Ui {
    val BG = Color.parseColor("#101418")
    val CARD = Color.parseColor("#1C2329")
    val BTN = Color.parseColor("#263238")
    val ACCENT = Color.parseColor("#80CBC4")
    val GREEN = Color.parseColor("#69F0AE")
    val TEAL = Color.parseColor("#4DD0E1")
    val RED = Color.parseColor("#FF8A80")
    val YELLOW = Color.parseColor("#FFD180")
    val MUTED = Color.parseColor("#90A4AE")

    private fun dens(c: Context) = c.resources.displayMetrics.density
    fun px(c: Context, v: Int) = (v * dens(c)).toInt()

    private fun round(c: Context, color: Int, r: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = r * dens(c)
    }

    /** صفحهی اسکرولی راستبهچپ؛ ستون اصلی را برمیگرداند */
    fun screen(a: Activity): LinearLayout {
        a.window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val root = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(a, 16), px(a, 20), px(a, 16), px(a, 28))
        }
        a.setContentView(ScrollView(a).apply { setBackgroundColor(BG); addView(root) })
        return root
    }

    fun text(c: Context, s: CharSequence, size: Float = 15f, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(c).apply {
            text = s; textSize = size; setTextColor(color)
            setLineSpacing(0f, 1.25f)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, px(c, 3), 0, px(c, 3))
        }

    /** متن انگلیسی/فنی (آدرس، مسیر) چپبهراست */
    fun mono(c: Context, s: String, color: Int = MUTED, size: Float = 12f, lines: Int = 2) =
        TextView(c).apply {
            text = s; textSize = size; setTextColor(color)
            typeface = Typeface.MONOSPACE
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.LEFT
            maxLines = lines
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, px(c, 2), 0, px(c, 2))
        }

    fun header(c: Context, s: String) = text(c, s, 17f, ACCENT, true).apply {
        setPadding(0, px(c, 18), 0, px(c, 4))
    }

    fun label(c: Context, s: String) = text(c, s, 13f, MUTED).apply {
        setPadding(0, px(c, 10), 0, 0)
    }

    fun card(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = round(c, CARD, 16)
        setPadding(px(c, 14), px(c, 10), px(c, 14), px(c, 10))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(c, 8) }
    }

    fun row(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun button(c: Context, s: String, onClick: () -> Unit) = Button(c).apply {
        text = s; isAllCaps = false; setTextColor(Color.WHITE); textSize = 15f
        background = round(c, BTN, 14)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(c, 8) }
        setOnClickListener { onClick() }
    }

    /** دکمهی کوچک کنار هم */
    fun chip(c: Context, s: String, onClick: () -> Unit) = TextView(c).apply {
        text = s; textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        background = round(c, BTN, 12)
        setPadding(px(c, 11), px(c, 7), px(c, 11), px(c, 7))
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
            marginEnd = px(c, 6); topMargin = px(c, 6)
        }
        setOnClickListener { onClick() }
    }

    fun badge(c: Context, s: String, color: Int) = TextView(c).apply {
        text = s; textSize = 11f; setTextColor(color)
        background = GradientDrawable().apply {
            setStroke(px(c, 1), color); cornerRadius = 10 * dens(c)
        }
        setPadding(px(c, 8), px(c, 2), px(c, 8), px(c, 2))
    }

    fun edit(c: Context, hint: String, value: String, ltr: Boolean = false, number: Boolean = false) =
        EditText(c).apply {
            setText(value); this.hint = hint; textSize = 14f
            setTextColor(Color.WHITE); setHintTextColor(MUTED)
            background = round(c, CARD, 12)
            setPadding(px(c, 12), px(c, 10), px(c, 12), px(c, 10))
            if (ltr) {
                textDirection = View.TEXT_DIRECTION_LTR
                typeface = Typeface.MONOSPACE
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                    InputType.TYPE_TEXT_VARIATION_URI
            }
            if (number) {
                textDirection = View.TEXT_DIRECTION_LTR
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(c, 4) }
        }

    fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

    fun confirm(c: Context, msg: String, ok: () -> Unit) {
        AlertDialog.Builder(c).setMessage(msg)
            .setPositiveButton("بله") { _, _ -> ok() }
            .setNegativeButton("خیر", null)
            .show()
    }
}
