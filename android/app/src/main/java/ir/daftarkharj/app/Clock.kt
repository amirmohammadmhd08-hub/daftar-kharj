package ir.daftarkharj.app

import java.util.Calendar
import java.util.Locale

fun isoOf(year: Int, month: Int, day: Int): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

fun clockOf(hour: Int, minute: Int): String = String.format(Locale.US, "%02d:%02d", hour, minute)

/** تاریخ امروز به‌علاوه چند روز */
fun today(plusDays: Int = 0): String {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_MONTH, plusDays)
    return isoOf(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

fun nowTime(): String {
    val c = Calendar.getInstance()
    return clockOf(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
}
