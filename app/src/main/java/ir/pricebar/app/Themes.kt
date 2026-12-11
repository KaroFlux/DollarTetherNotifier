package ir.pricebar.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader

/** یک تم برای نوتیفیکیشن */
data class NotifTheme(
    val name: String,
    val colors: IntArray,      // یک رنگ = ساده، چند رنگ = گرادیانت
    val text: Int,             // رنگ متن اصلی
    val sub: Int,              // رنگ متن فرعی (برچسبها، ساعت)
    val up: Int,               // رنگ افزایش قیمت
    val down: Int,             // رنگ کاهش قیمت
    val diagonal: Boolean = true
) {
    val isGradient get() = colors.size > 1
}

object Themes {
    private fun c(hex: String) = Color.parseColor(hex)
    private val W = c("#FFFFFF"); private val W70 = c("#B3FFFFFF")
    private val D = c("#1A1A1A"); private val D60 = c("#991A1A1A")
    private val G = c("#69F0AE"); private val R = c("#FF8A80")
    private val GD = c("#1B873F"); private val RD = c("#C62828")

    val ALL = listOf(
        NotifTheme("تیره ساده", intArrayOf(c("#1E1E1E")), W, W70, G, R),
        NotifTheme("مشکی AMOLED", intArrayOf(c("#000000")), W, W70, G, R),
        NotifTheme("گرافیت", intArrayOf(c("#263238")), W, W70, G, R),
        NotifTheme("سفید روشن", intArrayOf(c("#FAFAFA")), D, D60, GD, RD),
        NotifTheme("سرمهای", intArrayOf(c("#1A237E")), W, W70, G, R),
        NotifTheme("شب آبی", intArrayOf(c("#0F2027"), c("#203A43"), c("#2C5364")), W, W70, G, R),
        NotifTheme("غروب", intArrayOf(c("#FF512F"), c("#DD2476")), W, W70, c("#B9F6CA"), c("#FFEB3B")),
        NotifTheme("کهکشان", intArrayOf(c("#41295A"), c("#2F0743")), W, W70, G, R),
        NotifTheme("اقیانوس", intArrayOf(c("#2193B0"), c("#6DD5ED")), W, c("#E0FFFFFF"), c("#C8FFD4"), c("#FFE0E0")),
        NotifTheme("جنگل", intArrayOf(c("#134E5E"), c("#71B280")), W, W70, c("#CCFF90"), R),
        NotifTheme("طلایی", intArrayOf(c("#B8860B"), c("#F7D774")), D, D60, GD, RD),
        NotifTheme("نئون", intArrayOf(c("#FC466B"), c("#3F5EFB")), W, W70, c("#B9F6CA"), c("#FFEB3B")),
        NotifTheme("آتشین", intArrayOf(c("#CB2D3E"), c("#EF473A")), W, W70, c("#B9F6CA"), c("#FFEB3B")),
        NotifTheme("رنگینکمان", intArrayOf(c("#12C2E9"), c("#C471ED"), c("#F64F59")), W, c("#E6FFFFFF"), c("#B9F6CA"), c("#FFEB3B")),
        NotifTheme("نعنایی", intArrayOf(c("#00B09B"), c("#96C93D")), W, c("#E0FFFFFF"), c("#F4FF81"), c("#FFE0E0")),
        NotifTheme("شفق قطبی", intArrayOf(c("#00C9FF"), c("#92FE9D")), D, D60, GD, RD)
    )

    fun get(i: Int) = ALL[i.coerceIn(0, ALL.size - 1)]

    /** تصویر پسزمینهی نوتیفیکیشن (رنگ ساده یا گرادیانت) */
    fun background(t: NotifTheme, w: Int = 480, h: Int = 160): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (t.isGradient) {
            val endY = if (t.diagonal) h.toFloat() else 0f
            paint.shader = LinearGradient(
                0f, 0f, w.toFloat(), endY, t.colors, null, Shader.TileMode.CLAMP
            )
        } else {
            paint.color = t.colors[0]
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        return bmp
    }
}
