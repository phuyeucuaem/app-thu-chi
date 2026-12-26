package vn.thuchipro.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.Calendar

/** Tab "Lịch": lưới tháng có thu / chi từng ngày, tổng tháng và danh sách giao dịch của ngày đang chọn. */
class CalendarScreen(private val a: MainActivity, private val ui: Ui) {
    private var year: Int
    private var month: Int
    private var selected: Long   // 0h00 của ngày đang chọn

    init {
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR); month = now.get(Calendar.MONTH)
        selected = Dates.startOfDay(now.timeInMillis)
    }

    fun build(): View {
        val all = Store.all(a)
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(10), ui.dp(12), ui.dp(10), ui.dp(24)) }
        body.addView(ui.periodBar(Dates.two(month + 1) + "/" + year, "(01/${Dates.two(month + 1)} - ${Dates.two(Dates.daysIn(year, month))}/${Dates.two(month + 1)})",
            { shift(-1) }, { shift(1) }, { pickDate() }))
        body.addView(weekdays(), ui.lpM(-1, -2, 0f, 0, 10, 0, 2))
        body.addView(grid(all))
        body.addView(summary(all), ui.lpM(-1, -2, 0f, 4, 14, 4, 0))
        body.addView(detail(all), ui.lpM(-1, -2, 0f, 4, 14, 4, 0))
        scroll.addView(body)
        return scroll
    }

    private fun shift(delta: Int) {
        month += delta
        while (month < 0) { month += 12; year-- }
        while (month > 11) { month -= 12; year++ }
        val now = Calendar.getInstance()
        selected = if (now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) == month) Dates.startOfDay(now.timeInMillis) else Dates.monthStart(year, month)
        a.reload()
    }

    private fun pickDate() {
        a.pickDate(selected) { y, m, d ->
            year = y; month = m
            selected = Dates.dayStart(y, m, d)
            a.reload()
        }
    }

    private fun weekdays(): View {
        val row = ui.row()
        val names = listOf("T.2", "T.3", "T.4", "T.5", "T.6", "T.7", "CN")
        names.forEachIndexed { i, n ->
            val color = when (i) { 5 -> Pal.blue; 6 -> Pal.orange; else -> Color.WHITE }
            row.addView(ui.txt(n, 13f, color, true).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(6), 0, ui.dp(6)); background = ui.round(Pal.panel, 8) }, ui.lpM(0, -2, 1f, 1, 0, 1, 0))
        }
        return row
    }

    private fun grid(all: List<Entry>): View {
        val cal = Calendar.getInstance()
        cal.timeInMillis = Dates.monthStart(year, month)
        val offset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7     // thứ Hai = 0 ... Chủ nhật = 6
        val rows = (offset + Dates.daysIn(year, month) + 6) / 7
        cal.add(Calendar.DAY_OF_MONTH, -offset)
        val gridStart = cal.timeInMillis
        val gridEndCal = Calendar.getInstance(); gridEndCal.timeInMillis = gridStart; gridEndCal.add(Calendar.DAY_OF_MONTH, rows * 7)
        val gridEnd = gridEndCal.timeInMillis

        val totals = HashMap<Long, LongArray>()
        all.filter { it.time >= gridStart && it.time < gridEnd }.forEach { e ->
            val t = totals.getOrPut(Dates.startOfDay(e.time)) { LongArray(2) }
            if (e.type == "THU") t[0] += e.amount else t[1] += e.amount
        }
        val today = Dates.startOfDay(System.currentTimeMillis())

        val box = ui.col()
        for (r in 0 until rows) {
            val row = ui.row()
            for (c in 0 until 7) {
                val ts = cal.timeInMillis
                val dayNum = cal.get(Calendar.DAY_OF_MONTH)
                val inMonth = cal.get(Calendar.MONTH) == month
                row.addView(cell(ts, dayNum, c, inMonth, ts == today, ts == selected, totals[ts]), ui.lpM(0, ui.dp(60), 1f, 1, 1, 1, 0))
                cal.add(Calendar.DAY_OF_MONTH, 1)
            }
            box.addView(row)
        }
        return box
    }

    private fun cell(ts: Long, dayNum: Int, col: Int, inMonth: Boolean, isToday: Boolean, isSel: Boolean, tot: LongArray?): View {
        val bgDraw = when {
            isSel -> ui.round(Pal.select, 6)
            isToday -> ui.outline(Pal.cell, Pal.blue, 6)
            else -> ui.round(if (inMonth) Pal.cell else Pal.bg, 6)
        }
        val box = ui.col().apply { setPadding(ui.dp(4), ui.dp(3), ui.dp(2), ui.dp(2)); background = bgDraw }
        val base = when (col) { 5 -> Pal.blue; 6 -> Pal.orange; else -> Color.WHITE }
        box.addView(ui.txt(dayNum.toString(), 13f, if (inMonth) base else Pal.dim, isToday || isSel))
        if (tot != null) {
            if (tot[0] > 0) box.addView(ui.txt("+" + Fmt.compact(tot[0]), 9.5f, Pal.green))
            if (tot[1] > 0) box.addView(ui.txt("−" + Fmt.compact(tot[1]), 9.5f, Pal.red))
        }
        box.setOnClickListener {
            val c = Calendar.getInstance(); c.timeInMillis = ts
            year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH); selected = ts
            a.reload()
        }
        return box
    }

    private fun summary(all: List<Entry>): View {
        val from = Dates.monthStart(year, month)
        val to = Dates.monthStart(year, month + 1)
        val list = all.filter { it.time >= from && it.time < to }
        val thu = list.filter { it.type == "THU" }.sumOf { it.amount }
        val chi = list.filter { it.type == "CHI" }.sumOf { it.amount }
        val sum = thu - chi
        val box = ui.row().apply { background = ui.round(Pal.panel, 14); setPadding(ui.dp(6), ui.dp(12), ui.dp(6), ui.dp(12)) }
        box.addView(summaryCol("Thu nhập", Store.money(thu), Pal.green), ui.lp(0, -2, 1f))
        box.addView(ui.divider(), ui.lp(ui.dp(1), ui.dp(36)))
        box.addView(summaryCol("Chi tiêu", Store.money(chi), Pal.red), ui.lp(0, -2, 1f))
        box.addView(ui.divider(), ui.lp(ui.dp(1), ui.dp(36)))
        box.addView(summaryCol("Tổng", (if (sum < 0) "−" else "") + Store.money(Math.abs(sum)), if (sum >= 0) Color.WHITE else Pal.red), ui.lp(0, -2, 1f))
        return box
    }

    private fun summaryCol(label: String, value: String, color: Int): View {
        val c = ui.col().apply { gravity = Gravity.CENTER }
        c.addView(ui.txt(label, 13f, Pal.muted).apply { gravity = Gravity.CENTER })
        c.addView(ui.txt(value, 14f, color, true).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(3), 0, 0) })
        return c
    }

    /** Biến động thu chi cả ngày đang chọn. */
    private fun detail(all: List<Entry>): View {
        val nextCal = Calendar.getInstance(); nextCal.timeInMillis = selected; nextCal.add(Calendar.DAY_OF_MONTH, 1)
        val day = all.filter { it.time >= selected && it.time < nextCal.timeInMillis }
        val thu = day.filter { it.type == "THU" }.sumOf { it.amount }
        val chi = day.filter { it.type == "CHI" }.sumOf { it.amount }
        val box = ui.col()
        box.addView(ui.txt(Dates.dayLabel(selected), 16f, Color.WHITE, true))
        val tot = ui.row().apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) }
        tot.addView(ui.txt("Thu +${Store.money(thu)}", 13f, Pal.green, true), ui.lp(0, -2, 1f))
        tot.addView(ui.txt("Chi −${Store.money(chi)}", 13f, Pal.red, true))
        box.addView(tot)
        if (day.isEmpty()) box.addView(ui.txt("Không có giao dịch trong ngày này.", 13.5f, Pal.muted).apply { setPadding(0, ui.dp(6), 0, ui.dp(6)) })
        day.forEach { e -> box.addView(Rows.entry(a, ui, e, false), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }
        return box
    }
}
