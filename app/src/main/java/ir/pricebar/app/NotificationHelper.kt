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
    private const val MAX_SMALL = 6   // ۲ ردیف × ۳
    private const val MAX_BIG = 12    // ۶ ردیف × ۲
    private const val LRM = "\u200E"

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

    fun build(ctx: Context, quotes: List<Quote>, refreshing: Boolean = false): Notification {
        ensureChannel(ctx)
        val prefs = Prefs(ctx)
        val t = Themes.get(prefs.themeIndex)
        val list = PriceFetcher.merge(ctx, quotes).filter { it.inNotif }
        val pub = builder(ctx, list, t, prefs, refreshing).build()
        return builder(ctx, list, t, prefs, refreshing).setPublicVersion(pub).build()
    }

    private fun builder(
        ctx: Context, list: List<Quote>, t: NotifTheme, prefs: Prefs, refreshing: Boolean
    ): Notification.Builder {
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(plain(list.take(3)))
            .setContentText(plain(list.drop(3).take(3)))
            .setCustomContentView(smallView(ctx, list, t))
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
        // تصویر کوچک کافی است؛ کشیده میشود و حجم نوتیفیکیشن کم میماند
        v.setImageViewBitmap(R.id.bg, Themes.background(t, 160, 40))
        v.removeAllViews(R.id.rows)
        for (chunk in list.take(MAX_SMALL).chunked(3)) {
            val row = RemoteViews(ctx.packageName, R.layout.notif_row_small)
            for (i in 0 until 3) {
                val cell = RemoteViews(ctx.packageName, R.layout.notif_cell_small)
                val q = chunk.getOrNull(i)
                if (q != null) {
                    cell.setTextViewText(R.id.label, q.short.ifEmpty { q.emoji })
                    cell.setTextColor(R.id.label, t.sub)
                    cell.setTextViewText(R.id.value, value(q))
                    cell.setTextColor(R.id.value, if (q.stale) t.sub else t.text)
                    val c = q.changePct
                    cell.setTextViewText(R.id.chg, if (c == null || abs(c) < 0.005) "" else if (c > 0) "▲" else "▼")
                    cell.setTextColor(R.id.chg, if ((c ?: 0.0) >= 0) t.up else t.down)
                }
                row.addView(R.id.row, cell)
            }
            v.addView(R.id.rows, row)
        }
        return v
    }

    private fun bigView(
        ctx: Context, list: List<Quote>, t: NotifTheme, prefs: Prefs, refreshing: Boolean
    ): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.notif_big)
        v.setImageViewBitmap(R.id.bg, Themes.background(t, 160, 60))
        v.removeAllViews(R.id.rows)
        for (chunk in list.take(MAX_BIG).chunked(2)) {
            val row = RemoteViews(ctx.packageName, R.layout.notif_row_big)
            for (i in 0 until 2) {
                val cell = RemoteViews(ctx.packageName, R.layout.notif_cell_big)
                val q = chunk.getOrNull(i)
                if (q != null) {
                    cell.setTextViewText(R.id.label, q.emoji + " " + q.label + (if (q.stale) "  ⚠ قطع" else ""))
                    cell.setTextColor(R.id.label, t.sub)
                    cell.setTextViewText(R.id.value, value(q))
                    cell.setTextColor(R.id.value, t.text)
                    cell.setTextViewText(R.id.unit, if (q.value != null) q.unit else "")
                    cell.setTextColor(R.id.unit, t.sub)
                    cell.setTextViewText(R.id.chg, change(q))
                    cell.setTextColor(R.id.chg, if ((q.changePct ?: 0.0) >= 0) t.up else t.down)
                }
                row.addView(R.id.row, cell)
            }
            v.addView(R.id.rows, row)
        }
        val timeText = when {
            refreshing -> "در حال دریافت…"
            prefs.lastUpdate > 0 -> "بهروزرسانی: " + LRM +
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
        it.short.ifEmpty { it.label } + " " + LRM + value(it) + LRM
    }

    /** مثل ▲0.62% */
    private fun change(q: Quote): String {
        val c = q.changePct ?: return ""
        val arrow = if (c >= 0) "▲" else "▼"
        return arrow + String.format(Locale.US, "%.2f%%", abs(c))
    }

    private val SYM = DecimalFormatSymbols(Locale.US)

    /** عدد با ارقام لاتین و تعداد اعشار دلخواه، مثل 297,046 */
    fun value(q: Quote): String {
        val v = q.value ?: return "—"
        return format(v, q.decimals)
    }

    fun format(v: Double, decimals: Int): String {
        val d = decimals.coerceIn(0, 8)
        val pattern = if (d == 0) "#,##0" else "#,##0." + "0".repeat(d)
        return DecimalFormat(pattern, SYM).format(v)
    }
}
