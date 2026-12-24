package ir.daftarkharj.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import java.util.UUID

private const val REQUEST_SPEECH = 1
private const val REQUEST_CSV = 2
private const val REQUEST_SAVE_BACKUP = 3
private const val REQUEST_OPEN_BACKUP = 4
private const val REQUEST_NOTIFY = 5
private const val REQUEST_FOLDER = 6
private const val REQUEST_PDF = 8
private const val REQUEST_SMS = 9

private const val ENTRY = 0
private const val REPORT = 1
private const val PLANS = 2
private const val SETTINGS = 3
private const val CATS = 4
private const val LIMITS = 5
private const val TEMPLATES = 6
private const val ACCOUNTS = 7

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var ui: Ui
    private lateinit var content: LinearLayout
    private lateinit var undoBar: LinearLayout

    private var screen = ENTRY

    // فرم ثبت
    private var editing: String? = null
    private var editFrom = ENTRY
    private var income = false
    private var cat = ""          // دسته انتخاب‌شده (ویرایش یا حدس از متن)
    private var amountText = ""
    private var account = ""      // حساب انتخاب‌شده در فرم؛ خالی = پیش‌فرض
    private var accountNames = emptyMap<String, String>()
    private var titleText = ""
    private var date = ""
    private var time = ""
    private var customWhen = false
    private var details = false
    private var allCats = false
    private var amountField: EditText? = null

    private var duesTab = false   // در صفحه سررسیدها: طلب و بدهی و چک

    // گزارش
    private var monthOffset = 0
    private var trendOpen = false
    private var query = ""

    private val dialogs = mutableListOf<android.app.Dialog>()
    private var autoPrompt = false
    private lateinit var scroller: ScrollView
    private var lastPage = ""

    private var undoAction: (() -> Unit)? = null
    private var undoText = ""
    private val hideUndo = Runnable { clearUndo() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        ui = Ui(this)
        resetForm()
        savedInstanceState?.let {
            screen = it.getInt("screen")
            editing = it.getString("editing")
            editFrom = it.getInt("from")
            income = it.getBoolean("income")
            cat = it.getString("cat") ?: ""
            amountText = it.getString("amount") ?: ""
            account = it.getString("account") ?: ""
            titleText = it.getString("title") ?: ""
            date = it.getString("date") ?: date
            time = it.getString("time") ?: time
            customWhen = it.getBoolean("custom")
            details = it.getBoolean("details")
            allCats = it.getBoolean("all")
            duesTab = it.getBoolean("dues")
            monthOffset = it.getInt("month")
            trendOpen = it.getBoolean("trend")
        }
        buildShell()
        if (savedInstanceState == null) handleIntent(intent) else render()
        if (savedInstanceState == null && intent?.action == Intent.ACTION_MAIN) showIntro()
        Reminder.schedule(this)
        AutoBackup.runIfDue(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        if (Lock.comeBack()) {
            // پنجره‌های باز نباید روی صفحه قفل بمانند
            dialogs.forEach { it.dismiss() }
            dialogs.clear()
        }
        if (!Lock.authenticating) autoPrompt = true
    }

    override fun onStop() {
        super.onStop()
        Lock.leave()
    }

    override fun onDestroy() {
        super.onDestroy()
        Lock.reset()
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!Lock.enabled(this))
        render()
        SpendWidget.refresh(this)
        if (autoPrompt) {
            autoPrompt = false
            if (Lock.locked(this)) unlock()
        }
    }

    private fun unlock() = Lock.authenticate(this) { ok -> if (ok) render() }

    private fun lockScreen() {
        clearUndo()
        ui.spaced(content, ui.text("دفتر خرج قفل است", 20f, isBold = true).apply { gravity = Gravity.CENTER }, 80, 16)
        ui.spaced(content, ui.button("باز کردن", R.color.accent, R.color.on_accent) { unlock() })
    }

    private fun android.app.Dialog.keep() {
        dialogs.removeAll { !it.isShowing }
        dialogs.add(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("screen", screen)
        outState.putString("editing", editing)
        outState.putInt("from", editFrom)
        outState.putBoolean("income", income)
        outState.putString("cat", cat)
        outState.putString("amount", amountText)
        outState.putString("account", account)
        outState.putString("title", titleText)
        outState.putString("date", date)
        outState.putString("time", time)
        outState.putBoolean("custom", customWhen)
        outState.putBoolean("details", details)
        outState.putBoolean("all", allCats)
        outState.putBoolean("dues", duesTab)
        outState.putInt("month", monthOffset)
        outState.putBoolean("trend", trendOpen)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!Lock.locked(this) && (screen != ENTRY || editing != null)) {
            screen = if (editing != null) editFrom else ENTRY
            if (editing != null) resetForm()
            render()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    /** پیامکی که با Share فرستاده شده */
    private fun handleIntent(intent: Intent?) {
        val shared = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val open = intent?.getStringExtra("open")
        screen = if (open == "plans" || open == "dues") PLANS else ENTRY
        if (screen == PLANS) duesTab = open == "dues"
        if (shared != null) {
            resetForm()
            render()
            fillFromText(shared)
        } else {
            render()
        }
    }

    // ---------- پوسته ----------
    private fun buildShell() {
        val root = ui.column().apply {
            setBackgroundColor(ui.color(R.color.bg))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        content = ui.column().apply { setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8)) }
        scroller = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        root.addView(scroller, LinearLayout.LayoutParams(MATCH, 0, 1f))
        undoBar = ui.row().apply {
            background = ui.rounded(R.color.soft)
            setPadding(ui.dp(14), ui.dp(4), ui.dp(6), ui.dp(4))
            visibility = View.GONE
        }
        ui.spaced(root, undoBar)
        setContentView(root)
    }

    /** معرفی کوتاه هنگام باز شدن؛ با لمس رد می‌شود و کیبورد پشتش آماده است */
    private fun showIntro() {
        val intro = ui.column().apply {
            gravity = Gravity.CENTER
            setBackgroundColor(ui.color(R.color.bg))
            isClickable = true
        }
        val logo = ImageView(this).apply { setImageResource(R.drawable.ic_launcher) }
        val name = ui.text("دفتر خرج", 28f, R.color.accent, true).apply { gravity = Gravity.CENTER }
        val credit = ui.text("طراحی توسط امیرمحمد مردانی", 13f, R.color.muted).apply { gravity = Gravity.CENTER }
        intro.addView(logo, LinearLayout.LayoutParams(ui.dp(112), ui.dp(112)))
        ui.spaced(intro, name, 16, 4)
        ui.spaced(intro, credit)
        addContentView(intro, android.view.ViewGroup.LayoutParams(MATCH, MATCH))
        logo.scaleX = 0.6f; logo.scaleY = 0.6f; logo.alpha = 0f
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(450)
            .setInterpolator(android.view.animation.OvershootInterpolator()).start()
        for (view in listOf(name, credit)) {
            view.alpha = 0f
            view.animate().alpha(1f).setStartDelay(250).setDuration(350).start()
        }
        fun close() = intro.animate().alpha(0f).setDuration(220)
            .withEndAction { (intro.parent as? android.view.ViewGroup)?.removeView(intro) }.start()
        intro.setOnClickListener { close() }
        intro.postDelayed({ close() }, 1300)
    }

    private fun render() {
        content.removeAllViews()
        amountField = null
        accountNames = store.accounts().associate { it.id to it.name }
        val page = "$screen/$editing/$duesTab"
        if (page != lastPage) {
            scroller.scrollTo(0, 0)
            lastPage = page
        }
        if (Lock.locked(this)) {
            lockScreen()
            hideKeyboard()
            return
        }
        when (screen) {
            REPORT -> reportScreen()
            PLANS -> plansScreen()
            SETTINGS -> settingsScreen()
            CATS -> catsScreen()
            LIMITS -> limitsScreen()
            TEMPLATES -> templatesScreen()
            ACCOUNTS -> accountsScreen()
            else -> entryScreen()
        }
        if (screen == ENTRY) showKeyboard() else hideKeyboard()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && screen == ENTRY && editing == null) amountField?.let { openKeyboard(it) }
    }

    private fun openKeyboard(field: EditText) {
        // فوکوس باید بعد از چیده‌شدن کادر گرفته شود؛ قبل از آن اندروید نادیده‌اش می‌گیرد
        field.postDelayed({
            field.requestFocus()
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field, 0)
        }, 200)
        // گاهی در اولین اجرا فوکوس می‌پرد؛ اگر کادر دیگری فعال نیست دوباره بگیرش
        for (delay in longArrayOf(700, 1500)) field.postDelayed({
            if (field === amountField && hasWindowFocus() && currentFocus !is EditText) {
                field.requestFocus()
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field, 0)
            }
        }, delay)
    }

    private fun showKeyboard() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val field = amountField ?: return
        field.setSelection(field.text.length)
        openKeyboard(field)
    }

    private fun hideKeyboard() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(content.windowToken, 0)
    }

    private fun go(target: Int) {
        screen = target
        render()
    }

    private fun title(value: String) {
        val bar = ui.row()
        bar.addView(ui.text(value, 20f, isBold = true), LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(ui.button("بازگشت") { go(ENTRY) })
        ui.spaced(content, bar)
    }

    // ---------- صفحه ثبت ----------
    private fun entryScreen() {
        val items = store.load()
        val today = today()
        val month = jalaliOf(today)
        val inMonth = items.filter { sameMonth(it, month.year, month.month) }
        val balance = inMonth.sumOf { if (it.income) it.amount else -it.amount }
        val spentToday = items.filter { !it.income && it.date == today }.sumOf { it.amount }

        val spentMonth = inMonth.filter { !it.income }.sumOf { it.amount }
        val hero = card()
        hero.addView(ui.text("مانده ماه", 13f, R.color.muted))
        hero.addView(ui.text((if (balance < 0) "−" else "＋") + money(Math.abs(balance)) + " تومان", 28f,
            if (balance < 0) R.color.expense else R.color.fg, true))
        hero.addView(ui.text("امروز: −" + money(spentToday) + "  ·  این ماه: −" + money(spentMonth), 13f, R.color.muted))
        ui.spaced(content, hero, 2, 4)
        val head = ui.row()
        head.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        head.addView(ui.iconButton(R.drawable.ic_chart, "گزارش") { go(REPORT) })
        head.addView(View(this), LinearLayout.LayoutParams(ui.dp(6), 1))
        head.addView(ui.iconButton(R.drawable.ic_calendar, "قسط‌ها") { go(PLANS) })
        head.addView(View(this), LinearLayout.LayoutParams(ui.dp(6), 1))
        head.addView(ui.iconButton(R.drawable.ic_gear, "تنظیمات") { go(SETTINGS) })
        head.background = ui.rounded(R.color.card)
        head.setPadding(ui.dp(12), ui.dp(8), ui.dp(8), ui.dp(8))
        ui.spaced(content, head)

        budgetCard(inMonth.filter { !it.income }.sumOf { it.amount })

        if (store.damaged() || store.rescued().isNotEmpty()) {
            ui.spaced(content, ui.button("بخشی از اطلاعات خوانده نشد. لمس کن تا نسخه خام کپی شود", textColor = R.color.expense) {
                val raw = store.rescued().ifEmpty { store.rawItems() }
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("daftar-kharj-raw", raw))
                toast("کپی شد. جای امنی نگه دار.")
            })
        }

        val kinds = ui.row()
        kinds.addView(ui.button("− خرج", if (!income) R.color.expense else R.color.soft,
            if (!income) R.color.on_accent else R.color.fg) { setKind(false) }, ui.weighted())
        kinds.addView(ui.button("＋ دریافتی", if (income) R.color.income else R.color.soft,
            if (income) R.color.on_accent else R.color.fg) { setKind(true) }, ui.weighted())
        ui.spaced(content, kinds, 2, 2)

        val tint = if (income) R.color.income else R.color.expense
        val preview = ui.text("", 14f, tint, true).apply { gravity = Gravity.CENTER }
        fun showPreview() {
            val n = thousandsToToman(amountText)
            preview.text = if (n > 0) money(n) + " تومان" else "مبلغ (سه صفر خودکار)"
        }
        val amount = ui.input("۰", amountText) { amountText = it; showPreview() }.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 36f
            gravity = Gravity.CENTER
            setTextColor(ui.color(tint))
            setPadding(ui.dp(8), 0, ui.dp(8), 0)
        }
        amountField = amount
        ui.spaced(content, amount, 2, 0)
        showPreview()
        ui.spaced(content, preview, 0, 2)

        dayChips()
        accountPicker(items)
        categoryGrid(items, tint)

        val tools = ui.row()
        tools.addView(ui.button(if (details) "بستن جزئیات" else "جزئیات") { details = !details; render() },
            LinearLayout.LayoutParams(0, WRAP, 1f))
        tools.addView(View(this), LinearLayout.LayoutParams(ui.dp(6), 1))
        tools.addView(ui.iconButton(R.drawable.ic_mic, "ثبت با صدا") { listen() })
        tools.addView(View(this), LinearLayout.LayoutParams(ui.dp(6), 1))
        tools.addView(ui.iconButton(R.drawable.ic_sms, "چسباندن پیامک بانک") { smsDialog() })
        ui.spaced(content, tools)

        if (details) {
            ui.spaced(content, ui.input("توضیح (اختیاری)", titleText) { titleText = it })
            val whenRow = ui.row()
            whenRow.addView(ui.button(jalaliText(if (customWhen) date else today)) { pickDate() }, ui.weighted())
            whenRow.addView(ui.button(faDigits(if (customWhen) time else nowTime())) { pickTime() }, ui.weighted())
            ui.spaced(content, whenRow)
        } else if (titleText.isNotEmpty() || customWhen) {
            ui.spaced(content, ui.text(listOf(titleText, if (customWhen) jalaliText(date) + " " + faDigits(time) else "")
                .filter { it.isNotEmpty() }.joinToString(" · "), 13f, R.color.muted))
        }

        if (editing != null) {
            ui.spaced(content, ui.button("ذخیره تغییرات", R.color.accent, R.color.on_accent) { save(cat) })
            val edit = ui.row()
            edit.addView(ui.button("حذف", textColor = R.color.expense) { deleteEditing() }, ui.weighted())
            edit.addView(ui.button("انصراف") { resetForm(); go(editFrom) }, ui.weighted())
            ui.spaced(content, edit)
        } else {
            ui.spaced(content, ui.text("با لمس دسته، ثبت می‌شود.", 12f, R.color.muted).apply { gravity = Gravity.CENTER })
            if (!income) templatesRow(items)
            limitWarnings(inMonth)
            nextPlan()
            nextDue()
            recent(items)
            monthTop(inMonth)
        }
    }

    /** انتخاب سریع تاریخ: امروز، دیروز یا تاریخ دیگر */
    private fun dayChips() {
        val isYesterday = customWhen && date == today(-1)
        val isToday = !customWhen || date == today()
        val row = ui.row()
        row.addView(ui.button("امروز", if (isToday) R.color.accent else R.color.soft,
            if (isToday) R.color.on_accent else R.color.fg) { date = today(); customWhen = false; render() }, ui.weighted())
        row.addView(ui.button("دیروز", if (isYesterday) R.color.accent else R.color.soft,
            if (isYesterday) R.color.on_accent else R.color.fg) { date = today(-1); time = nowTime(); customWhen = true; render() }, ui.weighted())
        row.addView(ui.button("تاریخ دیگر") { pickDate() }, ui.weighted())
        ui.spaced(content, row, 2, 2)
    }

    private fun budgetCard(spent: Long) {
        val budget = store.budget()
        if (budget <= 0) return
        val over = spent > budget
        val card = card()
        card.addView(ui.text("بودجه ماه: " + money(spent) + " از " + money(budget), 13f))
        card.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progress = minOf(100L, spent * 100 / budget).toInt()
        })
        card.addView(ui.text(if (over) money(spent - budget) + " تومان بیشتر از بودجه"
            else money(budget - spent) + " تومان مانده", 13f,
            if (over) R.color.expense else if (spent * 100 >= budget * 80) R.color.warm else R.color.muted,
            over || spent * 100 >= budget * 80))
        ui.spaced(content, card, 2, 2)
    }

    /** ثبت یک خرج و برگرداندن هشدارهای بودجه */
    private fun putWithAlerts(entry: Entry): List<String> {
        val before = store.load()
        store.put(entry)
        val now = jalaliOf(today())
        return budgetAlerts(before, store.load(), now.year, now.month, store.budget(), store.catBudgets())
    }

    private fun limitWarnings(inMonth: List<Entry>) {
        val cats = store.cats(false)
        val warn = catBudgets(inMonth, store.catBudgets()).filter { it.cat in cats && (it.over || it.near) }
        if (warn.isEmpty()) return
        val card = card()
        card.addView(ui.text("سقف دسته‌ها", 15f, isBold = true))
        for (c in warn) card.addView(ui.text(c.cat + ": " + money(c.spent) + " از " + money(c.budget) +
            (if (c.over) " · بیشتر از سقف" else " · نزدیک سقف"), 13f, if (c.over) R.color.expense else R.color.warm, true))
        card.setOnClickListener { go(LIMITS) }
        ui.spaced(content, card, 10, 4)
    }

    private fun templatesRow(items: List<Entry>) {
        val list = store.templates()
        if (list.isEmpty()) return
        val now = jalaliOf(today())
        ui.spaced(content, ui.text("خرج‌های تکراری (لمس = ثبت)", 14f, R.color.muted, true), 12, 2)
        for (group in list.chunked(2)) {
            val line = ui.row()
            for (t in group) {
                val mark = if (doneThisMonth(items, t, now.year, now.month)) " ✓" else ""
                line.addView(ui.button(t.name + "\n" + money(t.amount) + mark) { recordTemplate(t) }, ui.weighted())
            }
            if (group.size == 1) line.addView(Space(this), ui.weighted())
            ui.spaced(content, line, 0, 0)
        }
    }

    private fun recordTemplate(t: Template, confirmed: Boolean = false) {
        val again = doneOn(store.load(), t, today())
        if (!confirmed && (again || t.amount >= CONFIRM_FROM)) {
            AlertDialog.Builder(this).setTitle(if (again) "امروز یک بار ثبت شده" else "مبلغ بزرگ است")
                .setMessage(t.name + "، " + money(t.amount) + " تومان ثبت شود؟")
                .setPositiveButton("بله، ثبت شود") { _, _ -> recordTemplate(t, true) }
                .setNegativeButton("انصراف", null).show().keep()
            return
        }
        val entry = Entry(UUID.randomUUID().toString(), t.amount, t.name, t.cat, false, today(), nowTime(),
            store.defaultAccount())
        val alerts = putWithAlerts(entry)
        SpendWidget.refresh(this)
        render()
        if (alerts.isNotEmpty()) toast(alerts.joinToString("\n"))
        offerUndo(t.name + " −" + money(t.amount) + " ثبت شد") { store.remove(entry.id) }
    }

    /** نزدیک‌ترین قسط پرداخت‌نشده این ماه */
    private fun nextPlan() {
        val today = jalaliOf(today())
        val plan = store.installments().filter { !it.finished && !paidThrough(it, today) }.minByOrNull { it.day } ?: return
        val card = card()
        val status = when {
            today.day > plan.day -> "سررسید گذشته"
            today.day == plan.day -> "امروز سررسید است"
            else -> faDigits("${plan.day - today.day}") + " روز مانده"
        }
        card.addView(ui.text("قسط بعدی: " + plan.name, 15f, isBold = true))
        card.addView(ui.text(money(plan.amount) + " تومان · " + status, 13f,
            if (today.day >= plan.day) R.color.expense else R.color.muted))
        card.setOnClickListener { duesTab = false; go(PLANS) }
        ui.spaced(content, card, 10, 4)
    }

    /** نزدیک‌ترین چک یا بدهی که تا هفت روز دیگر سررسید دارد یا گذشته */
    private fun nextDue() {
        val limit = today(7)
        val due = openDues(store.dues()).firstOrNull { it.date.isNotEmpty() && it.date <= limit } ?: return
        val card = card()
        card.addView(ui.text("سررسید: " + due.label, 15f, isBold = true))
        card.addView(ui.text(money(due.amount) + " تومان · " + dueStatus(due), 13f,
            if (due.date <= today()) R.color.expense else R.color.muted))
        card.setOnClickListener { duesTab = true; go(PLANS) }
        ui.spaced(content, card, 4, 4)
    }

    private fun dueStatus(due: Due): String = when {
        due.date.isEmpty() -> "بدون تاریخ"
        due.date < today() -> "سررسید گذشته (" + jalaliText(due.date) + ")"
        due.date == today() -> "امروز سررسید است"
        due.date == today(1) -> "فردا سررسید است"
        else -> "سررسید " + jalaliText(due.date)
    }

    private fun recent(items: List<Entry>) {
        ui.spaced(content, ui.text("آخرین ثبت‌ها", 14f, R.color.muted, true), 12, 4)
        if (items.isEmpty()) {
            ui.spaced(content, ui.text("اولین خرجت را ثبت کن تا اینجا دیده شود.", 13f, R.color.muted))
            return
        }
        for (e in items.sortedByDescending { it.date + it.time }.take(5)) ui.spaced(content, entryRow(e, true), 2, 2)
        ui.spaced(content, ui.button("دیدن همه در گزارش") { go(REPORT) })
    }

    private fun monthTop(inMonth: List<Entry>) {
        val spent = inMonth.filter { !it.income }
        val total = spent.sumOf { it.amount }
        if (total <= 0) return
        val card = card()
        card.addView(ui.text("بیشترین خرج این ماه", 15f, isBold = true))
        val groups = spent.groupBy { it.cat }.mapValues { g -> g.value.sumOf { it.amount } }
        for ((name, sum) in groups.entries.sortedByDescending { it.value }.take(3)) bar(card, name, sum, total)
        ui.spaced(content, card, 10, 8)
    }

    private fun bar(box: LinearLayout, name: String, sum: Long, total: Long, limit: Long = 0) {
        val percent = (sum * 100 / total).toInt()
        box.addView(ui.text(name + " · " + money(sum) + " · " + faDigits("$percent") + "٪" +
            (if (limit > 0) " · سقف " + money(limit) else ""), 13f,
            if (limit > 0 && sum > limit) R.color.expense else R.color.fg))
        box.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { progress = percent })
    }

    private fun entryRow(e: Entry, withDate: Boolean) = card().apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val tint = if (e.income) R.color.income else R.color.expense
        addView(ImageView(this@MainActivity).apply {
            setImageResource(catIcon(e.cat))
            setColorFilter(ui.color(tint))
        }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)).apply { marginEnd = ui.dp(12) })
        val names = ui.column()
        names.addView(ui.text(e.title, 15f))
        val whenText = (if (withDate) jalaliText(e.date) + " · " else "") + faDigits(e.time)
        val from = accountNames[e.account]?.let { it + " · " } ?: ""
        names.addView(ui.text(e.cat + " · " + from + whenText, 12f, R.color.muted))
        addView(names, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(ui.text((if (e.income) "＋" else "−") + money(e.amount), 15f, tint, true))
        setOnClickListener { edit(e) }
    }

    /** فقط وقتی حسابی ساخته شده دیده می‌شود */
    private fun accountPicker(items: List<Entry>) {
        val accounts = store.accounts()
        if (accounts.isEmpty()) return
        val old = editing?.let { id -> items.firstOrNull { it.id == id } }
        val chosen = account.ifEmpty { old?.account ?: store.defaultAccount() }
        val current = accounts.firstOrNull { it.id == chosen }
        val text = (if (income) "به حساب: " else "از حساب: ") + if (current == null) "هیچ‌کدام"
            else current.name + " · موجودی " + signedMoney(accountBalance(current, items))
        val pick = ui.text(text, 13f, R.color.accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(8), 0, ui.dp(8))
        }
        pick.setOnClickListener {
            AlertDialog.Builder(this).setItems(accounts.map { it.name }.toTypedArray()) { _, i ->
                account = accounts[i].id
                render()
            }.show().keep()
        }
        ui.spaced(content, pick, 0, 0)
    }

    private fun categoryGrid(items: List<Entry>, tint: Int) {
        val all = orderedCats(store.cats(income),
            items.filter { it.income == income }.map { it.cat })
        val width = resources.configuration.screenWidthDp
        val large = resources.configuration.fontScale > 1.3f
        val columns = when {
            width >= 600 -> 4
            width < 340 || large -> 2
            else -> 3
        }
        var shown = all
        val needsMore = all.size > 6
        if (needsMore && !allCats) {
            shown = all.take(5)
            if (cat.isNotEmpty() && cat !in shown && cat in all) shown = shown.take(4) + cat
        }
        val tiles = shown.map { name ->
            ui.tile(catIcon(name), name, name == cat, tint) {
                if (editing != null) { cat = name; render() } else save(name)
            }
        }.toMutableList()
        if (needsMore) tiles.add(ui.tile(R.drawable.ic_more, if (allCats) "کمتر" else "بیشتر", false, R.color.muted) {
            allCats = !allCats
            render()
        })
        for (group in tiles.chunked(columns)) {
            val line = ui.row()
            for (tile in group) line.addView(tile, ui.weighted())
            repeat(columns - group.size) { line.addView(Space(this), ui.weighted()) }
            ui.spaced(content, line, 0, 0)
        }
    }

    private fun setKind(value: Boolean) {
        income = value
        cat = ""
        allCats = false
        render()
    }

    private fun resetForm() {
        editing = null; income = false; cat = ""; amountText = ""; titleText = ""; account = ""
        date = today(); time = nowTime(); customWhen = false; details = false; allCats = false
    }

    private fun save(category: String, confirmed: Boolean = false) {
        val amount = thousandsToToman(amountText)
        if (amount <= 0) return toast("اول مبلغ را وارد کن.")
        val old = editing?.let { id -> store.load().firstOrNull { it.id == id } }
        if (category.isEmpty() && old != null && old.income != income) return toast("اول دسته را انتخاب کن.")
        if (amount >= CONFIRM_FROM && !confirmed) {
            AlertDialog.Builder(this).setTitle("مبلغ بزرگ است")
                .setMessage(money(amount) + " تومان درست است؟")
                .setPositiveButton("بله، ثبت شود") { _, _ -> save(category, true) }
                .setNegativeButton("اصلاح می‌کنم", null).show().keep()
            return
        }
        val finalCat = category.ifEmpty { old?.cat ?: "سایر" }
        val name = titleText.trim().let { if (it.isEmpty() || (old != null && it == old.cat)) finalCat else it }
        val entry = Entry(old?.id ?: UUID.randomUUID().toString(), amount, name, finalCat, income,
            if (customWhen) date else today(), if (customWhen) time else nowTime(),
            account.ifEmpty { old?.account ?: store.defaultAccount() })
        val alerts = putWithAlerts(entry)
        resetForm()
        SpendWidget.refresh(this)
        screen = if (old != null) editFrom else ENTRY
        render()
        val sign = if (entry.income) "＋" else "−"
        if (alerts.isNotEmpty()) toast(alerts.joinToString("\n"))
        offerUndo(finalCat + " " + sign + money(amount) + " ثبت شد") {
            if (old != null) store.put(old) else store.remove(entry.id)
        }
    }

    private fun deleteEditing() {
        val old = store.load().firstOrNull { it.id == editing } ?: return
        store.remove(old.id)
        resetForm()
        SpendWidget.refresh(this)
        go(editFrom)
        offerUndo("حذف شد") { store.put(old) }
    }

    private fun edit(e: Entry) {
        editFrom = screen
        editing = e.id; income = e.income; cat = e.cat
        amountText = toThousands(e.amount); titleText = if (e.title == e.cat) "" else e.title
        account = e.account
        date = e.date; time = e.time; customWhen = true; details = true; allCats = false
        go(ENTRY)
    }

    private fun offerUndo(message: String, action: () -> Unit) {
        undoText = message
        undoAction = action
        undoBar.removeAllViews()
        undoBar.addView(ui.text(undoText, 14f), LinearLayout.LayoutParams(0, WRAP, 1f))
        undoBar.addView(ui.button("برگرداندن", R.color.accent, R.color.on_accent) {
            undoAction?.invoke()
            clearUndo()
            SpendWidget.refresh(this)
            render()
        })
        undoBar.visibility = View.VISIBLE
        undoBar.removeCallbacks(hideUndo)
        undoBar.postDelayed(hideUndo, 6000)
    }

    private fun clearUndo() {
        undoAction = null
        undoBar.visibility = View.GONE
    }

    private fun pickDate() {
        if (!customWhen) { date = today(); time = nowTime() }
        val now = jalaliOf(today())
        val selected = jalaliOf(date)
        jalaliPicker(selected, minOf(selected.year, now.year - 2)..now.year, null) { y, m, d ->
            // روز نامعتبر یا تاریخ آینده پیدا نمی‌شود
            val iso = jalaliToIso(y, m, d)?.takeIf { it <= today() }
            if (iso == null) {
                toast("این تاریخ معتبر نیست یا هنوز نرسیده.")
            } else {
                date = iso
                customWhen = true
                render()
            }
        }
    }

    private fun jalaliPicker(selected: Jalali, years: IntRange, onClear: (() -> Unit)?,
                             onPick: (Int, Int, Int) -> Unit) {
        fun wheel(from: Int, to: Int, current: Int, label: (Int) -> String) = NumberPicker(this).apply {
            minValue = from
            maxValue = to
            displayedValues = Array(to - from + 1) { label(from + it) }
            value = current.coerceIn(from, to)
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
        }
        val day = wheel(1, 31, selected.day) { faDigits("$it") }
        val month = wheel(1, 12, selected.month) { monthName(it) }
        val year = wheel(years.first, years.last, selected.year) { faDigits("$it") }
        val row = ui.row().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER
        }
        for (p in listOf(day, month, year)) row.addView(p, LinearLayout.LayoutParams(0, WRAP, 1f))
        val builder = AlertDialog.Builder(this).setTitle("انتخاب تاریخ").setView(row)
            .setPositiveButton("تأیید") { _, _ -> onPick(year.value, month.value, day.value) }
            .setNegativeButton("انصراف", null)
        if (onClear != null) builder.setNeutralButton("بدون تاریخ") { _, _ -> onClear() }
        builder.show().keep()
    }

    private fun pickTime() {
        if (!customWhen) { date = today(); time = nowTime() }
        val (h, m) = time.split(":").map { it.toInt() }
        TimePickerDialog(this, { _, hour, minute ->
            time = clockOf(hour, minute)
            customWhen = true
            render()
        }, h, m, true).apply { show() }.keep()
    }

    // ---------- صدا و پیامک ----------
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

    private fun smsDialog() {
        val field = ui.input("پیامک بانک یا مثلاً: پنجاه هزار تاکسی", "") {}.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
        }
        AlertDialog.Builder(this).setTitle("ثبت از متن").setView(field)
            .setPositiveButton("پر کردن") { _, _ -> fillFromText(field.text.toString()) }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun fillFromText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val bank = parseSms(text, today())
        val parsed = bank ?: parseSpoken(text)
        if (parsed == null || parsed.amount <= 0) return toast("مبلغ را پیدا نکردم.")
        income = if (bank != null) bank.income == true else income || looksLikeIncome(parsed.title)
        amountText = toThousands(parsed.amount)
        titleText = parsed.title
        cat = store.customCats(income).firstOrNull { parsed.title.contains(it) }
            ?: guessCategory(parsed.title, income)
        if (parsed.date != null || parsed.time != null) {
            date = parsed.date ?: today()
            time = parsed.time ?: nowTime()
            customWhen = true
        }
        go(ENTRY)
        toast("مبلغ پر شد. بررسی کن و دسته را لمس کن.")
    }

    // ---------- گزارش ----------
    private fun reportScreen() {
        title("گزارش")
        val now = jalaliOf(today())
        val (year, month) = shiftMonth(now.year, now.month, monthOffset)
        val nav = ui.row()
        nav.addView(ui.button("ماه قبل") { monthOffset--; render() })
        nav.addView(ui.text(monthName(month) + " " + faDigits("$year"), 16f, isBold = true)
            .apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, WRAP, 1f))
        nav.addView(ui.button("ماه بعد") { if (monthOffset < 0) { monthOffset++; render() } })
        ui.spaced(content, nav)

        val items = store.load().filter { sameMonth(it, year, month) }.sortedByDescending { it.date + it.time }
        val spent = items.filter { !it.income }
        val total = spent.sumOf { it.amount }
        val got = items.filter { it.income }.sumOf { it.amount }
        val card = card()
        card.addView(ui.text("خرج: −" + money(total), 16f, R.color.expense, true))
        card.addView(ui.text("دریافتی: ＋" + money(got), 16f, R.color.income, true))
        card.addView(ui.text("مانده: " + (if (got < total) "−" else "＋") + money(Math.abs(got - total)), 15f,
            if (got < total) R.color.expense else R.color.fg, true))
        ui.spaced(content, card)

        comparison(year, month, if (monthOffset == 0) now.day else null)

        if (total > 0) {
            val chart = card()
            val groups = spent.groupBy { it.cat }.mapValues { g -> g.value.sumOf { it.amount } }
            for ((name, sum) in groups.entries.sortedByDescending { it.value }) {
                // سقف‌ها ماهانه و فعلی‌اند؛ فقط کنار ماه جاری معنا دارند
                bar(chart, name, sum, total, if (monthOffset == 0) store.catBudgets()[name] ?: 0 else 0)
            }
            ui.spaced(content, chart)
        }

        val extras = ui.row()
        extras.addView(ui.button(if (trendOpen) "بستن نمودار" else "نمودار ۶ ماه") {
            trendOpen = !trendOpen
            render()
        }, ui.weighted())
        extras.addView(ui.button("گزارش PDF") {
            createDocument(REQUEST_PDF, "application/pdf", "kharj-%d-%02d.pdf".format(java.util.Locale.US, year, month))
        }, ui.weighted())
        ui.spaced(content, extras, 0, 0)
        if (trendOpen) trendChart(year, month)

        val results = ui.column()
        ui.spaced(content, ui.input("جستجو در همه ماه‌ها (توضیح یا دسته)", query) { query = it; list(results, items) })
        ui.spaced(content, results)
        list(results, items)
    }

    private fun trendChart(year: Int, month: Int) {
        val months = monthTotals(store.load(), year, month)
        val max = months.maxOf { it.spent }
        val card = card()
        card.addView(ui.text("خرج ۶ ماه اخیر", 15f, isBold = true))
        if (max == 0L) card.addView(ui.text("در این شش ماه خرجی ثبت نشده.", 13f, R.color.muted))
        else for (m in months) {
            card.addView(ui.text(monthName(m.month) + " " + faDigits("${m.year}") + " · " + money(m.spent), 13f))
            card.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                progress = (m.spent * 100 / max).toInt()
            })
        }
        ui.spaced(content, card)
    }

    private fun savePdf(uri: android.net.Uri) {
        try {
            val now = jalaliOf(today())
            val (year, month) = shiftMonth(now.year, now.month, monthOffset)
            val stream = contentResolver.openOutputStream(uri) ?: return toast("ذخیره نشد.")
            stream.use { PdfReport.write(this, it, store.load(), year, month) }
        } catch (e: Exception) {
            return toast("ساخت PDF ممکن نشد.")
        }
        AlertDialog.Builder(this).setTitle("فایل PDF ذخیره شد")
            .setPositiveButton("ارسال") { _, _ ->
                val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri("", uri)
                try {
                    startActivity(Intent.createChooser(send, "ارسال گزارش")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                } catch (e: Exception) {
                    toast("برنامه‌ای برای ارسال پیدا نشد.")
                }
            }
            .setNegativeButton("بستن", null).show().keep()
    }

    private fun comparison(year: Int, month: Int, upToDay: Int?) {
        val all = store.load()
        val (prevYear, prevMonth) = shiftMonth(year, month, -1)
        val current = monthExpenses(all, year, month, upToDay)
        val before = monthExpenses(all, prevYear, prevMonth, upToDay)
        val a = current.sumOf { it.amount }
        val b = before.sumOf { it.amount }
        if (a == 0L && b == 0L) return
        val card = card()
        card.addView(ui.text("مقایسه با " + monthName(prevMonth) +
            (if (upToDay != null) " (تا همین روز)" else ""), 15f, isBold = true))
        if (b == 0L) {
            card.addView(ui.text("در آن بازه خرجی ثبت نشده.", 13f, R.color.muted))
        } else {
            val diff = a - b
            val headline = if (diff == 0L) "بدون تغییر" else money(Math.abs(diff)) + " تومان " +
                (if (diff > 0) "بیشتر" else "کمتر") + " (" + faDigits("${Math.abs(diff) * 100 / b}") + "٪)"
            card.addView(ui.text(headline, 14f, if (diff > 0) R.color.expense else R.color.income, true))
            for ((name, change) in catChanges(current, before)) card.addView(ui.text(
                name + ": " + money(Math.abs(change)) + (if (change > 0) " بیشتر" else " کمتر"), 13f, R.color.muted))
        }
        ui.spaced(content, card)
    }

    private fun list(box: LinearLayout, items: List<Entry>) {
        box.removeAllViews()
        val q = latinDigits(query.trim())
        // بدون جستجو همان ماه؛ با جستجو همه ماه‌ها
        val matches = if (q.isEmpty()) items else searchEntries(store.load(), q)
        if (q.isNotEmpty() && matches.isNotEmpty()) {
            val spent = matches.filter { !it.income }.sumOf { it.amount }
            ui.spaced(box, ui.text("در همه ماه‌ها: " + faDigits("${matches.size}") + " مورد · خرج " + money(spent), 13f,
                R.color.fg, true))
        }
        val found = matches.take(200)
        if (found.isEmpty()) box.addView(ui.text("موردی نیست.", 14f, R.color.muted))
        if (matches.size > found.size) ui.spaced(box, ui.text("فقط ۲۰۰ مورد تازه‌تر دیده می‌شود.", 12f, R.color.muted))
        var day = ""
        for (e in found) {
            if (e.date != day) {
                day = e.date
                ui.spaced(box, ui.text(jalaliText(day), 13f, R.color.muted, true), 8, 2)
            }
            ui.spaced(box, entryRow(e, false), 2, 2)
        }
    }

    // ---------- قسط‌ها ----------
    private fun plansScreen() {
        title("سررسیدها")
        val tabs = ui.row()
        for ((label, dues) in listOf("قسط‌ها" to false, "طلب و بدهی و چک" to true)) {
            val on = duesTab == dues
            tabs.addView(ui.button(label, if (on) R.color.accent else R.color.soft,
                if (on) R.color.on_accent else R.color.fg) { duesTab = dues; render() }, ui.weighted())
        }
        ui.spaced(content, tabs, 2, 6)
        if (duesTab) {
            duesList()
            return
        }
        val today = jalaliOf(today())
        val plans = store.installments().sortedBy { it.day }
        if (plans.isEmpty()) ui.spaced(content, ui.text(
            "قسط موتور، اسنپ‌پی یا دیجی‌پی را اضافه کن تا روز قبل و روز سررسید یادآوری شود.", 14f, R.color.muted))
        for (p in plans) {
            val paid = p.finished || paidThrough(p, today)
            val early = if (p.finished) null else earlyDue(p, today, (1..4).map { jalaliOf(today(it)) })
            val card = card()
            card.addView(ui.text(p.name + " · " + money(p.amount) + " تومان", 16f, isBold = true))
            val status = when {
                p.finished -> "همه اقساط تمام شد"
                paid -> "این ماه پرداخت شد"
                today.day > p.day -> "سررسید گذشته"
                today.day == p.day -> "امروز سررسید است"
                else -> faDigits("${p.day - today.day}") + " روز مانده"
            }
            card.addView(ui.text("روز " + faDigits("${p.day}") + " هر ماه · " + status, 13f,
                if (!paid && today.day >= p.day) R.color.expense else R.color.muted))
            if (p.total > 0) card.addView(ui.text(faDigits("${p.done}") + " از " + faDigits("${p.total}") +
                " قسط · مانده " + money(p.amount * maxOf(0, p.total - p.done)) + " تومان", 13f, R.color.muted))
            val actions = ui.row()
            if (!paid) actions.addView(ui.button("پرداخت شد", R.color.accent, R.color.on_accent) {
                if (early == null) pay(p, today) else chooseMonth(p, today, early)
            }, ui.weighted())
            else if (early != null) actions.addView(ui.button("پرداخت " + monthName(early.month),
                R.color.accent, R.color.on_accent) { pay(p, early) }, ui.weighted())
            actions.addView(ui.button("ویرایش") { planDialog(p) }, ui.weighted())
            card.addView(actions)
            ui.spaced(content, card)
        }
        ui.spaced(content, ui.button("＋ قسط جدید", R.color.accent, R.color.on_accent) { planDialog(null) })
    }

    private fun chooseMonth(p: Installment, current: Jalali, next: Jalali) {
        val names = arrayOf(monthName(current.month), monthName(next.month))
        AlertDialog.Builder(this).setTitle("این پرداخت برای کدام ماه است؟")
            .setItems(names) { _, i -> pay(p, if (i == 0) current else next) }.show().keep()
    }

    private fun pay(p: Installment, month: Jalali) {
        val entry = Entry(UUID.randomUUID().toString(), p.amount, p.name, p.cat, false, today(), nowTime(),
            store.defaultAccount())
        store.put(entry)
        store.putInstallment(p.copy(paid = monthKey(month), done = p.done + 1))
        SpendWidget.refresh(this)
        render()
        offerUndo("پرداخت قسط به خرج‌ها اضافه شد") {
            store.remove(entry.id)
            store.putInstallment(p)
        }
    }

    private fun planDialog(old: Installment?) {
        val box = ui.column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(ui.dp(16), ui.dp(8), ui.dp(16), 0)
        }
        val name = ui.input("نام، مثلاً قسط موتور", old?.name ?: "") {}
        val amount = ui.input("مبلغ (سه صفر خودکار)", old?.let { toThousands(it.amount) } ?: "") {}
        amount.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val day = ui.input("روز سررسید در ماه شمسی (۱ تا ۳۱)", old?.day?.toString() ?: "") {}
        day.inputType = InputType.TYPE_CLASS_NUMBER
        val total = ui.input("تعداد کل اقساط (خالی = بدون پایان)", old?.total?.takeIf { it > 0 }?.toString() ?: "") {}
        total.inputType = InputType.TYPE_CLASS_NUMBER
        val done = ui.input("چند قسط تا حالا داده‌ای؟", old?.done?.takeIf { it > 0 }?.toString() ?: "") {}
        done.inputType = InputType.TYPE_CLASS_NUMBER
        var chosen = old?.cat ?: "سایر"
        lateinit var pick: TextView
        pick = ui.button("دسته: $chosen") {
            val names = store.cats(false)
            AlertDialog.Builder(this).setItems(names.toTypedArray()) { _, i ->
                chosen = names[i]
                pick.text = "دسته: $chosen"
            }.show().keep()
        }
        for (v in listOf<View>(name, amount, day, total, done, pick)) ui.spaced(box, v)
        val builder = AlertDialog.Builder(this).setTitle(if (old == null) "قسط جدید" else "ویرایش قسط")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("ذخیره") { _, _ ->
                val money = thousandsToToman(amount.text.toString())
                val due = latinDigits(day.text.toString()).toIntOrNull() ?: 0
                if (name.text.isBlank() || money <= 0 || due !in 1..31) {
                    toast("نام، مبلغ و روز را درست وارد کن.")
                } else {
                    store.putInstallment(Installment(old?.id ?: UUID.randomUUID().toString(),
                        name.text.toString().trim(), money, due, chosen, old?.paid ?: "",
                        latinDigits(total.text.toString()).toIntOrNull() ?: 0,
                        latinDigits(done.text.toString()).toIntOrNull() ?: 0))
                    askNotifications()
                    render()
                }
            }
            .setNegativeButton("انصراف", null)
        if (old != null) builder.setNeutralButton("حذف") { _, _ ->
            store.removeInstallment(old.id)
            render()
            offerUndo("قسط حذف شد") { store.putInstallment(old) }
        }
        builder.show().keep()
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFY)
        }
    }

    // ---------- طلب، بدهی و چک ----------
    private fun duesList() {
        val all = store.dues()
        val open = openDues(all)
        val summary = card()
        summary.addView(ui.text("باید بدهم: " + money(open.filter { it.owe }.sumOf { it.amount }) + " تومان",
            15f, R.color.expense, true))
        summary.addView(ui.text("باید بگیرم: " + money(open.filter { !it.owe }.sumOf { it.amount }) + " تومان",
            15f, R.color.income, true))
        ui.spaced(content, summary)
        ui.spaced(content, ui.button("＋ مورد جدید", R.color.accent, R.color.on_accent) { dueDialog(null) })
        if (open.isEmpty()) ui.spaced(content, ui.text(
            "بدهی، طلب یا چک را اضافه کن. برای موارد تاریخ‌دار، روز قبل و روز سررسید یادآوری می‌شود.",
            14f, R.color.muted))
        for (due in open) {
            val card = card()
            card.addView(ui.text(due.label, 16f, isBold = true))
            card.addView(ui.text(money(due.amount) + " تومان", 15f, if (due.owe) R.color.expense else R.color.income, true))
            card.addView(ui.text(dueStatus(due) + if (due.note.isEmpty()) "" else " · " + due.note, 13f,
                if (due.date.isNotEmpty() && due.date <= today()) R.color.expense else R.color.muted))
            val actions = ui.row()
            actions.addView(ui.button(if (due.cheque) "پاس شد" else "تسویه شد", R.color.accent, R.color.on_accent) {
                settleDialog(due)
            }, ui.weighted())
            actions.addView(ui.button("ویرایش") { dueDialog(due) }, ui.weighted())
            card.addView(actions)
            ui.spaced(content, card)
        }
        val done = all.filter { it.done }.takeLast(10).reversed()
        if (done.isNotEmpty()) ui.spaced(content, ui.text("تسویه‌شده‌های اخیر (لمس برای ویرایش)", 14f, R.color.muted, true), 12, 4)
        for (due in done) {
            val card = card()
            card.addView(ui.text(due.label + " · " + money(due.amount), 14f, R.color.muted))
            card.setOnClickListener { dueDialog(due) }
            ui.spaced(content, card, 2, 2)
        }
    }

    /** کادر مبلغ با نمایش تومان زیر آن */
    private fun moneyBox(box: LinearLayout, value: Long): EditText {
        val preview = ui.text(if (value > 0) money(value) + " تومان" else "", 13f, R.color.muted)
        val field = ui.input("مبلغ (سه صفر خودکار)", if (value > 0) toThousands(value) else "") {
            val n = thousandsToToman(it)
            preview.text = if (n > 0) money(n) + " تومان" else ""
        }
        field.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        ui.spaced(box, field)
        ui.spaced(box, preview, 0, 0)
        return field
    }

    private fun dialogBox() = ui.column().apply {
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(ui.dp(16), ui.dp(8), ui.dp(16), 0)
    }

    private fun dueDialog(old: Due?) {
        var owe = old?.owe ?: true
        var cheque = old?.cheque ?: false
        var due = old?.date ?: ""
        val box = dialogBox()
        lateinit var side: TextView
        lateinit var type: TextView
        lateinit var whenButton: TextView
        fun labels() {
            side.text = if (owe) "من باید بدهم (لمس = تغییر)" else "من باید بگیرم (لمس = تغییر)"
            type.text = if (cheque) "نوع: چک (لمس = تغییر)" else "نوع: حساب دستی (لمس = تغییر)"
            whenButton.text = "تاریخ سررسید: " + if (due.isEmpty()) "ندارد" else jalaliText(due)
        }
        side = ui.button("") { owe = !owe; labels() }
        type = ui.button("") { cheque = !cheque; labels() }
        whenButton = ui.button("") {
            val now = jalaliOf(today())
            val selected = jalaliOf(due.ifEmpty { today() })
            jalaliPicker(selected, minOf(selected.year, now.year - 1)..maxOf(selected.year, now.year + 3),
                { due = ""; labels() }) { y, m, d ->
                val iso = jalaliToIso(y, m, d)
                if (iso == null) toast("این تاریخ وجود ندارد.") else { due = iso; labels() }
            }
        }
        labels()
        ui.spaced(box, side)
        ui.spaced(box, type)
        val name = ui.input("نام طرف حساب", old?.name ?: "") {}
        ui.spaced(box, name)
        val amount = moneyBox(box, old?.amount ?: 0)
        ui.spaced(box, whenButton)
        val note = ui.input("توضیح، مثلاً شماره چک (اختیاری)", old?.note ?: "") {}
        ui.spaced(box, note)
        val builder = AlertDialog.Builder(this).setTitle(if (old == null) "مورد جدید" else "ویرایش")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("ذخیره", null)
            .setNegativeButton("انصراف", null)
        if (old != null) builder.setNeutralButton("حذف") { _, _ ->
            store.removeDue(old.id)
            render()
            offerUndo("حذف شد") { store.putDues(listOf(old)) }
        }
        val dialog = builder.show()
        dialog.keep()
        // با ورودی ناقص، پنجره باز می‌ماند تا نوشته‌ها از دست نرود
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value = thousandsToToman(amount.text.toString())
            when {
                name.text.isBlank() || value <= 0 -> toast("نام و مبلغ را وارد کن.")
                cheque && due.isEmpty() -> toast("برای چک تاریخ سررسید لازم است.")
                else -> {
                    store.putDues(listOf(Due(old?.id ?: UUID.randomUUID().toString(), name.text.toString().trim(),
                        value, owe, cheque, due, note.text.toString().trim(), old?.done ?: false)))
                    if (due.isNotEmpty()) askNotifications()
                    dialog.dismiss()
                    render()
                }
            }
        }
    }

    private fun settleDialog(due: Due) {
        val box = dialogBox()
        ui.spaced(box, ui.text("اگر فقط بخشی تسویه شده، مبلغ را کم کن.", 13f, R.color.muted))
        val amount = moneyBox(box, due.amount)
        val record = android.widget.CheckBox(this).apply {
            text = if (due.owe) "در خرج‌ها هم ثبت شود" else "در دریافتی‌ها هم ثبت شود"
            isChecked = true
        }
        ui.spaced(box, record)
        AlertDialog.Builder(this).setTitle(due.label).setView(box)
            .setPositiveButton("تأیید تسویه") { _, _ ->
                val value = minOf(thousandsToToman(amount.text.toString()), due.amount)
                if (value <= 0) toast("مبلغ درست نیست.") else finishDue(due, value, record.isChecked)
            }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun finishDue(due: Due, value: Long, record: Boolean) {
        val parts = settle(due, value, UUID.randomUUID().toString())
        store.putDues(parts)
        val entry = Entry(UUID.randomUUID().toString(), value, due.label,
            if (due.owe) "سایر" else "طلب برگشتی", !due.owe, today(), nowTime(), store.defaultAccount())
        if (record) store.put(entry)
        SpendWidget.refresh(this)
        render()
        offerUndo("تسویه ثبت شد") {
            for (part in parts) if (part.id != due.id) store.removeDue(part.id)
            store.putDues(listOf(due))
            if (record) store.remove(entry.id)
        }
    }

    // ---------- تنظیمات و پشتیبان ----------
    private fun section(name: String) =
        ui.spaced(content, ui.text(name, 14f, R.color.accent, true), 10, 2)

    /** دو دکمه کنار هم؛ اگر دومی نباشد جایش خالی می‌ماند */
    private fun pair(first: View, second: View?) {
        val line = ui.row()
        line.addView(first, ui.weighted())
        line.addView(second ?: Space(this), ui.weighted())
        ui.spaced(content, line, 0, 0)
    }

    private fun settingsScreen() {
        title("تنظیمات")
        val budget = store.budget()
        section("پول و برنامه‌ریزی")
        pair(ui.button(if (budget > 0) "بودجه ماهانه: " + money(budget) + " تومان"
            else "تعیین بودجه ماهانه") { budgetDialog() },
            ui.button("بودجه هر دسته") { go(LIMITS) })
        pair(ui.button("حساب‌ها و موجودی") { go(ACCOUNTS) }, ui.button("خرج‌های تکراری") { go(TEMPLATES) })
        pair(ui.button("دسته‌ها (کم و زیاد)") { go(CATS) }, null)

        section("قفل و پیامک")
        pair(ui.button(if (Lock.enabled(this)) "قفل اپ: روشن (لمس = خاموش)"
            else "قفل اپ: خاموش (لمس = روشن)") { toggleLock() },
            ui.button(if (SmsBank.enabled(this)) "پیامک بانک: روشن" else "پیامک بانک: خاموش") { toggleSms() })

        section("پشتیبان و خروجی")
        pair(ui.button("ذخیره فایل پشتیبان") {
            createDocument(REQUEST_SAVE_BACKUP, "application/json", "daftar-kharj-" + today() + ".json")
        }, ui.button("بازیابی از فایل") { openBackup() })
        pair(ui.button("کپی متن پشتیبان") { copyBackup() }, ui.button("بازیابی از متن") { restoreDialog() })
        ui.spaced(content, ui.text(AutoBackup.status(this), 13f, R.color.muted), 6, 2)
        ui.spaced(content, ui.button(if (AutoBackup.enabled(this)) "خاموش کردن پشتیبان خودکار"
            else "پشتیبان خودکار هفتگی: انتخاب پوشه") {
            if (AutoBackup.enabled(this)) {
                AutoBackup.disable(this)
                render()
            } else {
                try {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_FOLDER)
                } catch (e: ActivityNotFoundException) {
                    toast("انتخاب پوشه روی این گوشی ممکن نیست.")
                }
            }
        })
        pair(ui.button("خروجی اکسل (CSV)") { createDocument(REQUEST_CSV, "text/csv", "kharj.csv") }, null)
        ui.spaced(content, ui.text("اطلاعات فقط روی همین گوشی است و با حذف برنامه پاک می‌شود.", 13f, R.color.muted))
        ui.spaced(content, ui.button("درباره و تماس با ما") { aboutDialog() }, 12, 0)
        ui.spaced(content, ui.text("طراحی توسط امیرمحمد مردانی", 14f, R.color.fg, true)
            .apply { gravity = Gravity.CENTER }, 24, 4)
        ui.spaced(content, ui.text("فونت Vazirmatn با مجوز OFL", 11f, R.color.muted).apply { gravity = Gravity.CENTER })
    }

    private fun budgetDialog() {
        val old = store.budget()
        val field = ui.input("مبلغ (سه صفر خودکار)، خالی = بدون بودجه",
            if (old > 0) toThousands(old) else "") {}
        field.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val preview = ui.text(if (old > 0) money(old) + " تومان" else "", 14f, R.color.muted)
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val value = thousandsToToman(s.toString())
                preview.text = if (value > 0) money(value) + " تومان" else ""
            }
        })
        val box = ui.column().apply { setPadding(ui.dp(16), ui.dp(8), ui.dp(16), 0) }
        ui.spaced(box, field)
        ui.spaced(box, preview)
        AlertDialog.Builder(this).setTitle("بودجه ماهانه").setView(box)
            .setPositiveButton("ذخیره") { _, _ ->
                store.setBudget(thousandsToToman(field.text.toString()))
                SpendWidget.refresh(this)
                render()
            }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun catsScreen() {
        title("دسته‌ها")
        ui.spaced(content, ui.text("هر دسته‌ای را می‌شود حذف کرد (جز «سایر»). ثبت‌های قبلی همان دسته می‌مانند و در گزارش دیده می‌شوند.", 13f, R.color.muted))
        for (kind in listOf(false, true)) {
            val label = if (kind) "دریافتی" else "خرج"
            ui.spaced(content, ui.text("دسته‌های " + label, 14f, R.color.muted, true), 12, 4)
            val defaults = if (kind) INCOME_CATS else EXPENSE_CATS
            val hidden = store.hiddenCats(kind)
            for (name in store.cats(kind).filter { it != "سایر" }) {
                val row = card().apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(ui.text(name, 15f), LinearLayout.LayoutParams(0, WRAP, 1f))
                row.addView(ui.button("حذف", textColor = R.color.expense) {
                    val oldCustom = store.customCats(kind)
                    store.setCustomCats(kind, oldCustom - name)
                    if (name in defaults) store.setHiddenCats(kind, hidden + name)
                    render()
                    offerUndo("دسته حذف شد؛ ثبت‌های قبلی می‌مانند") {
                        store.setCustomCats(kind, oldCustom)
                        store.setHiddenCats(kind, hidden)
                    }
                })
                ui.spaced(content, row, 2, 2)
            }
            ui.spaced(content, ui.button("＋ دسته " + label) { catDialog(kind) })
            if (hidden.isNotEmpty()) ui.spaced(content, ui.button("برگرداندن دسته‌های حذف‌شده (" +
                faDigits("${hidden.size}") + ")") {
                store.setHiddenCats(kind, emptyList())
                render()
            })
        }
    }

    private fun catDialog(kind: Boolean) {
        val field = ui.input("نام دسته، تا ۲۰ حرف", "") {}
        AlertDialog.Builder(this).setTitle("دسته تازه").setView(field)
            .setPositiveButton("افزودن") { _, _ ->
                val name = cleanCatName(field.text.toString(), store.cats(kind))
                if (name == null) {
                    toast("نام خالی، تکراری یا خیلی بلند است.")
                } else {
                    store.setCustomCats(kind, store.customCats(kind) + name)
                    render()
                }
            }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun limitsScreen() {
        title("سقف دسته‌ها")
        ui.spaced(content, ui.text("دسته را لمس کن و سقف ماهانه بگذار. خالی = بدون سقف.", 13f, R.color.muted))
        val now = jalaliOf(today())
        val spent = sumByCat(monthExpenses(store.load(), now.year, now.month))
        val limits = store.catBudgets()
        for (name in store.cats(false)) {
            val limit = limits[name] ?: 0
            val used = spent[name] ?: 0
            val card = card()
            card.addView(ui.text(name, 15f, isBold = true))
            card.addView(ui.text(if (limit > 0) money(used) + " از " + money(limit) + " این ماه"
                else "بدون سقف · این ماه " + money(used), 13f, if (limit in 1 until used) R.color.expense else R.color.muted))
            card.setOnClickListener { limitDialog(name, limit) }
            ui.spaced(content, card, 2, 2)
        }
    }

    private fun limitDialog(name: String, old: Long) {
        val box = dialogBox()
        val field = moneyBox(box, old)
        AlertDialog.Builder(this).setTitle("سقف ماهانه " + name).setView(box)
            .setPositiveButton("ذخیره") { _, _ ->
                store.setCatBudget(name, thousandsToToman(field.text.toString()))
                render()
            }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun templatesScreen() {
        title("خرج‌های تکراری")
        ui.spaced(content, ui.text("اجاره، شارژ و مانند آن را یک بار تعریف کن؛ در صفحه اصلی با یک لمس ثبت می‌شود.",
            13f, R.color.muted))
        for (t in store.templates()) {
            val card = card()
            card.addView(ui.text(t.name, 15f, isBold = true))
            card.addView(ui.text(money(t.amount) + " تومان · " + t.cat + " · لمس برای ویرایش", 13f, R.color.muted))
            card.setOnClickListener { templateDialog(t) }
            ui.spaced(content, card, 2, 2)
        }
        ui.spaced(content, ui.button("＋ خرج تکراری", R.color.accent, R.color.on_accent) { templateDialog(null) })
    }

    private fun templateDialog(old: Template?) {
        val box = dialogBox()
        val name = ui.input("نام، مثلاً اجاره", old?.name ?: "") {}
        ui.spaced(box, name)
        val amount = moneyBox(box, old?.amount ?: 0)
        var chosen = old?.cat ?: "قبض و اجاره"
        lateinit var pick: TextView
        pick = ui.button("دسته: $chosen") {
            val names = store.cats(false)
            AlertDialog.Builder(this).setItems(names.toTypedArray()) { _, i ->
                chosen = names[i]
                pick.text = "دسته: $chosen"
            }.show().keep()
        }
        ui.spaced(box, pick)
        val builder = AlertDialog.Builder(this).setTitle(if (old == null) "خرج تکراری" else "ویرایش")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("ذخیره", null)
            .setNegativeButton("انصراف", null)
        if (old != null) builder.setNeutralButton("حذف") { _, _ ->
            store.removeTemplate(old.id)
            render()
            offerUndo("حذف شد") { store.putTemplate(old) }
        }
        val dialog = builder.show()
        dialog.keep()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value = thousandsToToman(amount.text.toString())
            if (name.text.isBlank() || value <= 0) {
                toast("نام و مبلغ را وارد کن.")
            } else {
                store.putTemplate(Template(old?.id ?: UUID.randomUUID().toString(), name.text.toString().trim(),
                    value, chosen))
                dialog.dismiss()
                render()
            }
        }
    }

    private fun accountsScreen() {
        title("حساب‌ها")
        val items = store.load()
        val accounts = store.accounts()
        if (accounts.isEmpty()) {
            ui.spaced(content, ui.text("نقد و هر کارت را با موجودی امروزش اضافه کن. ثبت‌های از این به بعد از موجودی کم یا به آن اضافه می‌شوند؛ ثبت‌های قبلی حساب نمی‌شوند.",
                13f, R.color.muted))
        } else {
            val total = accounts.sumOf { accountBalance(it, items) }
            ui.spaced(content, ui.text("جمع موجودی: " + signedMoney(total) + " تومان", 16f, isBold = true))
        }
        val default = store.defaultAccount()
        for (a in accounts) {
            val balance = accountBalance(a, items)
            val card = card()
            card.addView(ui.text(a.name + if (a.id == default) " (پیش‌فرض)" else "", 15f, isBold = true))
            card.addView(ui.text(signedMoney(balance) + " تومان · لمس برای ویرایش", 14f,
                if (balance < 0) R.color.expense else R.color.muted))
            card.setOnClickListener { accountDialog(a) }
            ui.spaced(content, card, 2, 2)
        }
        ui.spaced(content, ui.button("＋ حساب", R.color.accent, R.color.on_accent) { accountDialog(null) })
        if (accounts.size > 1) ui.spaced(content, ui.button("جابه‌جایی بین حساب‌ها") { transferDialog() })
    }

    private fun accountDialog(old: Account?) {
        val box = dialogBox()
        val name = ui.input("نام، مثلاً نقد یا کارت ملت", old?.name ?: "") {}
        ui.spaced(box, name)
        ui.spaced(box, ui.text(if (old == null) "موجودی امروز (خالی = صفر)"
            else "موجودی تازه (خالی = بدون تغییر). الان: " + signedMoney(accountBalance(old, store.load())), 13f,
            R.color.muted), 4, 0)
        val amount = moneyBox(box, 0)
        val main = android.widget.CheckBox(this).apply {
            text = "پیش‌فرض برای ثبت‌ها"
            isChecked = old == null && store.accounts().isEmpty() || old != null && old.id == store.defaultAccount()
        }
        ui.spaced(box, main)
        val builder = AlertDialog.Builder(this).setTitle(if (old == null) "حساب تازه" else "ویرایش حساب")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("ذخیره", null)
            .setNegativeButton("انصراف", null)
        if (old != null) builder.setNeutralButton("حذف") { _, _ ->
            val default = store.defaultAccount()
            store.removeAccount(old.id)
            render()
            offerUndo("حساب حذف شد؛ ثبت‌ها می‌مانند") {
                store.putAccounts(listOf(old))
                store.setDefaultAccount(default)
            }
        }
        val dialog = builder.show()
        dialog.keep()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (name.text.isBlank()) {
                toast("نام حساب را وارد کن.")
            } else {
                var a = Account(old?.id ?: UUID.randomUUID().toString(), name.text.toString().trim(), old?.opening ?: 0)
                if (amount.text.isNotBlank())
                    a = withBalance(a, thousandsToToman(amount.text.toString()), store.load())
                store.putAccounts(listOf(a))
                if (main.isChecked) store.setDefaultAccount(a.id)
                dialog.dismiss()
                render()
            }
        }
    }

    private fun transferDialog() {
        val accounts = store.accounts()
        if (accounts.size < 2) return
        var from = accounts[0]
        var to = accounts[1]
        val box = dialogBox()
        lateinit var fromButton: TextView
        lateinit var toButton: TextView
        fun labels() {
            fromButton.text = "از: " + from.name
            toButton.text = "به: " + to.name
        }
        fun choose(done: (Account) -> Unit) {
            AlertDialog.Builder(this).setItems(accounts.map { it.name }.toTypedArray()) { _, i ->
                done(accounts[i])
                labels()
            }.show().keep()
        }
        fromButton = ui.button("") { choose { from = it } }
        toButton = ui.button("") { choose { to = it } }
        labels()
        ui.spaced(box, fromButton)
        ui.spaced(box, toButton)
        val amount = moneyBox(box, 0)
        AlertDialog.Builder(this).setTitle("جابه‌جایی").setView(box)
            .setPositiveButton("ذخیره") { _, _ ->
                val value = thousandsToToman(amount.text.toString())
                if (value <= 0 || from.id == to.id) {
                    toast("دو حساب متفاوت و مبلغ را انتخاب کن.")
                } else {
                    val before = listOf(from, to)
                    store.putAccounts(transfer(from, to, value))
                    render()
                    offerUndo("جابه‌جا شد: " + money(value)) { store.putAccounts(before) }
                }
            }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun toggleSms() {
        if (SmsBank.enabled(this)) {
            SmsBank.setEnabled(this, false)
            render()
            return
        }
        AlertDialog.Builder(this).setTitle("ثبت از پیامک بانک")
            .setMessage("اپ از این به بعد پیامک‌های تازه را می‌بیند. اگر تراکنش بانکی باشد اعلان می‌دهد و تا تأیید نکنی چیزی ثبت نمی‌شود. پیامک‌های قبلی خوانده نمی‌شوند، متن پیامک ذخیره نمی‌شود و چیزی جایی فرستاده نمی‌شود.")
            .setPositiveButton("ادامه") { _, _ ->
                val wanted = mutableListOf(Manifest.permission.RECEIVE_SMS)
                if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
                requestPermissions(wanted.toTypedArray(), REQUEST_SMS)
            }
            .setNegativeButton("انصراف", null).show().keep()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_SMS) return
        if (SmsBank.allowed(this)) {
            SmsBank.setEnabled(this, true)
            render()
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled())
                toast("اعلان اپ را هم از تنظیمات گوشی روشن کن.")
            return
        }
        AlertDialog.Builder(this).setTitle("اجازه پیامک داده نشد")
            .setMessage("برای اپی که از بازار نصب نشده، اندروید ممکن است این اجازه را ببندد. یک بار این کار را بکن: در صفحه‌ای که باز می‌شود، منوی سه‌نقطه بالا ← «Allow restricted settings». بعد Permissions ← SMS ← Allow. اگر منوی سه‌نقطه نبود، همین‌جا Permissions را باز کن. بعد برگرد و دوباره «پیامک بانک» را روشن کن.")
            .setPositiveButton("تنظیمات اپ") { _, _ ->
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                } catch (e: ActivityNotFoundException) {
                    toast("تنظیمات باز نشد.")
                }
            }
            .setNegativeButton("بستن", null).show().keep()
    }

    private fun aboutDialog() {
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        AlertDialog.Builder(this).setTitle("دفتر خرج " + faDigits(version ?: ""))
            .setMessage("طراحی و توسعه: امیرمحمد مردانی\n\nایمیل: amirmohammadmhd08@gmail.com\nتلفن: 09134852710\n\nاطلاعات شما فقط روی همین گوشی می‌ماند و چیزی به اینترنت فرستاده نمی‌شود.")
            .setPositiveButton("ارسال ایمیل") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:amirmohammadmhd08@gmail.com")))
                } catch (e: ActivityNotFoundException) {
                    toast("برنامه ایمیل پیدا نشد.")
                }
            }
            .setNeutralButton("تماس") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:09134852710")))
                } catch (e: ActivityNotFoundException) {
                    toast("برنامه تماس پیدا نشد.")
                }
            }
            .setNegativeButton("بستن", null).show().keep()
    }

    private fun toggleLock() {
        if (!Lock.available(this)) return toast("اول در تنظیمات گوشی رمز، الگو یا اثر انگشت بگذار.")
        val turnOn = !Lock.enabled(this)
        // برای روشن و خاموش کردن، باید قفل گوشی را وارد کرد
        Lock.authenticate(this) { ok ->
            if (ok) {
                Lock.setEnabled(this, turnOn)
                if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!turnOn)
                SpendWidget.refresh(this)
                render()
            }
        }
    }

    private fun createDocument(request: Int, type: String, name: String) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type).putExtra(Intent.EXTRA_TITLE, name)
        try {
            startActivityForResult(intent, request)
        } catch (e: ActivityNotFoundException) {
            toast("برنامه‌ای برای ذخیره فایل پیدا نشد.")
        }
    }

    private fun openBackup() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        try {
            startActivityForResult(intent, REQUEST_OPEN_BACKUP)
        } catch (e: ActivityNotFoundException) {
            toast("برنامه‌ای برای باز کردن فایل پیدا نشد.")
        }
    }

    private fun copyBackup() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("daftar-kharj", store.fullBackup()))
        toast("کپی شد. جای امنی نگه دار.")
    }

    private fun restoreDialog() {
        val field = ui.input("متن پشتیبان را اینجا بچسبان", "") {}.apply { maxLines = 6 }
        AlertDialog.Builder(this).setTitle("بازیابی").setView(field)
            .setPositiveButton("بازیابی") { _, _ -> restore(field.text.toString()) }
            .setNegativeButton("انصراف", null).show().keep()
    }

    private fun restore(text: String) {
        try {
            val count = store.restore(text)
            SpendWidget.refresh(this)
            render()
            toast(faDigits("$count") + " مورد بازیابی شد.")
        } catch (e: Exception) {
            toast("پشتیبان درست نیست.")
        }
    }

    private fun csv(): String {
        fun quote(v: String): String {
            val safe = if (v.isNotEmpty() && v[0] in "=+-@") "'$v" else v
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
        val header = listOf("تاریخ میلادی", "تاریخ شمسی", "ساعت", "نوع", "دسته", "توضیح", "مبلغ (تومان)", "حساب")
        val names = store.accounts().associate { it.id to it.name }
        val rows = store.load().map {
            listOf(it.date, jalaliText(it.date), it.time, if (it.income) "دریافتی" else "خرج",
                it.cat, it.title, it.amount.toString(), names[it.account] ?: "")
        }
        return "﻿" + (listOf(header) + rows).joinToString("\n") { r -> r.joinToString(",") { quote(it) } }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == Lock.REQUEST) {
            Lock.finish(resultCode == RESULT_OK)
            return
        }
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == REQUEST_SPEECH) {
            val heard = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            fillFromText(heard)
            return
        }
        val uri = data.data ?: return
        if (requestCode == REQUEST_FOLDER) {
            val ok = AutoBackup.enable(this, uri)
            render()
            toast(if (ok) "پشتیبان ذخیره شد و هر هفته تازه می‌شود." else "در این پوشه ذخیره نشد.")
            return
        }
        if (requestCode == REQUEST_PDF) return savePdf(uri)
        try {
            if (requestCode == REQUEST_OPEN_BACKUP) {
                val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                if (text != null) restore(text)
            } else {
                val body = if (requestCode == REQUEST_CSV) csv() else store.fullBackup()
                val stream = contentResolver.openOutputStream(uri) ?: return toast("ذخیره نشد.")
                stream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                toast("فایل ذخیره شد.")
            }
        } catch (e: Exception) {
            toast("کار با فایل ممکن نشد.")
        }
    }

    // ---------- ابزار ----------
    private fun sameMonth(e: Entry, year: Int, month: Int): Boolean {
        val j = jalaliOf(e.date)
        return j.year == year && j.month == month
    }

    private fun card() = ui.column().apply {
        background = ui.rounded(R.color.card)
        setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10))
    }

    private fun toThousands(toman: Long): String =
        java.math.BigDecimal.valueOf(toman, 3).stripTrailingZeros().toPlainString()

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
