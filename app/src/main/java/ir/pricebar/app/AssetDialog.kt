package ir.pricebar.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.CheckBox
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** پنجرهی ساخت یا ویرایش دارایی: نام، برچسب کوتاه، واحد، اعشار و آیکون */
object AssetDialog {

    fun show(act: Activity, existing: Asset?, onSave: (Asset) -> Unit) {
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.px(act, 20), Ui.px(act, 8), Ui.px(act, 20), Ui.px(act, 8))
        }

        box.addView(Ui.label(act, "نام دلخواه"))
        val name = Ui.edit(act, "مثلاً: طلای ۱۸ عیار", existing?.name ?: "")
        box.addView(name)

        box.addView(Ui.label(act, "برچسب کوتاه برای صفحهی قفل (اختیاری)"))
        val short = Ui.edit(act, "مثلاً: طلا۱۸", existing?.short ?: "")
        box.addView(short)

        box.addView(Ui.label(act, "واحد"))
        val unit = Ui.edit(act, "تومان، $، €، …", existing?.unit ?: "تومان")
        box.addView(unit)

        box.addView(Ui.label(act, "تعداد رقم اعشار (۰ تا ۸)"))
        val dec = Ui.edit(act, "0", (existing?.decimals ?: 0).toString(), number = true)
        box.addView(dec)

        val show = CheckBox(act).apply {
            text = "نمایش در نوتیفیکیشن"
            isChecked = existing?.showInNotif ?: true
            setTextColor(Color.WHITE)
        }
        box.addView(show)

        // ---------- انتخاب آیکون ----------
        var icon = existing?.icon ?: "money"
        val iconTitle = Ui.label(act, "")
        box.addView(iconTitle)
        val grid = GridLayout(act).apply { columnCount = 6 }
        val cells = ArrayList<Pair<String, TextView>>()

        fun paint() {
            iconTitle.text = "آیکون: " + (Icons.find(icon)?.name ?: icon)
            for ((key, v) in cells) {
                v.background = GradientDrawable().apply {
                    cornerRadius = 10 * act.resources.displayMetrics.density
                    if (key == icon) {
                        setColor(Color.parseColor("#37474F")); setStroke(Ui.px(act, 2), Ui.ACCENT)
                    } else {
                        setColor(Ui.CARD)
                    }
                }
            }
        }

        for (ic in Icons.ALL) {
            val v = TextView(act).apply {
                text = ic.glyph
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = Ui.px(act, 44); height = Ui.px(act, 44)
                    setMargins(Ui.px(act, 3), Ui.px(act, 3), Ui.px(act, 3), Ui.px(act, 3))
                }
                setOnClickListener { icon = ic.key; paint() }
            }
            cells.add(Pair(ic.key, v))
            grid.addView(v)
        }
        box.addView(grid)
        paint()

        val dialog = AlertDialog.Builder(act)
            .setTitle(if (existing == null) "دارایی جدید" else "ویرایش دارایی")
            .setView(ScrollView(act).apply { addView(box) })
            .setPositiveButton("ذخیره", null)
            .setNegativeButton("انصراف", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val n = name.text.toString().trim()
                if (n.isEmpty()) {
                    name.error = "نام لازم است"
                    return@setOnClickListener
                }
                val d = (JsonPath.toNumber(dec.text.toString())?.toInt() ?: 0).coerceIn(0, 8)
                val a = existing ?: Asset(newId(), n, "", icon, "")
                a.name = n
                a.short = short.text.toString().trim()
                a.unit = unit.text.toString().trim()
                a.decimals = d
                a.icon = icon
                a.showInNotif = show.isChecked
                onSave(a)
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}
