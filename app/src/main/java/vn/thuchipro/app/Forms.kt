package vn.thuchipro.app

import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** Các mảnh giao diện dùng chung cho hộp thoại thêm / sửa ở các tiện ích (khoản lặp lại, sổ nợ). */
class Forms(private val a: MainActivity, private val ui: Ui) {

    /** Ô nhập chữ một dòng (tự viết hoa đầu câu), chữ trắng trên nền tối. */
    fun text(hint: String, value: String = "", last: Boolean = false): EditText = EditText(a).apply {
        this.hint = hint; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        imeOptions = if (last) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT
        setTextColor(Color.WHITE); setHintTextColor(Pal.muted); setText(value)
    }

    /** Ô nhập số tiền: bàn phím số, tự chèn dấu chấm hàng nghìn. */
    fun money(hint: String, value: Long = 0L): EditText = EditText(a).apply {
        this.hint = hint; inputType = InputType.TYPE_CLASS_NUMBER; imeOptions = EditorInfo.IME_ACTION_NEXT
        setTextColor(Color.WHITE); setHintTextColor(Pal.muted)
        if (value > 0) setText(dottedMoney(value))
        a.attachMoneyFormatter(this)
        if (value > 0) setSelection(text.length)
    }

    /** Hàng chip chọn một trong nhiều: bấm chip nào thì chip đó sáng lên và gọi [onPick]. */
    fun choice(labels: List<String>, selected: Int, colors: List<Int>, onPick: (Int) -> Unit): LinearLayout {
        val row = ui.row()
        var sel = selected
        fun render() {
            row.removeAllViews()
            labels.forEachIndexed { i, l ->
                val on = i == sel
                val color = colors[i % colors.size]
                row.addView(ui.txt(l, 13.5f, if (on) Color.WHITE else Pal.muted, on).apply {
                    gravity = Gravity.CENTER; setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10))
                    background = if (on) ui.round(color, 10) else ui.outline(Pal.cell, Pal.line, 10, 1)
                    setOnClickListener { sel = i; render(); onPick(i) }
                }, ui.lpM(0, -2, 1f, if (i == 0) 0 else 4, 0, 0, 0))
            }
        }
        render()
        return row
    }

    /** Nút dạng dòng chữ bấm được (chọn ngày...). */
    fun button(label: String, click: () -> Unit = {}): TextView = ui.txt(label, 14.5f, Pal.blue, true).apply {
        setPadding(ui.dp(2), ui.dp(12), ui.dp(2), ui.dp(12)); setOnClickListener { click() }
    }

    fun icon(res: Int, desc: String, click: () -> Unit): ImageView = ImageView(a).apply {
        setImageResource(res); setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8)); contentDescription = desc; setOnClickListener { click() }
    }

    fun chip(label: String, color: Int): TextView =
        ui.txt(label, 11f, color, true).apply { background = ui.outline(Color.TRANSPARENT, color, 10, 1); setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2)) }

    fun hint(s: String): TextView = ui.txt(s, 12.5f, Pal.muted).apply { setPadding(ui.dp(2), ui.dp(10), ui.dp(2), ui.dp(4)) }

    /** "27/12/2026" */
    fun day(ts: Long): String {
        val c = Calendar.getInstance(); c.timeInMillis = ts
        return Dates.two(c.get(Calendar.DAY_OF_MONTH)) + "/" + Dates.two(c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.YEAR)
    }

    /** Thẻ bo tròn nền panel. */
    fun card(): LinearLayout = ui.col().apply { setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(8)); background = ui.round(Pal.panel, 16) }

    /** Thanh tiến độ 0..100 (phần đã đi màu [color]). */
    fun bar(percent: Int, color: Int): View {
        val p = percent.coerceIn(0, 100)
        val row = ui.row().apply { background = ui.round(Pal.cell, 4) }
        if (p > 0) row.addView(View(a).apply { background = ui.round(color, 4) }, ui.lp(0, ui.dp(7), p.toFloat()))
        if (p < 100) row.addView(View(a), ui.lp(0, ui.dp(7), (100 - p).toFloat()))
        return row
    }
}
