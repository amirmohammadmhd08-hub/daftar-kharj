package ir.daftarkharj.app

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast

/** تأیید تراکنشی که از پیامک بانک خوانده شده است */
class SmsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = Ui(this)
        val store = Store(this)
        val key = intent.getStringExtra("key")
        val amount = intent.getLongExtra("amount", 0)
        if (key == null || amount <= 0) return finish()
        var income = savedInstanceState?.getBoolean("income") ?: intent.getBooleanExtra("income", false)
        var account = store.defaultAccount()
        val title = intent.getStringExtra("title") ?: ""
        val date = intent.getStringExtra("date") ?: today()
        val time = intent.getStringExtra("time") ?: nowTime()

        fun done() {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .cancel(key, SmsBank.NOTIFICATION)
            finish()
        }

        var note = ""
        fun show() {
            val tint = if (income) R.color.income else R.color.expense
            val box = ui.column().apply {
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setBackgroundColor(ui.color(R.color.bg))
                setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
            }
            ui.spaced(box, ui.text(title + " · " + jalaliText(date) + " · " + faDigits(time), 13f, R.color.muted))
            ui.spaced(box, ui.text((if (income) "＋" else "−") + money(amount) + " تومان", 24f, tint, true))
            ui.spaced(box, ui.button(if (income) "دریافتی (لمس = خرج)" else "خرج (لمس = دریافتی)") {
                income = !income
                show()
            })
            val accounts = store.accounts()
            if (accounts.isNotEmpty()) {
                lateinit var pick: TextView
                fun label() = "حساب: " + (accounts.firstOrNull { it.id == account }?.name ?: "")
                pick = ui.button(label()) {
                    AlertDialog.Builder(this).setItems(accounts.map { it.name }.toTypedArray()) { _, i ->
                        account = accounts[i].id
                        pick.text = label()
                    }.show()
                }
                ui.spaced(box, pick)
            }
            ui.spaced(box, ui.input("توضیح (اختیاری)", note) { note = it })
            ui.spaced(box, ui.text("با لمس دسته، ثبت می‌شود.", 12f, R.color.muted))
            val used = store.load().filter { it.income == income }.map { it.cat }
            for (group in orderedCats(store.cats(income), used).chunked(3)) {
                val line = ui.row()
                for (cat in group) line.addView(ui.tile(catIcon(cat), cat, false, tint) {
                    val before = store.load()
                    store.put(Entry(key, amount, note.trim().ifEmpty { cat }, cat, income, date, time, account))
                    val now = jalaliOf(today())
                    val alerts = budgetAlerts(before, store.load(), now.year, now.month, store.budget(), store.catBudgets())
                    SpendWidget.refresh(this)
                    Toast.makeText(this, (listOf(cat + " ثبت شد") + alerts).joinToString("\n"),
                        Toast.LENGTH_SHORT).show()
                    done()
                }, ui.weighted())
                repeat(3 - group.size) { line.addView(Space(this), ui.weighted()) }
                ui.spaced(box, line, 0, 0)
            }
            ui.spaced(box, ui.button("نادیده بگیر") { done() })
            setContentView(ScrollView(this).apply { addView(box) })
            window.setLayout(MATCH, WRAP)
            window.decorView.tag = income
        }
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        (window.decorView.tag as? Boolean)?.let { outState.putBoolean("income", it) }
    }
}
