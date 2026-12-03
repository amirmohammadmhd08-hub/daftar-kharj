package ir.daftarkharj.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val REQUEST_SPEECH = 1
private const val REQUEST_CSV = 2

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView

    // وضعیت فرم
    private var report = false
    private var editing: String? = null
    private var income = false
    private var cat = EXPENSE_CATS[0]
    private var amountText = ""
    private var titleText = ""
    private var smartText = ""
    private var date = ""
    private var time = ""
    private var touchedTime = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        resetForm()
        savedInstanceState?.let {
            report = it.getBoolean("report")
            editing = it.getString("editing")
            income = it.getBoolean("income")
            cat = it.getString("cat") ?: cat
            amountText = it.getString("amount") ?: ""
            titleText = it.getString("title") ?: ""
            smartText = it.getString("smart") ?: ""
            date = it.getString("date") ?: date
            time = it.getString("time") ?: time
            touchedTime = it.getBoolean("touched")
        }
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("report", report)
        outState.putString("editing", editing)
        outState.putBoolean("income", income)
        outState.putString("cat", cat)
        outState.putString("amount", amountText)
        outState.putString("title", titleText)
        outState.putString("smart", smartText)
        outState.putString("date", date)
        outState.putString("time", time)
        outState.putBoolean("touched", touchedTime)
    }

    // ---------- ساخت صفحه ----------
    private fun render(keepScroll: Boolean = false) {
        val y = if (keepScroll) scroll.scrollY else 0
        val root = column().apply {
            setBackgroundColor(getColor(R.color.bg))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            fitsSystemWindows = true
        }
        content = column().apply { setPadding(dp(16), dp(12), dp(16), dp(16)) }
        scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val tabs = row().apply { setPadding(dp(12), dp(4), dp(12), dp(8)) }
        tabs.addView(button("➕ ثبت", !report) { report = false; render() }, weight())
        tabs.addView(button("📊 گزارش", report) { report = true; render() }, weight())
        root.addView(tabs)
        setContentView(root)

        val items = store.load().sortedByDescending { it.date + it.time }
        header(items)
        if (report) reportScreen(items) else formScreen(items)
        add(label("طراحی توسط امیرمحمد مردانی", 12f, R.color.muted).apply { gravity = Gravity.CENTER })
        if (keepScroll) scroll.post { scroll.scrollTo(0, y) }
    }

    private fun header(items: List<Entry>) {
        val today = today()
        val month = jalaliOf(today)
        val inMonth = items.filter { val j = jalaliOf(it.date); j.year == month.year && j.month == month.month }
        val spent = inMonth.filter { !it.income }.sumOf { it.amount }
        val got = inMonth.filter { it.income }.sumOf { it.amount }
        val box = card(R.color.hero)
        box.addView(label("خرج امروز · " + jalaliText(today), 13f, R.color.on_hero))
        box.addView(label(money(items.filter { !it.income && it.date == today }.sumOf { it.amount }) + " تومان",
            28f, R.color.on_hero, true))
        box.addView(label("دریافتی این ماه: " + money(got), 14f, R.color.on_hero))
        box.addView(label("خرج این ماه: " + money(spent), 14f, R.color.on_hero))
        box.addView(label("مانده: " + money(got - spent), 15f, R.color.on_hero, true))
        add(box)
    }

    private fun formScreen(items: List<Entry>) {
        val kinds = row()
        kinds.addView(button("خرج", !income) { setKind(false) }, weight())
        kinds.addView(button("دریافتی", income) { setKind(true) }, weight())
        add(kinds)

        // پرتکرارها
        val frequent = items.filter { it.income == income }.groupBy { it.title to it.cat }
            .values.sortedByDescending { it.size }.take(5).map { it.first() }
        if (frequent.isNotEmpty()) {
            val chips = row()
            for (e in frequent) chips.addView(button(e.title + " · " + money(e.amount), false) {
                amountText = toThousands(e.amount); titleText = e.title; cat = e.cat; render(true)
            })
            add(HorizontalScrollView(this).apply { addView(chips) })
        }

        add(label("مبلغ (سه صفر خودکار اضافه می‌شود)", 13f, R.color.muted))
        val preview = label("", 18f, R.color.accent, true).apply { gravity = Gravity.CENTER }
        fun showPreview() {
            val n = thousandsToToman(amountText)
            preview.text = if (n > 0) money(n) + " تومان" else ""
        }
        val amount = input("مثلاً ۵۰", amountText) { amountText = it; showPreview() }.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 34f
            gravity = Gravity.CENTER
        }
        add(amount)
        showPreview()
        add(preview)

        for (group in (if (income) INCOME_CATS else EXPENSE_CATS).chunked(3)) {
            val line = row()
            for (c in group) line.addView(button(iconOf(c) + "\n" + c, c == cat) { cat = c; render(true) }, weight())
            repeat(3 - group.size) { line.addView(View(this), weight()) }
            add(line)
        }

        add(input("توضیح (اختیاری)", titleText) { titleText = it })

        val shownDate = if (editing == null && !touchedTime) today() else date
        val shownTime = if (editing == null && !touchedTime) nowTime() else time
        val whenRow = row()
        whenRow.addView(button("📅 " + jalaliText(shownDate), false) { pickDate() }, weight())
        whenRow.addView(button("🕒 " + faDigits(shownTime), false) { pickTime() }, weight())
        add(whenRow)

        add(label("ثبت با صدا یا پیامک بانک", 13f, R.color.muted))
        add(input("پیامک بانک را بچسبان، یا بنویس: پنجاه هزار تاکسی", smartText) { smartText = it }.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        })
        val smart = row()
        smart.addView(button("🎤 صحبت کن", false) { listen() }, weight())
        smart.addView(button("پر کردن فرم", false) { fillFromText() }, weight())
        add(smart)

        add(button(when {
            editing != null -> "ذخیره تغییرات"
            income -> "ثبت دریافتی"
            else -> "ثبت خرج"
        }, true) { save() })

        if (editing != null) {
            add(button("انصراف", false) { resetForm(); report = true; render() })
            add(button("حذف این مورد", false) { confirmDelete() })
        }
    }

    private fun reportScreen(items: List<Entry>) {
        val month = jalaliOf(today())
        val spent = items.filter {
            val j = jalaliOf(it.date)
            !it.income && j.year == month.year && j.month == month.month
        }
        val total = spent.sumOf { it.amount }
        if (total > 0) {
            val box = card(R.color.card)
            box.addView(label("این ماه کجا خرج شد", 16f, R.color.fg, true))
            for ((name, list) in spent.groupBy { it.cat }.entries.sortedByDescending { e -> e.value.sumOf { it.amount } }) {
                val sum = list.sumOf { it.amount }
                val percent = (sum * 100 / total).toInt()
                box.addView(label(iconOf(name) + " " + name + " · " + money(sum) + " · " + faDigits("$percent") + "٪",
                    13f, R.color.fg))
                box.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { progress = percent })
            }
            add(box)
        }

        if (items.isEmpty()) add(label("هنوز چیزی ثبت نشده. از بخش «ثبت» شروع کن.", 14f, R.color.muted))
        var day = ""
        for (e in items) {
            if (e.date != day) {
                day = e.date
                val sum = items.filter { it.date == day && !it.income }.sumOf { it.amount }
                add(label(jalaliText(day) + " · خرج: " + money(sum), 13f, R.color.muted, true))
            }
            val line = card(R.color.card)
            line.addView(label(iconOf(e.cat) + "  " + e.title, 16f, R.color.fg))
            line.addView(label((if (e.income) "دریافت " else "") + money(e.amount) + " تومان", 16f,
                if (e.income) R.color.accent else R.color.fg, true))
            line.addView(label(e.cat + " · " + faDigits(e.time), 12f, R.color.muted))
            line.setOnClickListener { edit(e) }
            add(line)
        }

        add(button("خروجی CSV", false) { exportCsv() })
        add(button("کپی متن پشتیبان", false) { copyBackup() })
        add(button("بازیابی از متن پشتیبان", false) { restoreDialog() })
        add(label("اطلاعات فقط روی همین گوشی ذخیره می‌شود. با حذف برنامه پاک می‌شود.", 12f, R.color.muted))
    }

    // ---------- کارها ----------
    private fun setKind(value: Boolean) {
        income = value
        cat = if (value) INCOME_CATS[0] else EXPENSE_CATS[0]
        render(true)
    }

    private fun resetForm() {
        editing = null; income = false; cat = EXPENSE_CATS[0]
        amountText = ""; titleText = ""; smartText = ""
        date = today(); time = nowTime(); touchedTime = false
    }

    private fun edit(e: Entry) {
        editing = e.id; income = e.income; cat = e.cat
        amountText = toThousands(e.amount); titleText = e.title; smartText = ""
        date = e.date; time = e.time; touchedTime = true
        report = false
        render()
    }

    private fun save() {
        val amount = thousandsToToman(amountText)
        if (amount <= 0) return toast("مبلغ را وارد کن.")
        if (editing == null && !touchedTime) { date = today(); time = nowTime() }
        val wasEditing = editing != null
        store.put(Entry(editing ?: java.util.UUID.randomUUID().toString(), amount,
            titleText.trim().ifEmpty { cat }, cat, income, date, time))
        resetForm()
        report = wasEditing
        render()
        toast(if (wasEditing) "تغییرات ذخیره شد." else money(amount) + " تومان ثبت شد.")
    }

    private fun confirmDelete() {
        val id = editing ?: return
        AlertDialog.Builder(this).setMessage("این مورد حذف شود؟")
            .setPositiveButton("حذف") { _, _ -> store.remove(id); resetForm(); report = true; render() }
            .setNegativeButton("انصراف", null).show()
    }

    private fun pickDate() {
        if (!touchedTime) { date = today(); time = nowTime() }
        val (y, m, d) = date.split("-").map { it.toInt() }
        DatePickerDialog(this, { _, year, month, dayOfMonth ->
            date = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            touchedTime = true
            render(true)
        }, y, m - 1, d).show()
    }

    private fun pickTime() {
        if (!touchedTime) { date = today(); time = nowTime() }
        val (h, m) = time.split(":").map { it.toInt() }
        TimePickerDialog(this, { _, hour, minute ->
            time = String.format(Locale.US, "%02d:%02d", hour, minute)
            touchedTime = true
            render(true)
        }, h, m, true).show()
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
        try {
            startActivityForResult(intent, REQUEST_SPEECH)
        } catch (e: ActivityNotFoundException) {
            toast("تشخیص صدا روی این گوشی نیست. از میکروفون کیبورد استفاده کن.")
        }
    }

    private fun fillFromText() {
        val text = smartText.trim()
        if (text.isEmpty()) return
        val bank = parseSms(text, today())
        val parsed = bank ?: parseSpoken(text)
        if (parsed == null || parsed.amount <= 0) return toast("مبلغ را پیدا نکردم.")
        income = if (bank != null) bank.income == true else income || looksLikeIncome(parsed.title)
        amountText = toThousands(parsed.amount)
        titleText = parsed.title
        cat = guessCategory(parsed.title, income)
        if (parsed.date != null || parsed.time != null) {
            date = parsed.date ?: today()
            time = parsed.time ?: nowTime()
            touchedTime = true
        }
        render(true)
        toast("فرم پر شد. بررسی کن و دکمه ثبت را بزن.")
    }

    private fun copyBackup() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("daftar-kharj", store.backup()))
        toast("کپی شد. جای امنی نگه دار.")
    }

    private fun restoreDialog() {
        val field = EditText(this).apply { hint = "متن پشتیبان را اینجا بچسبان"; maxLines = 6 }
        AlertDialog.Builder(this).setTitle("بازیابی").setView(field)
            .setPositiveButton("بازیابی") { _, _ ->
                try {
                    val count = store.restore(field.text.toString())
                    render()
                    toast(faDigits("$count") + " مورد بازیابی شد.")
                } catch (e: Exception) {
                    toast("متن پشتیبان درست نیست.")
                }
            }
            .setNegativeButton("انصراف", null).show()
    }

    private fun exportCsv() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_TITLE, "kharj.csv")
        try {
            startActivityForResult(intent, REQUEST_CSV)
        } catch (e: ActivityNotFoundException) {
            toast("برنامه‌ای برای ذخیره فایل پیدا نشد.")
        }
    }

    private fun csv(): String {
        fun quote(v: String): String {
            val safe = if (v.isNotEmpty() && v[0] in "=+-@") "'$v" else v
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
        val header = listOf("تاریخ میلادی", "تاریخ شمسی", "ساعت", "نوع", "دسته", "توضیح", "مبلغ (تومان)")
        val rows = store.load().map {
            listOf(it.date, jalaliText(it.date), it.time, if (it.income) "دریافتی" else "خرج",
                it.cat, it.title, it.amount.toString())
        }
        return "﻿" + (listOf(header) + rows).joinToString("\n") { r -> r.joinToString(",") { quote(it) } }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == REQUEST_SPEECH) {
            smartText = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            fillFromText()
            render(true)
        } else if (requestCode == REQUEST_CSV) {
            val uri = data.data ?: return
            try {
                val stream = contentResolver.openOutputStream(uri) ?: return toast("ذخیره نشد.")
                stream.use { it.write(csv().toByteArray(Charsets.UTF_8)) }
                toast("فایل ذخیره شد.")
            } catch (e: Exception) {
                toast("ذخیره نشد.")
            }
        }
    }

    // ---------- ابزارهای کوچک ----------
    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
    private fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.US).format(Calendar.getInstance().time)
    private fun toThousands(toman: Long): String =
        java.math.BigDecimal.valueOf(toman, 3).stripTrailingZeros().toPlainString()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    private fun weight() = LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
    private fun add(view: View) {
        content.addView(view, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(0, dp(4), 0, dp(4)) })
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(getColor(color))
        cornerRadius = dp(14).toFloat()
    }

    private fun card(color: Int) = column().apply {
        background = rounded(color)
        setPadding(dp(16), dp(12), dp(16), dp(12))
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(getColor(color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun button(value: String, selected: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        stateListAnimator = null
        minHeight = dp(48)
        background = rounded(if (selected) R.color.accent else R.color.soft)
        setTextColor(getColor(if (selected) R.color.on_accent else R.color.fg))
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setOnClickListener { onClick() }
    }

    private fun input(hintText: String, value: String, onChange: (String) -> Unit) = EditText(this).apply {
        hint = hintText
        setText(value)
        setTextColor(getColor(R.color.fg))
        setHintTextColor(getColor(R.color.muted))
        background = rounded(R.color.card)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        inputType = InputType.TYPE_CLASS_TEXT
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = onChange(s.toString())
        })
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
