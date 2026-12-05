package ir.daftarkharj.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ScrollView
import android.widget.Toast
import java.util.UUID

/** پنجره کوچک ثبت سریع که از ویجت باز می‌شود */
class QuickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = Ui(this)
        val store = Store(this)
        var amountText = savedInstanceState?.getString("amount") ?: ""

        val box = ui.column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(ui.color(R.color.bg))
            setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        }
        ui.spaced(box, ui.text("ثبت سریع خرج", 16f, isBold = true))

        val preview = ui.text("", 14f, R.color.expense, true).apply { gravity = Gravity.CENTER }
        fun showPreview() {
            val n = thousandsToToman(amountText)
            preview.text = if (n > 0) money(n) + " تومان" else "مبلغ (سه صفر خودکار)"
        }
        val amount = ui.input("۰", amountText) { amountText = it; showPreview() }.apply {
            id = R.id.quick_amount
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 30f
            gravity = Gravity.CENTER
        }
        ui.spaced(box, amount)
        showPreview()
        ui.spaced(box, preview)

        // پنج دسته پرکاربرد به‌علاوه «سایر»
        val used = store.load().filter { !it.income }.map { it.cat }
        val cats = orderedCats(store.cats(false), used).filter { it != "سایر" }.take(5) + "سایر"
        for (group in cats.chunked(3)) {
            val line = ui.row()
            for (cat in group) line.addView(ui.tile(catIcon(cat), cat, false, R.color.expense) {
                val value = thousandsToToman(amountText)
                if (value <= 0) {
                    Toast.makeText(this, "اول مبلغ را وارد کن.", Toast.LENGTH_SHORT).show()
                } else if (value >= CONFIRM_FROM) {
                    AlertDialog.Builder(this).setTitle("مبلغ بزرگ است")
                        .setMessage(money(value) + " تومان درست است؟")
                        .setPositiveButton("بله، ثبت شود") { _, _ -> record(store, value, cat) }
                        .setNegativeButton("اصلاح می‌کنم", null).show()
                } else {
                    record(store, value, cat)
                }
            }, ui.weighted())
            ui.spaced(box, line, 0, 0)
        }
        ui.spaced(box, ui.button("بستن") { finish() })

        setContentView(ScrollView(this).apply { addView(box) })
        window.setLayout(MATCH, WRAP)
        amount.post { amount.requestFocus() }
    }

    private var done = false
    private var lastId = ""

    private fun record(store: Store, value: Long, cat: String) {
        if (isFinishing || done) return
        val id = UUID.randomUUID().toString()
        store.put(Entry(id, value, cat, cat, false, today(), nowTime(), store.defaultAccount()))
        lastId = id
        SpendWidget.refresh(this)
        done = true
        showDone(store, cat + " −" + money(value) + " ثبت شد")
    }

    /** تأیید ثبت با امکان برگرداندن؛ پس از چهار ثانیه بسته می‌شود */
    private fun showDone(store: Store, message: String) {
        val ui = Ui(this)
        val box = ui.column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(ui.color(R.color.bg))
            setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12))
        }
        ui.spaced(box, ui.text("✓ " + message, 16f, isBold = true))
        val row = ui.row()
        row.addView(ui.button("برگرداندن") {
            store.remove(lastId)
            SpendWidget.refresh(this)
            Toast.makeText(this, "برگشت.", Toast.LENGTH_SHORT).show()
            finish()
        }, ui.weighted())
        row.addView(ui.button("تمام", R.color.accent, R.color.on_accent) { finish() }, ui.weighted())
        ui.spaced(box, row)
        setContentView(box)
        box.postDelayed({ finish() }, 4000)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val field = findViewById<android.widget.EditText?>(R.id.quick_amount) ?: return
        outState.putString("amount", field.text.toString())
    }
}
