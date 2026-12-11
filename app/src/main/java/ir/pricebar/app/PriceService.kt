package ir.pricebar.app

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground Service: نوتیفیکیشن ثابت را نگه میدارد.
 * زمانبندی بهروزرسانی با AlarmManager انجام میشود (در حالت Doze هم کار میکند)
 * و سرویس فقط وقت بهروزرسانی کار میکند، پس باتری تقریباً مصرف نمیشود.
 */
class PriceService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = Prefs(this)

        if (intent?.action == ACTION_STOP) {
            prefs.enabled = false
            Scheduler.cancel(this)
            // اندروید الزام میکند بعد از startForegroundService حتماً startForeground صدا زده شود
            goForeground(NotificationHelper.build(this, prefs.cachedQuotes))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        prefs.enabled = true
        // باید در کمتر از چند ثانیه نوتیفیکیشن نمایش داده شود
        goForeground(NotificationHelper.build(this, prefs.cachedQuotes, refreshing = true))

        if (intent?.action == ACTION_REDRAW) {
            // فقط تغییر تم/تنظیمات: بدون دریافت دوباره
            notifyNow(this, prefs.cachedQuotes)
            Scheduler.scheduleNext(this, prefs.intervalMin)
        } else {
            refreshAsync(this)
        }
        return START_STICKY
    }

    private fun goForeground(n: android.app.Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NotificationHelper.NOTIF_ID, n,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NotificationHelper.NOTIF_ID, n)
            }
        } catch (e: Exception) {
            // اگر سیستم اجازه نداد، دستکم نوتیفیکیشن معمولی نشان میدهیم
            getSystemService(NotificationManager::class.java)
                .notify(NotificationHelper.NOTIF_ID, n)
        }
    }

    /** اگر کاربر اپ را از Recents پاک کرد، کمی بعد دوباره بالا میآییم */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (Prefs(this).enabled) Scheduler.scheduleIn(this, 60_000L)
        super.onTaskRemoved(rootIntent)
    }

    companion object {
        const val ACTION_REFRESH = "ir.pricebar.app.REFRESH"
        const val ACTION_REDRAW = "ir.pricebar.app.REDRAW"
        const val ACTION_STOP = "ir.pricebar.app.STOP"

        private val running = AtomicBoolean(false)
        private val executor = Executors.newSingleThreadExecutor()

        fun start(ctx: Context, action: String = ACTION_REFRESH) {
            val i = Intent(ctx, PriceService::class.java).setAction(action)
            ctx.startForegroundService(i)
        }

        /** دریافت قیمتها در پسزمینه. onDone در پایان (روی همان رشته) صدا زده میشود. */
        fun refreshAsync(ctx: Context, onDone: (() -> Unit)? = null) {
            val app = ctx.applicationContext
            if (!running.compareAndSet(false, true)) { onDone?.invoke(); return }
            executor.execute {
                val wl = (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PriceBar:fetch")
                try {
                    wl.acquire(90_000L)
                    doUpdate(app)
                } catch (e: Exception) {
                    // هیچ خطایی نباید اپ را ببندد
                } finally {
                    if (wl.isHeld) wl.release()
                    running.set(false)
                    onDone?.invoke()
                }
            }
        }

        /** یک بار بهروزرسانی کامل: دریافت، ذخیره، نمایش، زمانبندی بعدی */
        fun doUpdate(ctx: Context) {
            val prefs = Prefs(ctx)
            val quotes = PriceFetcher.fetchAll(prefs.cachedQuotes)
            val ok = PriceFetcher.anyFresh(quotes)
            if (quotes.any { it.value != null }) prefs.cachedQuotes = quotes
            if (ok) prefs.lastUpdate = System.currentTimeMillis()
            notifyNow(ctx, quotes)

            if (!prefs.enabled) return
            if (ok) {
                Scheduler.scheduleNext(ctx, prefs.intervalMin)
            } else {
                // اینترنت قطع بود: ۳ دقیقه بعد دوباره تلاش میکنیم
                Scheduler.scheduleIn(ctx, 3 * 60_000L)
            }
        }

        fun notifyNow(ctx: Context, quotes: List<Quote>) {
            if (!Prefs(ctx).enabled) return
            ctx.getSystemService(NotificationManager::class.java)
                .notify(NotificationHelper.NOTIF_ID, NotificationHelper.build(ctx, quotes))
        }
    }
}
