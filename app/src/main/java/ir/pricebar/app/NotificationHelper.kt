package ir.pricebar.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.widget.RemoteViews
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object NotificationHelper {
    const val CHANNEL = "prices"
    const val NOTIF_ID = 1001

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "قیمتها", NotificationManager.IMPORTANCE_LOW).apply {
            description = "نمایش دائمی قیمتها در نوار نوتیفیکیشن"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    /** ساخت نوتیفیکیشن از روی قیمتها و تم انتخابی */
    fun build(ctx: Context, quotes: List<Quote>, refreshing: Boolean = false): Notification {
        ensureChannel(ctx)
        val prefs = Prefs(ctx)
        val t = Themes.get(prefs.themeIndex)
        val list = quotes.ifEmpty { PriceFetcher.TEMPLATE }
        val bg = Themes.background(t)

        // ---------- حالت جمعشده ----------
        val small = RemoteViews(ctx.packageName, R.layout.notif_small)
        small.setImageViewBitmap(R.id.bg, bg)
        small.setTextViewText(R.id.line1, compactLine(list.take(3), t))
        small.setTextViewText(R.id.line2, compactLine(list.drop(3).take(3), t))

        // ---------- حالت بازشده ----------
        val big = RemoteViews(ctx.packageName, R.layout.notif_big)
        big.setImageViewBitmap(R.id.bg, bg)
        val cells = intArrayOf(R.id.q0, R.id.q1, R.id.q2, R.id.q3, R.id.q4, R.id.q5)
        for (i in cells.indices) {
            big.setTextViewText(cells[i], if (i < list.size) cell(list[i], t) else "")
            big.setTextColor(cells[i], t.text)
        }
        val timeText = when {
            refreshing -> "در حال دریافت…"
            prefs.lastUpdate > 0 -> "آخرین بهروزرسانی: " + fa(
                SimpleDateFormat("HH:mm", Locale.US).format(Date(prefs.lastUpdate))
            ) + "  •  هر " + fa(prefs.intervalMin.toString()) + " دقیقه"
            else -> "هنوز قیمتی دریافت نشده"
        }
        big.setTextViewText(R.id.time, timeText)
        big.setTextColor(R.id.time, t.sub)
        big.setTextColor(R.id.refresh, t.text)
        big.setOnClickPendingIntent(R.id.refresh, refreshIntent(ctx))
        small.setTextColor(R.id.line1, t.text)
        small.setTextColor(R.id.line2, t.text)

        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(compactLine(list.take(3), t).toString())
            .setContentText(compactLine(list.drop(3).take(3), t).toString())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return b.build()
    }

    fun refreshIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, PriceService::class.java).setAction(PriceService.ACTION_REFRESH)
        return PendingIntent.getForegroundService(
            ctx, 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    // ---------- قالببندی متنها ----------

    /** مثل: 💵 ۲۹۱٬۰۰۰   🪙 ۲۹۸٬۰۰۰   ₿ ۴۶٬۹۹۳ */
    private fun compactLine(items: List<Quote>, t: NotifTheme): CharSequence {
        val sb = SpannableStringBuilder()
        items.forEachIndexed { i, q ->
            if (i > 0) sb.append("   ")
            sb.append(q.emoji).append(" ").append(value(q))
            arrow(q, t)?.let { (txt, color) -> span(sb, txt, color, 0.8f) }
        }
        return sb
    }

    /** خانهی جدول: برچسب در خط اول، قیمت و درصد تغییر در خط دوم */
    private fun cell(q: Quote, t: NotifTheme): CharSequence {
        val sb = SpannableStringBuilder()
        span(sb, q.emoji + " " + q.label + (if (q.stale) "  ⚠ قطع" else ""), t.sub, 0.85f)
        sb.append("\n")
        sb.append(value(q))
        if (q.unit.isNotEmpty() && q.value != null) span(sb, " " + q.unit, t.sub, 0.8f)
        q.changePct?.let { c ->
            val color = if (c >= 0) t.up else t.down
            span(sb, "  " + (if (c >= 0) "▲" else "▼") + fa(DecimalFormat("0.00", SYM).format(abs(c))) + "٪", color, 0.8f)
        }
        return sb
    }

    private fun arrow(q: Quote, t: NotifTheme): Pair<String, Int>? {
        val c = q.changePct ?: return null
        if (abs(c) < 0.005) return null
        return if (c > 0) Pair("▲", t.up) else Pair("▼", t.down)
    }

    private fun span(sb: SpannableStringBuilder, s: String, color: Int, size: Float) {
        val start = sb.length
        sb.append(s)
        sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(RelativeSizeSpan(size), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private val SYM = DecimalFormatSymbols(Locale.US)

    /** قالب عدد بر اساس نوع قیمت */
    fun value(q: Quote): String {
        val v = q.value ?: return "—"
        val pattern = when (q.key) {
            "usd", "usdt", "btc" -> "#,##0"
            "gold", "spx" -> "#,##0.0"
            else -> "#,##0.00"
        }
        return fa(DecimalFormat(pattern, SYM).format(v))
    }

    /** تبدیل ارقام انگلیسی به فارسی */
    fun fa(s: String): String {
        val out = StringBuilder(s.length)
        for (ch in s) out.append(
            when (ch) {
                in '0'..'9' -> '۰' + (ch - '0')
                ',' -> '٬'
                '.' -> '٫'
                else -> ch
            }
        )
        return out.toString()
    }
}
