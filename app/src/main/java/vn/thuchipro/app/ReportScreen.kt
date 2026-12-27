package vn.thuchipro.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.Calendar

/** Tab "Báo cáo": tổng thu chi theo tháng hoặc năm, biểu đồ tròn và danh sách theo từng nhóm. */
class ReportScreen(private val a: MainActivity, private val ui: Ui) {
    private var yearly = false
    private var year: Int
    private var month: Int
    private var showExpense = true

    init {
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR); month = now.get(Calendar.MONTH)
    }

    fun build(): View {
        val from = if (yearly) Dates.yearStart(year) else Dates.monthStart(year, month)
        val to = if (yearly) Dates.yearStart(year + 1) else Dates.monthStart(year, month + 1)
        val list = Store.all(a).filter { it.time >= from && it.time < to }
        val thu = list.filter { it.type == "THU" }.sumOf { it.amount }
        val chi = list.filter { it.type == "CHI" }.sumOf { it.amount }

        val scroll = ScrollView(a)
        val body = ui.col()
        body.addView(ui.tabs(listOf("Hàng tháng", "Hàng năm"), if (yearly) 1 else 0, listOf(Color.WHITE, Color.WHITE)) { i -> yearly = (i == 1); a.reload() })

        val pad = ui.col().apply { setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(24)) }
        if (yearly) pad.addView(ui.periodBar(year.toString(), "(01/01 - 31/12)", { year--; a.reload() }, { year++; a.reload() }, { pick() }))
        else pad.addView(ui.periodBar(Dates.two(month + 1) + "/" + year, "(01/${Dates.two(month + 1)} - ${Dates.two(Dates.daysIn(year, month))}/${Dates.two(month + 1)})",
            { shift(-1) }, { shift(1) }, { pick() }))
        pad.addView(summary(thu, chi), ui.lpM(-1, -2, 0f, 4, 12, 4, 12))
        pad.addView(ui.tabs(listOf("Chi tiêu", "Thu nhập"), if (showExpense) 0 else 1, listOf(Pal.red, Pal.green)) { i -> showExpense = (i == 0); a.reload() })
        pad.addView(breakdown(list.filter { it.type == if (showExpense) "CHI" else "THU" }))
        if (yearly) pad.addView(monthRows(list))
        body.addView(pad)
        scroll.addView(body)
        return scroll
    }

    private fun shift(delta: Int) {
        month += delta
        while (month < 0) { month += 12; year-- }
        while (month > 11) { month -= 12; year++ }
        a.reload()
    }

    private fun pick() {
        a.pickDate(Dates.monthStart(year, month)) { y, m, _ -> year = y; month = m; a.reload() }
    }

    private fun summary(thu: Long, chi: Long): View {
        val sum = thu - chi
        val box = ui.col().apply { background = ui.round(Pal.panel, 14) }
        val top = ui.row().apply { setPadding(ui.dp(6), ui.dp(14), ui.dp(6), ui.dp(14)) }
        top.addView(cell("Chi tiêu", "−" + Store.money(chi), Pal.red), ui.lp(0, -2, 1f))
        top.addView(ui.divider(), ui.lp(ui.dp(1), ui.dp(38)))
        top.addView(cell("Thu nhập", "+" + Store.money(thu), Pal.green), ui.lp(0, -2, 1f))
        box.addView(top)
        box.addView(ui.divider(), ui.lp(-1, ui.dp(1)))
        val bottom = ui.row().apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(12), 0, ui.dp(12)) }
        bottom.addView(ui.txt("Thu chi  ", 14f, Pal.muted))
        bottom.addView(ui.txt((if (sum < 0) "−" else "+") + Store.money(Math.abs(sum)), 18f, if (sum >= 0) Pal.green else Pal.red, true))
        box.addView(bottom)
        return box
    }

    private fun cell(label: String, value: String, color: Int): View {
        val c = ui.col().apply { gravity = Gravity.CENTER }
        c.addView(ui.txt(label, 13f, Pal.muted).apply { gravity = Gravity.CENTER })
        c.addView(ui.txt(value, 16f, color, true).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(3), 0, 0) })
        return c
    }

    /** Biểu đồ tròn + danh sách theo nhóm (nguồn thu / mục đích chi), xếp từ nhiều đến ít. */
    private fun breakdown(rows: List<Entry>): View {
        val box = ui.col()
        if (rows.isEmpty()) {
            box.addView(ui.txt("Không có dữ liệu", 16f, Color.WHITE).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(56), 0, ui.dp(56)) }, ui.lp(-1, -2))
            return box
        }
        val sums = LinkedHashMap<String, Long>()
        val names = HashMap<String, String>()
        rows.forEach { e ->
            val key = e.category.trim().lowercase()
            if (!names.containsKey(key)) names[key] = e.category.trim()
            sums[key] = (sums[key] ?: 0L) + e.amount
        }
        val sorted = sums.entries.sortedByDescending { it.value }
        val total = sorted.sumOf { it.value }

        val pieRow = ui.row().apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(16), 0, ui.dp(12)) }
        pieRow.addView(PieView(a, sorted.map { it.value }, Pal.slices, Pal.bg), ui.lp(ui.dp(190), ui.dp(190)))
        box.addView(pieRow)

        sorted.forEachIndexed { i, en ->
            val row = ui.row().apply { setPadding(ui.dp(4), ui.dp(11), ui.dp(4), ui.dp(11)) }
            row.addView(View(a).apply { background = ui.dot(Pal.slices[i % Pal.slices.size]) }, LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)).apply { rightMargin = ui.dp(10) })
            row.addView(ui.txt(names[en.key] ?: en.key, 15f, Color.WHITE), ui.lp(0, -2, 1f))
            row.addView(ui.txt(Fmt.percent(en.value, total), 12.5f, Pal.muted).apply { setPadding(0, 0, ui.dp(12), 0) })
            row.addView(ui.txt(Store.money(en.value), 15f, if (showExpense) Pal.red else Pal.green, true))
            box.addView(row)
            if (i < sorted.size - 1) box.addView(ui.divider(), ui.lp(-1, ui.dp(1)))
        }
        return box
    }

    /** Chỉ dùng cho báo cáo năm: thu chi của từng tháng trong năm. */
    private fun monthRows(list: List<Entry>): View {
        val thu = LongArray(12); val chi = LongArray(12)
        val cal = Calendar.getInstance()
        list.forEach { e ->
            cal.timeInMillis = e.time
            val m = cal.get(Calendar.MONTH)
            if (e.type == "THU") thu[m] += e.amount else chi[m] += e.amount
        }
        val box = ui.col()
        box.addView(ui.section("THEO TỪNG THÁNG"))
        for (m in 0 until 12) {
            val row = ui.row().apply { setPadding(ui.dp(4), ui.dp(9), ui.dp(4), ui.dp(9)) }
            val has = thu[m] > 0 || chi[m] > 0
            row.addView(ui.txt("Tháng ${m + 1}", 14f, if (has) Color.WHITE else Pal.dim), ui.lp(0, -2, 1f))
            row.addView(ui.txt(if (thu[m] > 0) "+" + Fmt.compact(thu[m]) else "", 13.5f, Pal.green, true).apply { gravity = Gravity.END }, ui.lp(ui.dp(84), -2))
            row.addView(ui.txt(if (chi[m] > 0) "−" + Fmt.compact(chi[m]) else "", 13.5f, Pal.red, true).apply { gravity = Gravity.END }, ui.lp(ui.dp(84), -2))
            box.addView(row)
            if (m < 11) box.addView(ui.divider(), ui.lp(-1, ui.dp(1)))
        }
        return box
    }
}
