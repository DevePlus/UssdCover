package ps.ussdcover

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Message, input fields and our own number pad. The system keyboard is unreliable on cover screens.
 * Wide screens (Flip 3/4) put the pad beside the message; tall ones put it underneath.
 */
@SuppressLint("ViewConstructor")
class PanelView(context: Context) : LinearLayout(context) {
    class Action(val label: String, val color: Int = GREY, val onLongClick: (() -> Unit)? = null, val run: (List<String>) -> Unit)
    class Field(val hint: String = "", val prefix: String = "", val max: Int = 160, val secret: Boolean = false, val initial: String = "")
    class Screen(val text: String, val fields: List<Field>, val actions: List<Action>, val items: List<Action> = emptyList())

    // Flip 4 reports 160dpi for a 260px tall panel, so dp would be half the intended size: scale by pixels there.
    private val unit = resources.displayMetrics.let { m ->
        val short = minOf(m.widthPixels, m.heightPixels)
        if (short <= 600) short / 130f else m.density
    }

    private var screen = Screen("", emptyList(), emptyList())
    private var values = mutableListOf<String>()
    private var active = 0
    private var reveal = false
    private val message = text(13f).apply { includeFontPadding = false; setLineSpacing(0f, 0.9f); textDirection = View.TEXT_DIRECTION_FIRST_STRONG }
    private val list = column()
    private val fields = column()
    private val actions = row()
    private val pad = column()
    private val info = column()

    val inputs: List<String> get() = values.toList()

    init {
        setBackgroundColor(Color.BLACK)
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        info.addView(ScrollView(context).apply { addView(column().apply { addView(message); addView(list) }) }, LayoutParams(-1, 0, 1f))
        info.addView(fields, LayoutParams(-1, -2))
        info.addView(actions, LayoutParams(-1, px(36)))
        for (keys in listOf("123", "456", "789", "*0#")) {
            val r = row()
            for (k in keys) r.addView(button(k.toString(), KEY, 20f) { type(k) }, cell(1f))
            pad.addView(r, LayoutParams(-1, 0, 1f))
        }
        addView(info); addView(pad)
        arrange()
    }

    /** Replaces the whole panel, dropping typed input so a PIN never carries into the next step. */
    fun show(s: Screen) {
        screen = s
        values = s.fields.map { it.initial }.toMutableList()
        active = 0; reveal = false
        message.text = s.text
        message.visibility = if (s.text.isEmpty()) GONE else VISIBLE
        list.removeAllViews()
        for (i in s.items) list.addView(toButton(i), LayoutParams(-1, px(30)).apply { setMargins(px(1), px(1), px(1), px(1)) })
        actions.removeAllViews()
        for (a in s.actions) actions.addView(toButton(a), cell(1f))
        pad.visibility = if (s.fields.isEmpty()) GONE else VISIBLE
        arrange(); refresh()
    }

    fun setInput(index: Int, value: String) { values[index] = value; refresh() }

    private fun type(k: Char) {
        val f = screen.fields.getOrNull(active) ?: return
        if (values[active].length >= f.max) return
        values[active] += k
        if (values[active].length == f.max && active < values.lastIndex) active++
        refresh()
    }

    private fun erase() {
        if (values.isEmpty()) return
        if (values[active].isEmpty() && active > 0) active--
        values[active] = values[active].dropLast(1)
        refresh()
    }

    private fun refresh() {
        fields.removeAllViews()
        screen.fields.forEachIndexed { i, f ->
            val v = values[i]
            val body = f.prefix + if (f.secret && !reveal) "•".repeat(v.length) else v
            val field = text(if (v.isEmpty() && f.hint.isNotEmpty()) 13f else 19f).apply {
                text = if (v.isEmpty() && f.hint.isNotEmpty()) "${f.hint} ${f.prefix}" else body
                if (v.isEmpty()) setTextColor(Color.LTGRAY)
                contentDescription = if (f.secret) "كلمة المرور" else body
                gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.START
                textDirection = if (v.isEmpty()) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
                background = box(Color.rgb(38, 38, 38)).apply { if (i == active && screen.fields.size > 1) setStroke(px(1), Color.rgb(74, 222, 128)) }
                setOnClickListener { if (active == i && f.secret) reveal = !reveal; active = i; refresh() }
            }
            val r = row()
            r.addView(field, cell(3f))
            if (i == active) r.addView(button("⌫", GREY) { erase() }.apply {
                contentDescription = "مسح"
                setOnLongClickListener { values[active] = ""; refresh(); true }
            }, cell(1f))
            fields.addView(r, LayoutParams(-1, px(34)))
        }
    }

    private fun arrange(w: Int = width, h: Int = height) {
        val m = resources.displayMetrics
        val wide = if (w > 0 && h > 0) w > h else m.widthPixels > m.heightPixels
        orientation = if (wide) HORIZONTAL else VERTICAL
        info.layoutParams = if (wide) LayoutParams(0, -1, 1f) else LayoutParams(-1, 0, 1f)
        pad.layoutParams = if (wide) LayoutParams(0, -1, 1f) else LayoutParams(-1, 0, 1.2f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { arrange(w, h) }
    }

    private fun px(v: Int) = (v * unit).toInt()
    private fun cell(weight: Float) = LayoutParams(0, -1, weight).apply { setMargins(px(1), px(1), px(1), px(1)) }
    private fun box(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = px(6).toFloat() }
    private fun row() = LinearLayout(context).apply { orientation = HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_LTR }
    private fun column() = LinearLayout(context).apply { orientation = VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_LTR }

    private fun text(size: Float) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit); setTextColor(Color.WHITE); setPadding(px(4), 0, px(4), 0)
    }

    private fun toButton(a: Action) = button(a.label, a.color) { a.run(inputs) }.apply {
        a.onLongClick?.let { f -> setOnLongClickListener { f(); true } }
    }

    private fun button(label: String, color: Int, size: Float = 14f, run: () -> Unit) = text(size).apply {
        text = label; gravity = Gravity.CENTER; maxLines = 1; background = box(color); isClickable = true
        setAutoSizeTextTypeUniformWithConfiguration(px(8), px(size.toInt()), 1, TypedValue.COMPLEX_UNIT_PX)
        setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); run() }
    }

    companion object {
        val GREY = Color.rgb(64, 64, 64)
        val KEY = Color.rgb(50, 50, 56)
        val GREEN = Color.rgb(21, 128, 61)
        val RED = Color.rgb(153, 27, 27)
    }
}
