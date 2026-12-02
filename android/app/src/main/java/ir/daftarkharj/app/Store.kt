package ir.daftarkharj.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** ذخیره روی گوشی. قالب JSON همان قالب پشتیبان نسخه وب است. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("daftar", Context.MODE_PRIVATE)

    fun load(): List<Entry> = try {
        decode(prefs.getString("items", "[]") ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    fun put(entry: Entry) = save(load().filter { it.id != entry.id } + entry)

    fun remove(id: String) = save(load().filter { it.id != id })

    fun backup(): String = encode(load())

    /** تعداد موارد بازیابی‌شده؛ متن خراب خطا می‌دهد */
    fun restore(text: String): Int {
        val incoming = decode(text)
        val ids = incoming.map { it.id }.toSet()
        save(load().filter { it.id !in ids } + incoming)
        return incoming.size
    }

    private fun save(list: List<Entry>) {
        prefs.edit().putString("items", encode(list)).apply()
    }

    private fun encode(list: List<Entry>): String {
        val array = JSONArray()
        for (e in list) array.put(JSONObject()
            .put("id", e.id).put("amount", e.amount).put("title", e.title).put("cat", e.cat)
            .put("kind", if (e.income) "in" else "out").put("date", e.date).put("time", e.time))
        return array.toString()
    }

    private fun decode(text: String): List<Entry> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val entry = Entry(o.optString("id"), o.optLong("amount"), o.optString("title"), o.optString("cat"),
                o.optString("kind") == "in", o.optString("date"), o.optString("time"))
            entry.takeIf {
                it.id.isNotEmpty() && it.amount > 0 &&
                    it.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && it.time.matches(Regex("\\d{2}:\\d{2}"))
            }
        }
    }
}
