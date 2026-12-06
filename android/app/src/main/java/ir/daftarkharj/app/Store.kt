package ir.daftarkharj.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** ذخیره روی گوشی. قالب JSON همان قالب پشتیبان نسخه وب است. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("daftar", Context.MODE_PRIVATE)

    /** بودجه ماهانه به تومان؛ صفر یعنی تعیین نشده */
    fun budget(): Long = prefs.getLong("budget", 0)

    fun setBudget(value: Long) = prefs.edit().putLong("budget", value).apply()

    fun customCats(income: Boolean): List<String> = try {
        val array = JSONArray(prefs.getString(catKey(income), "[]"))
        (0 until array.length()).map { array.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }

    /** دسته‌های اصلی که کاربر پنهان کرده؛ «سایر» هرگز پنهان نمی‌شود */
    fun hiddenCats(income: Boolean): List<String> = try {
        val array = JSONArray(prefs.getString(if (income) "hide_in" else "hide_out", "[]"))
        (0 until array.length()).map { array.getString(it) }.filter { it != "سایر" }
    } catch (e: Exception) {
        emptyList()
    }

    fun setHiddenCats(income: Boolean, list: List<String>) =
        prefs.edit().putString(if (income) "hide_in" else "hide_out", JSONArray(list).toString()).apply()

    fun cats(income: Boolean) = mergeCats((if (income) INCOME_CATS else EXPENSE_CATS)
        .filter { it !in hiddenCats(income) }, customCats(income))

    fun setCustomCats(income: Boolean, list: List<String>) =
        prefs.edit().putString(catKey(income), JSONArray(list).toString()).apply()

    private fun catKey(income: Boolean) = if (income) "cats_in" else "cats_out"

    fun load(): List<Entry> = try {
        decode(prefs.getString("items", "[]") ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    fun put(entry: Entry) = save(load().filter { it.id != entry.id } + entry)

    fun remove(id: String) = save(load().filter { it.id != id })

    fun rawItems(): String = prefs.getString("items", "") ?: ""

    fun backup(): String = encode(load())

    /** پشتیبان کامل برای فایل: ثبت‌ها و قسط‌ها */
    fun fullBackup(): String = JSONObject()
        .put("entries", JSONArray(encode(load())))
        .put("installments", JSONArray(encodeInstallments(installments())))
        .put("dues", JSONArray(encodeDues(dues())))
        .put("templates", JSONArray(encodeTemplates(templates())))
        .put("catBudgets", encodeBudgets(catBudgets()))
        .put("accounts", JSONArray(encodeAccounts(accounts())))
        .put("defaultAccount", defaultAccount())
        .put("budget", budget())
        .put("catsOut", JSONArray(customCats(false)))
        .put("catsIn", JSONArray(customCats(true)))
        .put("hideOut", JSONArray(hiddenCats(false)))
        .put("hideIn", JSONArray(hiddenCats(true)))
        .toString()

    fun installments(): List<Installment> = try {
        decodeInstallments(prefs.getString("installments", "[]") ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    fun putInstallment(item: Installment) = saveInstallments(installments().filter { it.id != item.id } + item)

    fun removeInstallment(id: String) = saveInstallments(installments().filter { it.id != id })

    private fun saveInstallments(list: List<Installment>) {
        rescue("installments") { decodeInstallments(it).size }
        prefs.edit().putString("installments", encodeInstallments(list)).apply()
    }

    private fun encodeInstallments(list: List<Installment>): String {
        val array = JSONArray()
        for (i in list) array.put(JSONObject().put("id", i.id).put("name", i.name).put("amount", i.amount)
            .put("day", i.day).put("cat", i.cat).put("paid", i.paid).put("total", i.total).put("done", i.done))
        return array.toString()
    }

    private fun decodeInstallments(text: String): List<Installment> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { n ->
            val o = array.getJSONObject(n)
            Installment(o.optString("id"), o.optString("name"), o.optLong("amount"), o.optInt("day"),
                o.optString("cat"), o.optString("paid"), o.optInt("total"), o.optInt("done"))
                .takeIf { it.id.isNotEmpty() && it.amount > 0 && it.day in 1..31 }
        }
    }

    fun dues(): List<Due> = try {
        decodeDues(prefs.getString("dues", "[]") ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    fun putDues(items: List<Due>) {
        val ids = items.map { it.id }.toSet()
        saveDues(dues().filter { it.id !in ids } + items)
    }

    fun removeDue(id: String) = saveDues(dues().filter { it.id != id })

    private fun saveDues(list: List<Due>) {
        rescue("dues") { decodeDues(it).size }
        prefs.edit().putString("dues", encodeDues(list)).apply()
    }

    private fun encodeDues(list: List<Due>): String {
        val array = JSONArray()
        for (i in list) array.put(JSONObject().put("id", i.id).put("name", i.name).put("amount", i.amount)
            .put("owe", i.owe).put("cheque", i.cheque).put("date", i.date).put("note", i.note).put("done", i.done))
        return array.toString()
    }

    private fun decodeDues(text: String): List<Due> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { n ->
            val o = array.getJSONObject(n)
            Due(o.optString("id"), o.optString("name"), o.optLong("amount"), o.optBoolean("owe"),
                o.optBoolean("cheque"), o.optString("date"), o.optString("note"), o.optBoolean("done"))
                .takeIf {
                    it.id.isNotEmpty() && it.amount > 0 &&
                        (it.date.isEmpty() || it.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
                }
        }
    }

    /** سقف ماهانه هر دسته به تومان */
    fun catBudgets(): Map<String, Long> = try {
        val o = JSONObject(prefs.getString("cat_budgets", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optLong(it) }.filterValues { it > 0 }
    } catch (e: Exception) {
        emptyMap()
    }

    fun setCatBudget(cat: String, value: Long) {
        val map = catBudgets().toMutableMap()
        if (value > 0) map[cat] = value else map.remove(cat)
        prefs.edit().putString("cat_budgets", encodeBudgets(map).toString()).apply()
    }

    private fun encodeBudgets(map: Map<String, Long>) = JSONObject().also { o ->
        for ((cat, value) in map) o.put(cat, value)
    }

    fun templates(): List<Template> = try {
        decodeTemplates(prefs.getString("templates", "[]") ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    /** مورد ویرایش‌شده سر جای قبلی خود می‌ماند */
    fun putTemplate(item: Template) {
        val list = templates()
        saveTemplates(if (list.any { it.id == item.id }) list.map { if (it.id == item.id) item else it }
            else list + item)
    }

    fun removeTemplate(id: String) = saveTemplates(templates().filter { it.id != id })

    private fun saveTemplates(list: List<Template>) {
        rescue("templates") { decodeTemplates(it).size }
        prefs.edit().putString("templates", encodeTemplates(list)).apply()
    }

    private fun encodeTemplates(list: List<Template>): String {
        val array = JSONArray()
        for (t in list) array.put(JSONObject().put("id", t.id).put("name", t.name).put("amount", t.amount)
            .put("cat", t.cat))
        return array.toString()
    }

    private fun decodeTemplates(text: String): List<Template> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { n ->
            val o = array.getJSONObject(n)
            Template(o.optString("id"), o.optString("name"), o.optLong("amount"), o.optString("cat"))
                .takeIf { it.id.isNotEmpty() && it.amount > 0 && it.name.isNotEmpty() }
        }
    }

    fun accounts(): List<Account> = try {
        decodeAccounts(prefs.getString("accounts", "[]") ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    /** موارد موجود سر جای خود می‌مانند و تازه‌ها آخر می‌آیند */
    fun putAccounts(items: List<Account>) {
        val map = LinkedHashMap<String, Account>()
        for (a in accounts() + items) map[a.id] = a
        saveAccounts(map.values.toList())
    }

    fun removeAccount(id: String) = saveAccounts(accounts().filter { it.id != id })

    private fun saveAccounts(list: List<Account>) {
        rescue("accounts") { decodeAccounts(it).size }
        prefs.edit().putString("accounts", encodeAccounts(list)).apply()
    }

    /** حسابی که ثبت‌های تازه روی آن می‌روند؛ خالی یعنی حسابی ساخته نشده */
    fun defaultAccount(): String {
        val list = accounts()
        val saved = prefs.getString("default_account", "") ?: ""
        return if (list.any { it.id == saved }) saved else list.firstOrNull()?.id ?: ""
    }

    fun setDefaultAccount(id: String) = prefs.edit().putString("default_account", id).apply()

    private fun encodeAccounts(list: List<Account>): String {
        val array = JSONArray()
        for (a in list) array.put(JSONObject().put("id", a.id).put("name", a.name).put("opening", a.opening))
        return array.toString()
    }

    private fun decodeAccounts(text: String): List<Account> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { n ->
            val o = array.getJSONObject(n)
            Account(o.optString("id"), o.optString("name"), o.optLong("opening"))
                .takeIf { it.id.isNotEmpty() && it.name.isNotEmpty() }
        }
    }

    /** تعداد موارد بازیابی‌شده؛ متن خراب خطا می‌دهد */
    fun restore(text: String): Int {
        // هم متن پشتیبان قدیمی (آرایه) و هم فایل کامل (شیء) پذیرفته می‌شود
        val trimmed = text.trim().removePrefix("\uFEFF")
        val full = if (trimmed.startsWith("{")) JSONObject(trimmed) else null
        val incoming = decode(full?.getJSONArray("entries")?.toString() ?: trimmed)
        full?.optJSONArray("installments")?.let { array ->
            for (item in decodeInstallments(array.toString())) putInstallment(item)
        }
        if (full != null) {
            val budget = full.optLong("budget")
            if (budget > 0) setBudget(budget)
            for ((key, income) in listOf("hideOut" to false, "hideIn" to true)) {
                val array = full.optJSONArray(key) ?: continue
                setHiddenCats(income, (0 until array.length()).map { array.getString(it) })
            }
            for ((key, income) in listOf("catsOut" to false, "catsIn" to true)) {
                val array = full.optJSONArray(key) ?: continue
                val names = (0 until array.length()).map { array.getString(it) }
                setCustomCats(income, (customCats(income) + names).distinct())
            }
        }
        full?.optJSONArray("dues")?.let { putDues(decodeDues(it.toString())) }
        full?.optJSONArray("templates")?.let { array ->
            for (item in decodeTemplates(array.toString())) putTemplate(item)
        }
        full?.optJSONObject("catBudgets")?.let { o ->
            for (cat in o.keys()) if (o.optLong(cat) > 0) setCatBudget(cat, o.optLong(cat))
        }
        full?.optJSONArray("accounts")?.let { putAccounts(decodeAccounts(it.toString())) }
        full?.optString("defaultAccount")?.takeIf { it.isNotEmpty() }?.let { setDefaultAccount(it) }
        val ids = incoming.map { it.id }.toSet()
        save(load().filter { it.id !in ids } + incoming)
        return incoming.size
    }

    private fun save(list: List<Entry>) {
        rescue("items") { decode(it).size }
        prefs.edit().putString("items", encode(list)).apply()
    }

    /** اگر داده فعلی کامل خوانده نمی‌شود، پیش از بازنویسی یک نسخه خام از آن نگه دار */
    private fun rescue(key: String, readable: (String) -> Int) {
        val raw = prefs.getString(key, null) ?: return
        val complete = try {
            readable(raw) == JSONArray(raw).length()
        } catch (e: Exception) {
            false
        }
        if (!complete) prefs.edit().putString("rescue_" + key + "_" + System.currentTimeMillis(), raw).commit()
    }

    /** نسخه‌های خام نگه‌داشته‌شده، یا خالی */
    fun rescued(): String = prefs.all.filterKeys { it.startsWith("rescue_") }.values.joinToString("\n")

    /** آیا داده فعلی خراب است */
    fun damaged(): Boolean = try {
        val raw = prefs.getString("items", "[]") ?: "[]"
        decode(raw).size != JSONArray(raw).length()
    } catch (e: Exception) {
        true
    }

    private fun encode(list: List<Entry>): String {
        val array = JSONArray()
        for (e in list) array.put(JSONObject()
            .put("id", e.id).put("amount", e.amount).put("title", e.title).put("cat", e.cat)
            .put("kind", if (e.income) "in" else "out").put("date", e.date).put("time", e.time)
            .put("account", e.account))
        return array.toString()
    }

    private fun decode(text: String): List<Entry> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val entry = Entry(o.optString("id"), o.optLong("amount"), o.optString("title"), o.optString("cat"),
                o.optString("kind") == "in", o.optString("date"), o.optString("time"), o.optString("account"))
            entry.takeIf {
                it.id.isNotEmpty() && it.amount > 0 &&
                    it.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && it.time.matches(Regex("\\d{2}:\\d{2}"))
            }
        }
    }
}
