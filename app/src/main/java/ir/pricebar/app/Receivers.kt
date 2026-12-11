package ir.pricebar.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** زمانبندی بهروزرسانی با AlarmManager (در Doze هم بیدار میکند) */
object Scheduler {
    private fun pi(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 10, Intent(ctx, AlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun scheduleNext(ctx: Context, minutes: Int) = scheduleIn(ctx, minutes * 60_000L)

    fun scheduleIn(ctx: Context, delayMs: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + delayMs
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx))
        } catch (e: Exception) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi(ctx))
        }
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx))
    }
}

/** وقت بهروزرسانی رسید */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!Prefs(ctx).enabled) return
        try {
            // حالت عادی: سرویس را بیدار میکنیم (با غیرفعال بودن بهینهسازی باتری همیشه مجاز است)
            PriceService.start(ctx)
        } catch (e: Exception) {
            // اگر سیستم اجازهی شروع سرویس نداد، همینجا قیمت را میگیریم
            val pending = goAsync()
            PriceService.refreshAsync(ctx) { pending.finish() }
        }
    }
}

/** بعد از روشن شدن گوشی یا آپدیت اپ، دوباره شروع به کار میکنیم */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!Prefs(ctx).enabled) return
        try {
            PriceService.start(ctx)
        } catch (e: Exception) {
            // یک دقیقه بعد دوباره تلاش میشود
            Scheduler.scheduleIn(ctx, 60_000L)
            val pending = goAsync()
            PriceService.refreshAsync(ctx) { pending.finish() }
        }
    }
}
