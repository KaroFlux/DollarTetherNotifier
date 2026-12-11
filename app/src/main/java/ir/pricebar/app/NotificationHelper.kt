package ir.pricebar.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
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

    /** برچسب کوتاه برای حالت جمع‌شده و صفحه‌ی قفل */
    private val SHORT = mapOf(
        "usd" to "دلار", "usdt" to "تتر", "btc" to "BTC",
        "gold" to "طلا", "brent" to "برنت", "spx" to "S&P"
    )

    private val S_IDS = arrayOf(
        intArrayOf(R.id.s0_label, R.id.s0_value, R.id.s0_chg),
        intArrayOf(R.id.s1_label, R.id.s1_value, R.id.s1_chg),
        intArrayOf(R.id.s2_label, R.id.s2_value, R.id.s2_chg),
        intArrayOf(R.id.s3_label, R.id.s3_value, R.id.s3_chg),
        intArrayOf(R.id.s4_label, R.id.s4_value, R.id.s4_chg),
        intArrayOf(R.id.s5_label, R.id.s5_value, R.id.s5_chg)
    )

    private val B_IDS = arrayOf(
        intArrayOf(R.id.b0_label, R.id.b0_value, R.id.b0_unit, R.id.b0_chg),
        intArrayOf(R.id.b1_label, R.id.b1_value, R.id.b1_unit, R.id.b1_chg),
        intArrayOf(R.id.b2_label, R.id.b2_value, R.id.b2_unit, R.id.b2_chg),
        intArrayOf(R.id.b3_label, R.id.b3_value, R.id.b3_unit, R.id.b3_chg),
        intArrayOf(R.id.b4_label, R.id.b4_value, R.id.b4_unit, R.id.b4_chg),
        intArrayOf(R.id.b5_label, R.id.b5_value, R.id.b5_unit, R.id.b5_chg)
    )

    private const val LRM = "\u200E"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "قیمت‌ها", NotificationManager.IMPORTANCE_LOW).apply {
            description = "نمایش دائمی قیمت‌ها در نوار نوتیفیکیشن"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    fun build(ctx: Context, quotes: List<Quote>, refreshing: Boolean = false): Notification {
        ensureChannel(ctx)
        val prefs = Prefs(ctx)
        val t = Themes.get(prefs.themeIndex)
        val list = ordered(quotes)

        // نسخه‌ی عمومی (صفحه‌ی قفل) دقیقاً همان محتوا را نشان می‌دهد
        val pub = builder(ctx, list, t, prefs, refreshing).build()
        return builder(ctx, list, t, prefs, refreshing).setPublicVersion(pub).build()
    }

    /** همیشه ۶ مورد با ترتیب ثابت */
    private fun ordered(quotes: List<Quote>): List<Quote> {
        val m = quotes.associateBy { it.key }
        return PriceFetcher.TEMPLATE.map { tpl ->
            m[tpl.key]?.copy(label = tpl.label, emoji = tpl.emoji, unit = tpl.unit) ?: tpl
        }
    }

    private fun builder(
        ctx: Context, list: List<Quote>, t: NotifTheme, prefs: Prefs, refreshing: Boolean
    ): Notification.Builder {
        val small = smallView(ctx, list, t)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(plain(list.take(3)))
            .setContentText(plain(list.drop(3)))
            .setCustomContentView(small)
            .setCustomHeadsUpContentView(smallView(ctx, list, t))
            .setCustomBigContentView(bigView(ctx, list, t, prefs, refreshing))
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
        return b
    }

    private fun smallView(ctx: Context, list: List<Quote>, t: NotifTheme): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.notif_small)
        v.setImageViewBitmap(R.id.bg, Themes.background(t, 480, 110))
        list.forEachIndexed { i, q ->
            if (i >= S_IDS.size) return@forEachIndexed
            val ids = S_IDS[i]
            v.setTextViewText(ids[0], SHORT[q.key] ?: q.label)
            v.setTextColor(ids[0], t.sub)
            v.setTextViewText(ids[1], value(q))
            v.setTextColor(ids[1], if (q.stale) t.sub else t.text)
            val c = q.changePct
            v.setTextViewText(ids[2], if (c == null || abs(c) < 0.005) "" else if (c > 0) "▲" else "▼")
            v.setTextColor(ids[2], if ((c ?: 0.0) >= 0) t.up else t.down)
        }
        return v
    }

    private fun bigView(
        ctx: Context, list: List<Quote>, t: NotifTheme, prefs: Prefs, refreshing: Boolean
    ): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.notif_big)
        v.setImageViewBitmap(R.id.bg, Themes.background(t))
        list.forEachIndexed { i, q ->
            if (i >= B_IDS.size) return@forEachIndexed
            val ids = B_IDS[i]
            v.setTextViewText(ids[0], q.label + (if (q.stale) "  ⚠ قطع" else ""))
            v.setTextColor(ids[0], t.sub)
            v.setTextViewText(ids[1], value(q))
            v.setTextColor(ids[1], t.text)
            v.setTextViewText(ids[2], if (q.value != null) q.unit else "")
            v.setTextColor(ids[2], t.sub)
            v.setTextViewText(ids[3], change(q))
            v.setTextColor(ids[3], if ((q.changePct ?: 0.0) >= 0) t.up else t.down)
        }
        val timeText = when {
            refreshing -> "در حال دریافت…"
            prefs.lastUpdate > 0 -> "به‌روزرسانی: " + LRM +
                SimpleDateFormat("HH:mm", Locale.US).format(Date(prefs.lastUpdate)) + LRM +
                "  •  هر " + LRM + prefs.intervalMin + LRM + " دقیقه"
            else -> "هنوز قیمتی دریافت نشده"
        }
        v.setTextViewText(R.id.time, timeText)
        v.setTextColor(R.id.time, t.sub)
        v.setTextColor(R.id.refresh, t.text)
        v.setOnClickPendingIntent(R.id.refresh, refreshIntent(ctx))
        return v
    }

    fun refreshIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, PriceService::class.java).setAction(PriceService.ACTION_REFRESH)
        return PendingIntent.getForegroundService(
            ctx, 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    /** متن ساده برای وقتی که سیستم ظاهر سفارشی را نشان ندهد */
    private fun plain(items: List<Quote>) = items.joinToString("   ") {
        (SHORT[it.key] ?: it.label) + " " + LRM + value(it) + LRM
    }

    /** مثل ▲0.62% */
    private fun change(q: Quote): String {
        val c = q.changePct ?: return ""
        val arrow = if (c >= 0) "▲" else "▼"
        return arrow + String.format(Locale.US, "%.2f%%", abs(c))
    }

    private val SYM = DecimalFormatSymbols(Locale.US)

    /** عدد با ارقام لاتین، مثل 297,046 */
    fun value(q: Quote): String {
        val v = q.value ?: return "—"
        val pattern = when (q.key) {
            "usd", "usdt", "btc" -> "#,##0"
            "brent" -> "#,##0.00"
            else -> "#,##0.0"
        }
        return DecimalFormat(pattern, SYM).format(v)
    }
}
