package ir.daftarkharj.app

// منطق خالص اپ (بدون وابستگی به اندروید)

data class Entry(
    val id: String,
    val amount: Long,      // تومان
    val title: String,
    val cat: String,
    val income: Boolean,
    val date: String,      // میلادی yyyy-MM-dd
    val time: String,      // HH:mm
    val account: String = "" // شناسه حساب، یا خالی
)

data class Parsed(
    val amount: Long,
    val title: String,
    val income: Boolean? = null,
    val date: String? = null,
    val time: String? = null
)

val EXPENSE_CATS = listOf("خوراک", "رفت‌وآمد", "خرید", "قبض و اجاره", "درمان", "تفریح",
    "اسنپ‌پی", "دیجی‌پی", "کارت به کارت", "سایر")
val INCOME_CATS = listOf("حقوق", "فروش", "طلب برگشتی", "کارت به کارت", "سایر")
private val ICONS = mapOf("خوراک" to "🍞", "رفت‌وآمد" to "🚕", "خرید" to "🛍️", "قبض و اجاره" to "🧾",
    "درمان" to "💊", "تفریح" to "🎬", "اسنپ‌پی" to "💳", "دیجی‌پی" to "💰", "کارت به کارت" to "🔁",
    "حقوق" to "💼", "فروش" to "🏷️", "طلب برگشتی" to "🤝")

fun iconOf(cat: String) = ICONS[cat] ?: "📦"

fun latinDigits(s: String) = buildString {
    for (c in s) append(when (c) { in '۰'..'۹' -> '0' + (c - '۰'); in '٠'..'٩' -> '0' + (c - '٠'); else -> c })
}

fun faDigits(s: String) = buildString { for (c in s) append(if (c in '0'..'9') '۰' + (c - '0') else c) }

fun money(n: Long): String {
    val d = Math.abs(n).toString().reversed().chunked(3).joinToString("٬").reversed()
    return (if (n < 0) "منفی " else "") + faDigits(d)
}

/** عدد کادر مبلغ بر حسب هزار تومان است: «۵۰» یعنی ۵۰٬۰۰۰ */
fun thousandsToToman(input: String): Long {
    var text = latinDigits(input).trim().replace('٫', '.').replace('/', '.')
    // ویرگول با یک یا دو رقم بعدش اعشار است (12,5)؛ وگرنه جداکننده هزارگان
    if (text.matches(Regex("\\d+[,،]\\d{1,2}"))) text = text.replace(',', '.').replace('،', '.')
    val clean = text.filter { it.isDigit() || it == '.' }
    val v = clean.toDoubleOrNull() ?: return 0
    return if (v > 1e10) 0 else Math.round(v * 1000)
}

/** مبلغ‌های از این به بالا پیش از ثبت تأیید می‌خواهند (معمولاً یعنی سه صفر اضافه تایپ شده) */
const val CONFIRM_FROM = 10_000_000L

// ---------- تاریخ شمسی ----------
data class Jalali(val year: Int, val month: Int, val day: Int)

private val MONTHS = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")

fun toJalali(gy: Int, gm: Int, gd: Int): Jalali {
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1]
    var jy = -1595 + 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
        jy += (days - 1) / 365
        days = (days - 1) % 365
    }
    return if (days < 186) Jalali(jy, 1 + days / 31, 1 + days % 31)
    else Jalali(jy, 7 + (days - 186) / 30, 1 + (days - 186) % 30)
}

fun jalaliOf(iso: String): Jalali {
    val (y, m, d) = iso.split("-").map { it.toInt() }
    return toJalali(y, m, d)
}

fun jalaliText(iso: String): String {
    val j = jalaliOf(iso)
    return faDigits("${j.day} ${MONTHS[j.month - 1]} ${j.year}")
}

/** تاریخ میلادیِ معادل ماه/روز شمسی، با جستجو در حوالی امروز */
fun fromJalali(year: Int?, month: Int, day: Int, today: String): String? {
    var (y, m, d) = today.split("-").map { it.toInt() }
    repeat(800) {
        val j = toJalali(y, m, d)
        if (j.month == month && j.day == day && (year == null || j.year % 100 == year % 100))
            return "%04d-%02d-%02d".format(java.util.Locale.US, y, m, d)
        d--
        if (d == 0) {
            m--
            if (m == 0) { m = 12; y-- }
            val leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
            d = intArrayOf(31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[m - 1]
        }
    }
    return null
}

// ---------- متن گفتاری و پیامک بانک ----------
private val WORDS = mapOf("یک" to 1, "یه" to 1, "دو" to 2, "سه" to 3, "چهار" to 4, "پنج" to 5, "شش" to 6,
    "شیش" to 6, "هفت" to 7, "هشت" to 8, "نه" to 9, "ده" to 10, "یازده" to 11, "دوازده" to 12,
    "سیزده" to 13, "چهارده" to 14, "پانزده" to 15, "پونزده" to 15, "شانزده" to 16, "شونزده" to 16,
    "هفده" to 17, "هجده" to 18, "هیجده" to 18, "نوزده" to 19, "بیست" to 20, "سی" to 30, "چهل" to 40,
    "پنجاه" to 50, "شصت" to 60, "هفتاد" to 70, "هشتاد" to 80, "نود" to 90, "صد" to 100, "یکصد" to 100,
    "دویست" to 200, "سیصد" to 300, "چهارصد" to 400, "پانصد" to 500, "پونصد" to 500, "ششصد" to 600,
    "شیشصد" to 600, "هفتصد" to 700, "هشتصد" to 800, "نهصد" to 900)

private fun normalize(s: String) = latinDigits(s).replace('ي', 'ی').replace('ك', 'ک').replace(Regex("[,٬،]"), "")

fun parseSpoken(text: String): Parsed? {
    var total = 0.0
    var cur = 0.0
    var scaled = false
    var found = false
    val rest = mutableListOf<String>()
    for (w in normalize(text).split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        val number = if (w.matches(Regex("\\d+(\\.\\d+)?"))) w.toDouble() else WORDS[w]?.toDouble()
        if (number != null) {
            cur += number; found = true
        } else if (w == "هزار" || w == "میلیون") {
            total += (if (cur == 0.0) 1.0 else cur) * (if (w == "هزار") 1e3 else 1e6)
            cur = 0.0; scaled = true; found = true
        } else if (w == "و" && found) {
            continue
        } else if (w !in listOf("تومان", "تومن", "تا")) {
            rest.add(w)
        }
    }
    if (!found) return null
    var n = total + cur
    if (!scaled && n < 1000) n *= 1000
    return Parsed(Math.round(n), rest.joinToString(" "))
}

/** مبلغ پیامک بانک ریال فرض می‌شود، مگر نوشته باشد تومان */
fun parseSms(raw: String, today: String): Parsed? {
    parseBank(raw, today)?.let { return it }
    val t = normalize(raw)
    if (!Regex("برداشت|خرید|مبلغ|انتقال|مانده|حساب|کارت|واریز").containsMatchIn(t) ||
        !Regex("\\d{4}").containsMatchIn(t)) return null
    val lines = t.split("\n").filterNot { Regex("مانده|موجودی").containsMatchIn(it) }
    val deposit = lines.firstOrNull { Regex("واریز|\\d\\s*\\+|\\+\\s*\\d").containsMatchIn(it) }
    var amount = 0L
    var unit = ""
    for (line in if (deposit != null) listOf(deposit) else lines) {
        val m = (if (deposit != null) Regex("(\\d{4,})\\s*(تومان|ریال)?").find(line) else null)
            ?: Regex("(?:برداشت|خرید|مبلغ|انتقال)[^\\d]*?(\\d{4,})\\s*(تومان|ریال)?").find(line)
            ?: Regex("(?:^|[\\s:])-\\s*(\\d{4,})").find(line)
            ?: Regex("(\\d{4,})\\s*-(?!\\d)").find(line)
        if (m != null) {
            amount = m.groupValues[1].toLongOrNull() ?: 0
            unit = m.groupValues.getOrElse(2) { "" }
            break
        }
    }
    val time = Regex("(?<!\\d)([01]?\\d|2[0-3]):([0-5]\\d)").find(t)
        ?.let { it.groupValues[1].padStart(2, '0') + ":" + it.groupValues[2] }
    val date = Regex("(?<![\\d/])(?:(1[34]\\d\\d|0\\d)/)?(0?[1-9]|1[0-2])/(0?[1-9]|[12]\\d|3[01])(?![\\d/])").find(t)
        ?.let { fromJalali(it.groupValues[1].toIntOrNull(), it.groupValues[2].toInt(), it.groupValues[3].toInt(), today) }
    val title = when {
        deposit != null -> "واریز بانکی"
        t.contains("خرید") -> "خرید با کارت"
        else -> "برداشت بانکی"
    }
    return Parsed(if (unit == "تومان") amount else Math.round(amount / 10.0), title, deposit != null, date, time)
}

fun looksLikeIncome(title: String) = Regex("دریافتی|واریز|حقوق گرفتم|فروختم").containsMatchIn(title)

fun guessCategory(title: String, income: Boolean): String {
    fun has(p: String) = Regex(p).containsMatchIn(title)
    if (income) return when {
        has("کارت[\\s\u200c]*به[\\s\u200c]*کارت") -> "کارت به کارت"
        has("حقوق") -> "حقوق"
        has("فروش|فروخت") -> "فروش"
        has("طلب") -> "طلب برگشتی"
        else -> "سایر"
    }
    return when {
        has("اسنپ[\\s\\u200c]*پی") -> "اسنپ‌پی"
        has("دیجی[\\s\\u200c]*پی") -> "دیجی‌پی"
        has("کارت[\\s\u200c]*به[\\s\u200c]*کارت") -> "کارت به کارت"
        has("تاکسی|اسنپ|مترو|اتوبوس|بنزین") -> "رفت‌وآمد"
        has("نان|ناهار|شام|صبحانه|میوه|غذا|رستوران|قهوه") -> "خوراک"
        has("قبض|اجاره|شارژ") -> "قبض و اجاره"
        has("دارو|دکتر") -> "درمان"
        has("سینما|تفریح") -> "تفریح"
        has("خرید|لباس") -> "خرید"
        else -> "سایر"
    }
}

// ---------- ماه، مرتب‌سازی دسته‌ها و قسط ----------
data class Installment(
    val id: String,
    val name: String,
    val amount: Long,
    val day: Int,          // روز ماه شمسی ۱ تا ۳۱
    val cat: String,
    val paid: String = "", // آخرین ماه پرداخت‌شده «سال/ماه»
    val total: Int = 0,    // تعداد کل اقساط؛ صفر یعنی بدون پایان
    val done: Int = 0      // تعداد پرداخت‌شده
) {
    val finished get() = total > 0 && done >= total
}

fun monthName(month: Int) = MONTHS[month - 1]

fun monthKey(j: Jalali) = "${j.year}/${j.month}"

/** جابه‌جایی ماه شمسی به عقب یا جلو */
fun shiftMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
    val total = year * 12 + (month - 1) + delta
    return total / 12 to total % 12 + 1
}

/** دسته‌ها بر اساس بیشترین استفاده؛ در تساوی ترتیب اصلی حفظ می‌شود */
fun orderedCats(all: List<String>, used: List<String>): List<String> {
    val count = used.groupingBy { it }.eachCount()
    return all.sortedByDescending { count[it] ?: 0 }
}

/** آیا سررسید قسط در این تاریخ است؟ روز ۳۱ در ماه کوتاه، روز آخر حساب می‌شود */
fun fallsOn(day: Int, date: Jalali, next: Jalali) = date.day == day || (day > date.day && next.day == 1)

fun needsReminder(i: Installment, today: Jalali, tomorrow: Jalali, afterTomorrow: Jalali): Boolean =
    !i.finished && ((fallsOn(i.day, today, tomorrow) && !paidThrough(i, today)) ||
        (fallsOn(i.day, tomorrow, afterTomorrow) && !paidThrough(i, tomorrow)))

/** آیا قسط ماهِ این تاریخ (یا ماهی بعد از آن) پرداخت شده است */
fun paidThrough(i: Installment, date: Jalali): Boolean {
    val parts = i.paid.split("/").mapNotNull { it.toIntOrNull() }
    return parts.size == 2 && parts[0] * 12 + parts[1] >= date.year * 12 + date.month
}

/**
 * سررسید ماه بعد اگر تا سه روز دیگر باشد و هنوز پرداخت نشده باشد.
 * upcoming: تاریخ‌های فردا تا چهار روز بعد
 */
fun earlyDue(i: Installment, today: Jalali, upcoming: List<Jalali>): Jalali? =
    (0 until minOf(3, upcoming.size - 1)).map { upcoming[it] to upcoming[it + 1] }
        .firstOrNull { (date, next) -> date.month != today.month && fallsOn(i.day, date, next) && !paidThrough(i, date) }
        ?.first

// ---------- دسته‌های دلخواه، بودجه و مقایسه ----------
/** دسته‌های اصلی و دلخواه؛ «سایر» همیشه آخر است */
fun mergeCats(defaults: List<String>, custom: List<String>): List<String> =
    (defaults.filter { it != "سایر" } + custom).distinct() + "سایر"

/** نام مرتب‌شده دسته تازه، یا null اگر خالی، خیلی بلند یا تکراری باشد */
fun cleanCatName(raw: String, existing: List<String>): String? {
    val name = raw.trim().replace(Regex("\\s+"), " ")
    return name.takeIf { it.isNotEmpty() && it.length <= 20 && it !in existing }
}

/**
 * خرج ماه انتخابی و ماه قبلش. اگر upToDay داده شود (ماه جاری)،
 * از ماه قبل هم فقط تا همان روز حساب می‌شود.
 */
fun monthExpenses(items: List<Entry>, year: Int, month: Int, upToDay: Int? = null): List<Entry> =
    items.filter {
        if (it.income) return@filter false
        val j = jalaliOf(it.date)
        j.year == year && j.month == month && (upToDay == null || j.day <= upToDay)
    }

fun sumByCat(items: List<Entry>): Map<String, Long> =
    items.groupBy { it.cat }.mapValues { g -> g.value.sumOf { it.amount } }

/** بیشترین تغییر دسته‌ها نسبت به ماه قبل (مثبت یعنی بیشتر خرج شده) */
fun catChanges(now: List<Entry>, before: List<Entry>, limit: Int = 3): List<Pair<String, Long>> {
    val a = sumByCat(now)
    val b = sumByCat(before)
    return (a.keys + b.keys).map { it to (a[it] ?: 0L) - (b[it] ?: 0L) }
        .filter { it.second != 0L }.sortedByDescending { Math.abs(it.second) }.take(limit)
}

/** جستجو در توضیح و دسته؛ تازه‌ترها اول. ارقام و «ی/ک» عربی یکی حساب می‌شوند */
fun searchEntries(items: List<Entry>, query: String): List<Entry> {
    fun plain(s: String) = latinDigits(s).replace('ي', 'ی').replace('ك', 'ک').lowercase()
    val q = plain(query.trim())
    return items.filter { plain(it.title).contains(q) || plain(it.cat).contains(q) }
        .sortedByDescending { it.date + it.time }
}

// ---------- طلب، بدهی و چک ----------
data class Due(
    val id: String,
    val name: String,          // طرف حساب
    val amount: Long,          // مانده به تومان (برای تسویه‌شده: مبلغ تسویه)
    val owe: Boolean,          // true: من بدهکارم، false: طلب دارم
    val cheque: Boolean = false,
    val date: String = "",     // سررسید میلادی، یا خالی
    val note: String = "",
    val done: Boolean = false
) {
    val label get() = if (cheque) (if (owe) "چک من به " else "چک دریافتی از ") + name
        else (if (owe) "بدهی به " else "طلب از ") + name
}

/** تسویه همه یا بخشی از مانده. خروجی: موارد تازه‌ای که باید ذخیره شوند */
fun settle(due: Due, paid: Long, partId: String): List<Due> =
    if (paid >= due.amount) listOf(due.copy(done = true))
    else listOf(due.copy(amount = due.amount - paid), due.copy(id = partId, amount = paid, done = true))

/** باز و دارای تاریخ، سررسید امروز یا فردا */
fun dueSoon(list: List<Due>, today: String, tomorrow: String): List<Due> =
    list.filter { !it.done && (it.date == today || it.date == tomorrow) }

/** موارد باز: تاریخ‌دارها به ترتیب سررسید، بعد بی‌تاریخ‌ها */
fun openDues(list: List<Due>): List<Due> =
    list.filter { !it.done }.sortedBy { it.date.ifEmpty { "9999" } }

/** تاریخ میلادیِ سال/ماه/روز شمسی (گذشته یا آینده)؛ تاریخ ناموجود: null */
fun jalaliToIso(year: Int, month: Int, day: Int): String? {
    var y = year + 621
    var m = 3
    var d = 1
    repeat(430) {
        val j = toJalali(y, m, d)
        if (j.year == year && j.month == month && j.day == day)
            return "%04d-%02d-%02d".format(java.util.Locale.US, y, m, d)
        val leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
        d++
        if (d > intArrayOf(31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[m - 1]) {
            d = 1
            m++
            if (m > 12) { m = 1; y++ }
        }
    }
    return null
}

// ---------- بودجه دسته‌ها و خرج‌های تکراری ----------
data class Template(val id: String, val name: String, val amount: Long, val cat: String)

data class CatBudget(val cat: String, val spent: Long, val budget: Long) {
    val over get() = spent > budget
    val near get() = !over && spent * 100 >= budget * 80
}

/** وضعیت دسته‌هایی که سقف دارند، پرمصرف‌ترها (نسبت به سقف) اول */
fun catBudgets(monthItems: List<Entry>, budgets: Map<String, Long>): List<CatBudget> {
    val sums = sumByCat(monthItems.filter { !it.income })
    return budgets.filter { it.value > 0 }.map { CatBudget(it.key, sums[it.key] ?: 0L, it.value) }
        .sortedByDescending { it.spent.toDouble() / it.budget }
}

/** پیام‌هایی برای سقف‌هایی که همین تغییر از آن‌ها رد کرده است */
fun budgetAlerts(before: List<Entry>, after: List<Entry>, year: Int, month: Int,
                 total: Long, cats: Map<String, Long>): List<String> {
    val old = monthExpenses(before, year, month)
    val new = monthExpenses(after, year, month)
    fun crossed(limit: Long, cat: String?): Boolean {
        fun sum(list: List<Entry>) = list.filter { cat == null || it.cat == cat }.sumOf { it.amount }
        return limit > 0 && sum(old) <= limit && sum(new) > limit
    }
    val alerts = mutableListOf<String>()
    if (crossed(total, null)) alerts.add("از بودجه این ماه رد شدی.")
    for ((cat, limit) in cats) if (crossed(limit, cat)) alerts.add("از سقف «" + cat + "» رد شدی.")
    return alerts
}

/** آیا این خرج تکراری در این ماه / امروز ثبت شده است */
fun doneThisMonth(items: List<Entry>, t: Template, year: Int, month: Int): Boolean =
    monthExpenses(items, year, month).any { it.cat == t.cat && it.title == t.name }

fun doneOn(items: List<Entry>, t: Template, date: String): Boolean =
    items.any { !it.income && it.date == date && it.cat == t.cat && it.title == t.name }

// ---------- روند چند ماه ----------
data class MonthTotal(val year: Int, val month: Int, val spent: Long, val got: Long)

/** جمع خرج و دریافتی چند ماه پشت سر هم که به ماه داده‌شده ختم می‌شوند؛ قدیمی‌تر اول */
fun monthTotals(items: List<Entry>, year: Int, month: Int, count: Int = 6): List<MonthTotal> {
    val grouped = items.groupBy { val j = jalaliOf(it.date); j.year to j.month }
    return (count - 1 downTo 0).map { back ->
        val key = shiftMonth(year, month, -back)
        val list = grouped[key.first to key.second].orEmpty()
        MonthTotal(key.first, key.second, list.filter { !it.income }.sumOf { it.amount },
            list.filter { it.income }.sumOf { it.amount })
    }
}

// ---------- حساب‌ها ----------
/** opening: موجودی پایه؛ ثبت‌های همان حساب روی آن حساب می‌شوند */
data class Account(val id: String, val name: String, val opening: Long)

private fun net(id: String, items: List<Entry>) =
    items.filter { it.account == id }.sumOf { if (it.income) it.amount else -it.amount }

fun accountBalance(a: Account, items: List<Entry>): Long = a.opening + net(a.id, items)

/** حساب با موجودی پایه‌ای که مانده امروزش برابر balance شود */
fun withBalance(a: Account, balance: Long, items: List<Entry>) = a.copy(opening = balance - net(a.id, items))

/** جابه‌جایی پول؛ خرج یا دریافتی حساب نمی‌شود */
fun transfer(from: Account, to: Account, amount: Long): List<Account> =
    listOf(from.copy(opening = from.opening - amount), to.copy(opening = to.opening + amount))

fun signedMoney(value: Long): String = if (value < 0) "−" + money(-value) else money(value)

// ---------- پیامک تراکنش بانک ----------
/**
 * فقط پیامکی که هم مبلغ تراکنش و هم «مانده/موجودی» دارد.
 * پیامک رمز و کد تأیید هرگز خوانده نمی‌شود.
 */
fun parseBank(raw: String, today: String): Parsed? {
    val t = normalize(raw.replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), ""))
        .replace('٬', ',').replace('−', '-').replace("\r", "")
    if (Regex("رمز|کد ?تا[یأ]ید|کد ?فعال|کلمه ?عبور|OTP", RegexOption.IGNORE_CASE).containsMatchIn(t)) return null
    val balance = Regex("(?:مانده|موجودی)(?:[ \t]*(?:کارت|حساب|فعلی))?\\s*:?\\s*[+-]?[ \t]*\\d[\\d,]*" +
        "[ \t]*[+-]?[ \t]*(?:ریال|تومان)?")
    if (!balance.containsMatchIn(t)) return null
    val body = balance.replace(t, " ")

    // عددی که جزئی از شماره حساب، تاریخ یا ساعت نباشد
    val number = "(?<![\\d.,/:])(\\d[\\d,]{2,})(?![\\d,./:])"
    var digits = ""
    var sign = ""
    var unit = ""
    val signed = Regex("(?m)^[ \t]*(?:مبلغ[ \t]*:?[ \t]*)?([+-])?[ \t]*" + number +
        "[ \t]*(ریال|تومان)?[ \t]*([+-])?[ \t]*$").findAll(body)
        .firstOrNull { it.groupValues[1].isNotEmpty() || it.groupValues[4].isNotEmpty() }
    if (signed != null) {
        digits = signed.groupValues[2]
        sign = signed.groupValues[1] + signed.groupValues[4]
        unit = signed.groupValues[3]
    } else {
        val word = Regex("(?:برداشت|واریز|خرید|انتقال|کارمزد|مبلغ)(?:[ \t]*(?:مبلغ|پول|وجه))?\\s*:?\\s*([+-])?[ \t]*" +
            number + "[ \t]*([+-])?[ \t]*(ریال|تومان)?").find(body)
        if (word != null) {
            digits = word.groupValues[2]
            sign = word.groupValues[1] + word.groupValues[3]
            unit = word.groupValues[4]
        } else {
            val priced = Regex(number + "[ \t]*(ریال|تومان)").find(body) ?: return null
            digits = priced.groupValues[1]
            unit = priced.groupValues[2]
        }
    }
    val value = digits.replace(",", "").toLongOrNull() ?: return null
    val amount = if (unit == "تومان") value else Math.round(value / 10.0)
    if (amount <= 0) return null

    val income = when {
        sign.startsWith("+") -> true
        sign.startsWith("-") -> false
        else -> {
            val word = Regex("واریز|نشست|برداشت|خرید|پرید|کسر").find(body)?.value ?: return null
            word == "واریز" || word == "نشست"
        }
    }

    val time = Regex("(?<!\\d)([01]?\\d|2[0-3]):([0-5]\\d)").find(t)
        ?.let { it.groupValues[1].padStart(2, '0') + ":" + it.groupValues[2] }
    val full = Regex("(?<![\\d./])(1[34]\\d\\d|\\d\\d)([/.])(\\d{1,2})\\2(\\d{1,2})(?![\\d./])").find(t)
    val date = if (full != null) {
        val year = full.groupValues[1].toInt()
        jalaliToIso(if (year < 100) 1400 + year else year, full.groupValues[3].toInt(), full.groupValues[4].toInt())
    } else {
        Regex("(?<![\\d./])(\\d{1,2})/(\\d{1,2})(?=[ _\\-]+\\d{1,2}:\\d{2})").find(t)?.let {
            val year = jalaliOf(today).year
            val month = it.groupValues[1].toInt()
            val day = it.groupValues[2].toInt()
            jalaliToIso(year, month, day)?.takeIf { iso -> iso <= today } ?: jalaliToIso(year - 1, month, day)
        }
    }?.takeIf { it <= today }

    val title = when {
        income -> "واریز بانکی"
        body.contains("خرید") -> "خرید با کارت"
        else -> "برداشت بانکی"
    }
    return Parsed(amount, title, income, date, time)
}
