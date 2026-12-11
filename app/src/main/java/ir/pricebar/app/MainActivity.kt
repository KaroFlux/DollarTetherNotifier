package ir.pricebar.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(24), px(16), px(24))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#101418")); addView(root) })

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (prefs.enabled) safeStart(PriceService.ACTION_REFRESH)
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        root.removeAllViews()
        root.addView(text("📊 قیمت‌بار", 24f, bold = true))

        // ---------- قیمتها ----------
        val quotes = prefs.cachedQuotes.ifEmpty { PriceFetcher.TEMPLATE }
        val sb = StringBuilder()
        for (q in quotes) {
            sb.append(q.emoji).append(" ").append(q.label).append(":  ")
                .append(NotificationHelper.value(q)).append(" ").append(q.unit)
                .append(if (q.stale) "  ⚠" else "").append("\n")
        }
        root.addView(card(text(sb.toString().trim(), 16f)))

        root.addView(button("🔄 بهروزرسانی همین الان") {
            safeStart(PriceService.ACTION_REDRAW)
            toast("در حال دریافت…")
            PriceService.refreshAsync(this) { runOnUiThread { render(); toast("بهروز شد") } }
        })

        // ---------- فاصلهی بهروزرسانی ----------
        root.addView(header("⏱ فاصلهی بهروزرسانی"))
        root.addView(button("هر " + NotificationHelper.fa(prefs.intervalMin.toString()) + " دقیقه  (تغییر)") { pickInterval() })

        // ---------- تم ----------
        root.addView(header("🎨 تم نوتیفیکیشن"))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Themes.ALL.forEachIndexed { i, t -> row.addView(swatch(i, t)) }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })

        // ---------- باتری ----------
        root.addView(header("⚡ برای عملکرد بهتر"))
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            root.addView(card(text("✅ بهینهسازی باتری برای این اپ غیرفعال است", 15f, Color.parseColor("#69F0AE"))))
        } else {
            root.addView(card(text("⚠ بهینهسازی باتری فعال است و ممکن است سیستم اپ را ببندد.", 15f, Color.parseColor("#FFD180"))))
            root.addView(button("غیرفعالکردن بهینهسازی باتری") { requestIgnoreBattery() })
        }
        root.addView(button("🚀 Autostart (شیائومی)") { openXiaomiAutostart() })
        root.addView(button("🔋 صرفهجویی باتری ← No restrictions (شیائومی)") { openXiaomiBattery() })
        root.addView(button("🔔 تنظیمات نوتیفیکیشن") {
            go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        })
        root.addView(text("نکته: در لیست برنامههای اخیر، کارت این اپ را پایین بکشید و 🔒 قفل را بزنید.", 13f, Color.parseColor("#90A4AE")))

        // ---------- روشن/خاموش ----------
        root.addView(header("سرویس"))
        if (prefs.enabled) {
            root.addView(button("⏹ توقف و حذف نوتیفیکیشن") {
                prefs.enabled = false
                Scheduler.cancel(this)
                stopService(Intent(this, PriceService::class.java))
                getSystemService(android.app.NotificationManager::class.java).cancel(NotificationHelper.NOTIF_ID)
                render()
            })
        } else {
            root.addView(button("▶ روشن کردن") { prefs.enabled = true; safeStart(PriceService.ACTION_REFRESH); render() })
        }
    }

    // ---------- کارها ----------

    private fun pickInterval() {
        val items = Prefs.INTERVALS.map { "هر " + NotificationHelper.fa(it.toString()) + " دقیقه" }.toTypedArray()
        val cur = Prefs.INTERVALS.indexOf(prefs.intervalMin)
        AlertDialog.Builder(this).setTitle("فاصلهی بهروزرسانی")
            .setSingleChoiceItems(items, cur) { d, which ->
                prefs.intervalMin = Prefs.INTERVALS[which]
                safeStart(PriceService.ACTION_REDRAW)
                d.dismiss(); render()
            }.show()
    }

    private fun requestIgnoreBattery() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            go(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openXiaomiAutostart() {
        val i = Intent().setComponent(ComponentName("com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        if (!tryStart(i)) appDetails()
    }

    private fun openXiaomiBattery() {
        val i = Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .putExtra("package_name", packageName)
            .putExtra("package_label", getString(R.string.app_name))
        val i2 = Intent().setComponent(ComponentName("com.miui.powerkeeper",
            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", packageName)
            .putExtra("package_label", getString(R.string.app_name))
        if (!tryStart(i) && !tryStart(i2)) appDetails()
    }

    private fun appDetails() {
        toast("در این صفحه: Autostart و Battery saver ← No restrictions")
        go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun tryStart(i: Intent): Boolean = try { startActivity(i); true } catch (e: Exception) { false }
    private fun go(i: Intent) { if (!tryStart(i)) toast("این صفحه در گوشی شما پیدا نشد") }

    private fun safeStart(action: String) {
        try { PriceService.start(this, action) } catch (e: Exception) { toast("شروع سرویس ممکن نشد") }
    }

    // ---------- ساخت ظاهر ----------

    private fun px(v: Int) = (v * dp).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun text(s: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            setLineSpacing(0f, 1.3f)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, px(6), 0, px(6))
        }

    private fun header(s: String) = text(s, 17f, Color.parseColor("#80CBC4"), bold = true).apply {
        setPadding(0, px(20), 0, px(4))
    }

    private fun card(v: View) = LinearLayout(this).apply {
        background = GradientDrawable().apply { setColor(Color.parseColor("#1C2329")); cornerRadius = 16 * dp }
        setPadding(px(14), px(10), px(14), px(10))
        addView(v)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) }
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setTextColor(Color.WHITE); textSize = 15f
        background = GradientDrawable().apply { setColor(Color.parseColor("#263238")); cornerRadius = 14 * dp }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) }
        setOnClickListener { onClick() }
    }

    private fun swatch(i: Int, t: NotifTheme) = TextView(this).apply {
        text = t.name; textSize = 12f; setTextColor(t.text); gravity = Gravity.CENTER
        background = (if (t.isGradient) GradientDrawable(GradientDrawable.Orientation.TL_BR, t.colors)
            else GradientDrawable().apply { setColor(t.colors[0]) }).apply {
            cornerRadius = 14 * dp
            if (i == prefs.themeIndex) setStroke(px(3), Color.WHITE) else setStroke(px(1), Color.parseColor("#455A64"))
        }
        layoutParams = LinearLayout.LayoutParams(px(96), px(64)).apply { marginEnd = px(8); topMargin = px(8) }
        setOnClickListener {
            prefs.themeIndex = i
            safeStart(PriceService.ACTION_REDRAW)
            render()
        }
    }
}
