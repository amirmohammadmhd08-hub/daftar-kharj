package ir.daftarkharj.app

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

private val CAT_ICONS = mapOf(
    "خوراک" to R.drawable.ic_food, "رفت‌وآمد" to R.drawable.ic_car, "خرید" to R.drawable.ic_bag,
    "قبض و اجاره" to R.drawable.ic_bill, "درمان" to R.drawable.ic_health, "تفریح" to R.drawable.ic_fun,
    "اسنپ‌پی" to R.drawable.ic_card, "دیجی‌پی" to R.drawable.ic_wallet, "قسط موتور" to R.drawable.ic_moto,
    "ضایعات انبار" to R.drawable.ic_trash, "حقوق" to R.drawable.ic_wallet, "فروش" to R.drawable.ic_tag,
    "طلب برگشتی" to R.drawable.ic_back)

fun catIcon(cat: String) = CAT_ICONS[cat] ?: R.drawable.ic_box

/** سازنده‌های کوچک نما با فونت وزیرمتن */
class Ui(private val context: Context) {
    private val regular = Typeface.createFromAsset(context.assets, "Vazirmatn-Regular.ttf")
    private val bold = Typeface.createFromAsset(context.assets, "Vazirmatn-Bold.ttf")

    fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()
    fun color(id: Int) = context.getColor(id)

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    fun row() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun rounded(fill: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color(fill))
        cornerRadius = dp(14).toFloat()
        if (stroke != null) setStroke(dp(2), color(stroke))
    }

    fun text(value: String, size: Float, colorId: Int = R.color.fg, isBold: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color(colorId))
            typeface = if (isBold) bold else regular
        }

    fun button(value: String, fill: Int = R.color.soft, textColor: Int = R.color.fg, onClick: () -> Unit) =
        text(value, 15f, textColor, fill != R.color.soft).apply {
            gravity = Gravity.CENTER
            background = rounded(fill)
            minHeight = dp(48)
            minWidth = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    fun iconButton(icon: Int, description: String, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        setColorFilter(color(R.color.fg))
        contentDescription = description
        scaleType = ImageView.ScaleType.CENTER
        background = rounded(R.color.soft)
        minimumWidth = dp(48)
        minimumHeight = dp(48)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun tile(icon: Int, label: String, selected: Boolean, tint: Int, onClick: () -> Unit) = column().apply {
        gravity = Gravity.CENTER
        background = rounded(R.color.card, if (selected) tint else null)
        minimumHeight = dp(58)
        setPadding(dp(4), dp(6), dp(4), dp(6))
        addView(ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(color(tint))
        }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(text(label, 12f, R.color.fg, selected).apply { gravity = Gravity.CENTER })
        contentDescription = label
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun input(hintText: String, value: String, onChange: (String) -> Unit): EditText = EditText(context).apply {
        hint = hintText
        setText(value)
        typeface = regular
        textSize = 16f
        setTextColor(color(R.color.fg))
        setHintTextColor(color(R.color.muted))
        background = rounded(R.color.card)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        inputType = InputType.TYPE_CLASS_TEXT
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = onChange(s.toString())
        })
    }

    fun spaced(parent: LinearLayout, child: View, top: Int = 4, bottom: Int = 4) {
        parent.addView(child, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(0, dp(top), 0, dp(bottom)) })
    }

    fun weighted() = LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }

    /** جای خالی کنار دکمه‌ها؛ ارتفاع صفر، وگرنه View ساده کل صفحه را می‌گیرد */
    fun filler() = LinearLayout.LayoutParams(0, 0, 1f)
}
