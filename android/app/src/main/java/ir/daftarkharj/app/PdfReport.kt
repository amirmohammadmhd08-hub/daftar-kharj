package ir.daftarkharj.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import java.io.OutputStream

/** گزارش ماهانه در صفحه A4، راست‌به‌چپ */
object PdfReport {
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val EDGE = 40f
    private const val RTL = "\u200F"

    fun write(context: Context, out: OutputStream, all: List<Entry>, year: Int, month: Int) {
        val regular = Typeface.createFromAsset(context.assets, "Vazirmatn-Regular.ttf")
        val bold = Typeface.createFromAsset(context.assets, "Vazirmatn-Bold.ttf")
        val pdf = PdfDocument()
        var number = 0
        var page: PdfDocument.Page? = null
        var canvas = Canvas()
        var y = 0f

        fun paint(size: Float, strong: Boolean, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (strong) bold else regular
            this.color = color
        }

        fun newPage() {
            page?.let { pdf.finishPage(it) }
            number++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
            canvas = page!!.canvas
            val foot = paint(8f, false, Color.GRAY).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(RTL + "دفتر خرج · صفحه " + faDigits("$number"), WIDTH / 2f, HEIGHT - 20f, foot)
            y = 56f
        }

        /** یک سطر: متن سمت راست و در صورت نیاز مبلغ سمت چپ */
        fun line(text: String, value: String = "", size: Float = 11f, strong: Boolean = false,
                 color: Int = Color.BLACK) {
            if (y > HEIGHT - 50) newPage()
            val p = paint(size, strong, color)
            val valueWidth = if (value.isEmpty()) 0f else p.measureText(RTL + value) + 16f
            val fitted = TextUtils.ellipsize(text, p, WIDTH - 2 * EDGE - valueWidth, TextUtils.TruncateAt.END)
            p.textAlign = Paint.Align.RIGHT
            canvas.drawText(RTL + fitted, WIDTH - EDGE, y, p)
            if (value.isNotEmpty()) {
                p.textAlign = Paint.Align.LEFT
                canvas.drawText(RTL + value, EDGE, y, p)
            }
            y += size * 1.9f
        }

        fun heading(text: String) {
            if (y > HEIGHT - 100) newPage()
            y += 12f
            line(text, size = 13f, strong = true, color = Color.rgb(15, 107, 91))
        }

        val items = all.filter { val j = jalaliOf(it.date); j.year == year && j.month == month }
            .sortedBy { it.date + it.time }
        val spent = items.filter { !it.income }
        val total = spent.sumOf { it.amount }
        val got = items.filter { it.income }.sumOf { it.amount }

        newPage()
        line("گزارش " + monthName(month) + " " + faDigits("$year"), size = 18f, strong = true)
        line("مبلغ‌ها به تومان", size = 9f, color = Color.GRAY)
        line("جمع خرج", money(total), 12f, true)
        line("جمع دریافتی", money(got), 12f, true)
        line("مانده", (if (got < total) "−" else "") + money(Math.abs(got - total)), 12f, true)

        if (total > 0) {
            heading("خرج هر دسته")
            for ((cat, sum) in sumByCat(spent).entries.sortedByDescending { it.value })
                line(cat + " (" + faDigits("${sum * 100 / total}") + "٪)", money(sum))
        }

        heading("خرج شش ماه")
        for (m in monthTotals(all, year, month)) line(monthName(m.month) + " " + faDigits("${m.year}"), money(m.spent))

        heading("ثبت‌های ماه")
        if (items.isEmpty()) line("موردی ثبت نشده.")
        for (e in items) {
            val name = if (e.title.isEmpty() || e.title == e.cat) e.cat else e.title + " · " + e.cat
            line(jalaliText(e.date) + " · " + name, (if (e.income) "＋" else "−") + money(e.amount), 10f)
        }

        page?.let { pdf.finishPage(it) }
        try {
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }
}
