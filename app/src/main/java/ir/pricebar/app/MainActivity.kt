package ir.pricebar.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        root = Ui.screen(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (prefs.enabled) safeStart(PriceService.ACTION_REFRESH)
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        root.removeAllViews()

        // ---------- نوار بالا: منوی همبرگری سمت راست ----------
        val bar = Ui.row(this)
        val menuBtn = Ui.text(this, "☰", 26f, bold = true).apply {
            setPadding(Ui.px(this@MainActivity, 4), 0, Ui.px(this@MainActivity, 14), 0)
        }
        menuBtn.setOnClickListener { showMenu(menuBtn) }
        bar.addView(menuBtn)
        bar.addView(Ui.text(this, "📊 قیمتبار", 23f, bold = true))
        root.addView(bar)

        // ---------- قیمتها (هر ردیف ← مدیریت منابع همان دارایی) ----------
        val card = Ui.card(this)
        val quotes = PriceFetcher.merge(this, prefs.cachedQuotes)
        if (quotes.isEmpty()) card.addView(Ui.text(this, "هیچ دارایی تعریف نشده.", 14f, Ui.MUTED))
        for (q in quotes) {
            val line = q.emoji + "  " + q.label + ":  \u200E" + NotificationHelper.value(q) + "\u200E " + q.unit +
                (if (q.stale) "  ⚠" else "") + (if (q.inNotif) "" else "  (مخفی)")
            val tv = Ui.text(this, line, 16f, if (q.stale) Ui.YELLOW else Color.WHITE)
            tv.setOnClickListener {
                startActivity(Intent(this, ProvidersActivity::class.java).putExtra("asset", q.key))
            }
            card.addView(tv)
        }
        card.addView(Ui.text(this, "برای دیدن منابع هر قیمت، رویش بزنید.", 12f, Ui.MUTED))
        root.addView(card)

        root.addView(Ui.button(this, "🔄 بهروزرسانی همین الان") {
            safeStart(PriceService.ACTION_REDRAW)
            Ui.toast(this, "در حال دریافت…")
            PriceService.refreshAsync(this) { runOnUiThread { render(); Ui.toast(this, "بهروز شد") } }
        })
        root.addView(Ui.button(this, "🧩 مدیریت منابع و ارزها") {
            startActivity(Intent(this, ProvidersActivity::class.java))
        })

        // ---------- فاصلهی بهروزرسانی ----------
        root.addView(Ui.header(this, "⏱ فاصلهی بهروزرسانی"))
        root.addView(Ui.button(this, "هر " + prefs.intervalMin + " دقیقه  (تغییر)") { pickInterval() })

        // ---------- تم ----------
        root.addView(Ui.header(this, "🎨 تم نوتیفیکیشن"))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Themes.ALL.forEachIndexed { i, t -> row.addView(swatch(i, t)) }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })

        // ---------- باتری ----------
        root.addView(Ui.header(this, "⚡ برای عملکرد بهتر"))
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            root.addView(Ui.text(this, "✅ بهینهسازی باتری برای این اپ غیرفعال است", 15f, Ui.GREEN))
        } else {
            root.addView(Ui.text(this, "⚠ بهینهسازی باتری فعال است و ممکن است سیستم اپ را ببندد.", 15f, Ui.YELLOW))
            root.addView(Ui.button(this, "غیرفعالکردن بهینهسازی باتری") { requestIgnoreBattery() })
        }
        root.addView(Ui.button(this, "🚀 Autostart (شیائومی)") { openXiaomiAutostart() })
        root.addView(Ui.button(this, "🔋 صرفهجویی باتری ← No restrictions (شیائومی)") { openXiaomiBattery() })
        root.addView(Ui.button(this, "🔔 تنظیمات نوتیفیکیشن") {
            go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        })

        // ---------- سرویس ----------
        root.addView(Ui.header(this, "سرویس"))
        if (prefs.enabled) {
            root.addView(Ui.button(this, "⏹ توقف و حذف نوتیفیکیشن") {
                prefs.enabled = false
                Scheduler.cancel(this)
                stopService(Intent(this, PriceService::class.java))
                getSystemService(NotificationManager::class.java).cancel(NotificationHelper.NOTIF_ID)
                render()
            })
        } else {
            root.addView(Ui.button(this, "▶ روشن کردن") { prefs.enabled = true; safeStart(PriceService.ACTION_REFRESH); render() })
        }
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }
        root.addView(Ui.text(this, "نسخهی \u200E$ver", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER })
    }

    // ---------- منوی همبرگری ----------

    private fun showMenu(anchor: TextView) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "🧩 مدیریت منابع و ارزها")
        m.menu.add(0, 2, 1, "📋 پشتیبانگیری از تنظیمات (کپی)")
        m.menu.add(0, 3, 2, "📥 بازیابی تنظیمات (چسباندن)")
        m.menu.add(0, 4, 3, "♻ بازگشت به منابع پیشفرض")
        m.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> startActivity(Intent(this, ProvidersActivity::class.java))
                2 -> exportSettings()
                3 -> importSettings()
                4 -> Ui.confirm(this, "همهی داراییها و منابع به حالت اول برگردد؟") {
                    AssetStore.resetToDefaults(this); afterChange()
                }
            }
            true
        }
        m.show()
    }

    private fun exportSettings() {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("PriceBar", AssetStore.exportJson(this)))
        Ui.toast(this, "تنظیمات کپی شد؛ جایی مثل Saved Messages نگهش دارید")
    }

    private fun importSettings() {
        val input = Ui.edit(this, "متن پشتیبان را اینجا بچسبانید", "", ltr = true).apply {
            minLines = 4; maxLines = 10
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.px(this@MainActivity, 20), Ui.px(this@MainActivity, 8), Ui.px(this@MainActivity, 20), 0)
            addView(input)
        }
        AlertDialog.Builder(this).setTitle("بازیابی تنظیمات").setView(box)
            .setPositiveButton("بازیابی") { _, _ ->
                if (AssetStore.importJson(this, input.text.toString())) { Ui.toast(this, "بازیابی شد ✅"); afterChange() }
                else Ui.toast(this, "متن پشتیبان معتبر نیست")
            }
            .setNegativeButton("انصراف", null).show()
    }

    private fun afterChange() {
        render()
        PriceService.refreshAsync(this) { runOnUiThread { render() } }
    }

    // ---------- کارها ----------

    private fun pickInterval() {
        val items = Prefs.INTERVALS.map { "هر $it دقیقه" }.toTypedArray()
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
            .putExtra("package_name", packageName).putExtra("package_label", getString(R.string.app_name))
        val i2 = Intent().setComponent(ComponentName("com.miui.powerkeeper",
            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", packageName).putExtra("package_label", getString(R.string.app_name))
        if (!tryStart(i) && !tryStart(i2)) appDetails()
    }

    private fun appDetails() {
        Ui.toast(this, "در این صفحه: Autostart و Battery saver ← No restrictions")
        go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun tryStart(i: Intent): Boolean = try { startActivity(i); true } catch (e: Exception) { false }
    private fun go(i: Intent) { if (!tryStart(i)) Ui.toast(this, "این صفحه در گوشی شما پیدا نشد") }

    private fun safeStart(action: String) {
        try { PriceService.start(this, action) } catch (e: Exception) { Ui.toast(this, "شروع سرویس ممکن نشد") }
    }

    private fun swatch(i: Int, t: NotifTheme) = TextView(this).apply {
        text = t.name; textSize = 12f; setTextColor(t.text); gravity = Gravity.CENTER
        val dens = resources.displayMetrics.density
        background = (if (t.isGradient) GradientDrawable(GradientDrawable.Orientation.TL_BR, t.colors)
            else GradientDrawable().apply { setColor(t.colors[0]) }).apply {
            cornerRadius = 14 * dens
            if (i == prefs.themeIndex) setStroke(Ui.px(this@MainActivity, 3), Color.WHITE)
            else setStroke(Ui.px(this@MainActivity, 1), Color.parseColor("#455A64"))
        }
        layoutParams = LinearLayout.LayoutParams(Ui.px(this@MainActivity, 96), Ui.px(this@MainActivity, 64)).apply {
            marginEnd = Ui.px(this@MainActivity, 8); topMargin = Ui.px(this@MainActivity, 8)
        }
        setOnClickListener {
            prefs.themeIndex = i
            safeStart(PriceService.ACTION_REDRAW)
            render()
        }
    }
}
