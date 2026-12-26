package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

/**
 * Mục "Tính lương" trong tab Tiện ích.
 *  - Danh sách người (chỉ tên, mức lương và tình hình tháng này).
 *  - Bấm vào một người: lịch tháng để chấm công. Chạm liên tiếp vào một ngày: chọn ô -> nửa ngày (cam) -> cả ngày (xanh) -> về như cũ.
 *    Số công, lương và thực lĩnh hiện ngay bên dưới, mỗi lần chạm đều được lưu luôn.
 */
class SalaryScreen(private val a: MainActivity, private val ui: Ui) {
    private val dialogs = SalaryDialogs(a, ui)
    private var year = Calendar.getInstance().get(Calendar.YEAR)
    private var month0 = Calendar.getInstance().get(Calendar.MONTH)
    private var selectedId: String? = null            // người đang mở lịch; null = đang ở danh sách

    /** Nút Quay lại: từ lịch của một người về danh sách. Trả về true nếu đã xử lý. */
    fun back(): Boolean { if (selectedId == null) return false; selectedId = null; return true }

    fun build(): View {
        val w = selectedId?.let { id -> Payroll.workers(a).firstOrNull { it.id == id } }
        if (w == null) selectedId = null              // người đã bị xóa
        return if (w != null) detail(w) else list()
    }

    private fun shift(delta: Int) {
        month0 += delta
        if (month0 < 0) { month0 = 11; year-- } else if (month0 > 11) { month0 = 0; year++ }
        a.reload()
    }

    private fun chip(label: String, color: Int): TextView =
        ui.txt(label, 11f, color, true).apply { background = ui.outline(Color.TRANSPARENT, color, 10, 1); setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2)) }

    // ================================================================ danh sách người

    private fun list(): View {
        val workers = Payroll.workers(a)
        val sheets = Payroll.sheets(a)
        val key = Payroll.monthKey(year, month0)
        val mm = Dates.two(month0 + 1)

        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(24)) }
        body.addView(ui.section(if (workers.isEmpty()) "NHÂN SỰ" else "NHÂN SỰ (${workers.size} người)"))
        if (workers.isEmpty()) {
            body.addView(ui.txt("Chưa có ai. Bấm \"＋ Thêm người\" để tạo người đầu tiên, chọn cách tính lương rồi chấm công trên lịch.", 14f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(12)) })
        }
        workers.forEach { w ->
            val s = sheets.firstOrNull { it.workerId == w.id && it.month == key }
            body.addView(row(w, s, mm), ui.lpM(-1, -2, 0f, 0, 0, 0, 8))
        }
        body.addView(ui.action("＋  Thêm người", Pal.blue) { dialogs.showWorker(null) { a.reload() } }, ui.lpM(-1, ui.dp(50), 0f, 0, 8, 0, 0))
        body.addView(ui.txt("Bấm vào tên một người để mở lịch và chấm công: chạm vào ngày để đánh dấu cả ngày hoặc nửa ngày.", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(14), ui.dp(4), 0) })
        scroll.addView(body)
        return scroll
    }

    private fun row(w: Worker, s: Sheet?, mm: String): View {
        val row = ui.row().apply {
            setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)); background = ui.round(Pal.panel, 14)
            setOnClickListener { selectedId = w.id; a.reload() }
        }
        val left = ui.col()
        left.addView(ui.txt(w.name, 16f, Color.WHITE, true))
        left.addView(ui.txt(SalaryDialogs.rateText(w), 12.5f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        val entered = s != null && s.hasData
        val detail = if (!entered) "Tháng $mm: chưa chấm công" else "Tháng $mm: ${fmtNum(s!!.qty)} công" + (if (s.otHours > 0.0) " · tăng ca ${fmtNum(s.otHours)} giờ" else "")
        left.addView(ui.txt(detail, 12.5f, if (entered) Pal.muted else Pal.dim).apply { setPadding(0, ui.dp(2), 0, 0) })
        row.addView(left, LinearLayout.LayoutParams(0, -2, 1f))

        val right = ui.col().apply { gravity = Gravity.END }
        if (entered) {
            val p = Payroll.calc(w, s!!)
            val shown = if (s.paid) s.paidAmount else p.net
            // Phải đặt rộng theo nội dung: mặc định trong cột dọc là "chiếm hết bề ngang" nên bị ép bằng độ rộng của nhãn Chưa trả
            right.addView(ui.txt(Store.money(shown), 16f, if (shown >= 0L) Pal.green else Pal.red, true),
                LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
            val chip = if (s.paid) chip("Đã trả", Pal.green) else if (p.net > 0L) chip("Chưa trả", Pal.orange) else chip("Không phải trả", Pal.muted)
            right.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(5); gravity = Gravity.END })
        } else {
            right.addView(ui.txt("—", 16f, Pal.dim, true), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
        }
        row.addView(right, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.dp(10) })
        row.addView(ui.txt("›", 24f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        return row
    }

    // ================================================================ lịch chấm công của một người

    private class Cell(val box: LinearLayout, val num: TextView, val sym: TextView)

    private fun styleCell(c: Cell, col: Int, isToday: Boolean, v: Double, picked: Boolean) {
        val full = v >= 1.0
        val half = v > 0.0 && v < 1.0
        val dark = Color.rgb(8, 28, 18)
        c.box.background = when {
            full -> ui.round(Pal.green, 9)
            half -> ui.round(Pal.orange, 9)
            picked -> ui.outline(Pal.select, Color.WHITE, 9, 2)          // đang chọn: nền sáng, viền trắng
            isToday -> ui.outline(Pal.cell, Pal.blue, 9, 2)
            else -> ui.round(Pal.cell, 9)
        }
        val plain = when (col) { 5 -> Pal.blue; 6 -> Pal.orange; else -> Color.WHITE }
        c.num.setTextColor(if (full || half) dark else plain)
        c.sym.setTextColor(dark)
        c.sym.text = if (full) "✓" else if (half) "½" else ""
    }

    private fun detail(w: Worker): View {
        val key = Payroll.monthKey(year, month0)
        val mm = Dates.two(month0 + 1)
        var sheet = Payroll.sheet(a, w.id, key) ?: Sheet(w.id, key, 0.0, 0.0, 0L, 0L, 0L, 0L, 0L)
        val marks = sheet.marks.toMutableMap()
        val picked = HashSet<Int>()                    // các ô đang ở trạng thái "chọn ô" (chưa có công, không lưu)
        val legacyQty = if (marks.isEmpty() && sheet.qty > 0.0) sheet.qty else 0.0     // công nhập tay từ bản cũ

        val first = Calendar.getInstance(); first.timeInMillis = Dates.monthStart(year, month0)
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7                         // thứ Hai = 0 ... Chủ nhật = 6
        val days = Dates.daysIn(year, month0)
        val now = Calendar.getInstance()
        val todayDay = if (now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) == month0) now.get(Calendar.DAY_OF_MONTH) else -1

        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(28)) }

        // --- đầu trang: quay lại, tên người, sửa
        val head = ui.row().apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(ui.txt("‹", 32f, Color.WHITE).apply { setPadding(ui.dp(8), 0, ui.dp(14), ui.dp(4)); setOnClickListener { selectedId = null; a.reload() } })
        val titles = ui.col()
        titles.addView(ui.txt(w.name, 20f, Color.WHITE, true))
        titles.addView(ui.txt(SalaryDialogs.rateText(w), 12.5f, Pal.muted))
        head.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(ui.txt("Sửa", 15f, Pal.blue, true).apply { setPadding(ui.dp(14), ui.dp(10), ui.dp(8), ui.dp(10)); setOnClickListener { dialogs.showWorker(w) { a.reload() } } })
        body.addView(head, ui.lp(-1, ui.dp(58)))

        // --- chọn tháng
        body.addView(ui.periodBar("$mm/$year", "(01/$mm - ${Dates.two(days)}/$mm)", { shift(-1) }, { shift(1) }) {
            a.pickDate(Dates.monthStart(year, month0)) { y, mo, _ -> year = y; month0 = mo; a.reload() }
        }, ui.lpM(-1, ui.dp(44), 0f, 0, 4, 0, 0))

        // --- chú thích màu
        val legend = ui.row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(ui.dp(6), 0, 0, 0) }
        fun legendItem(fill: Int, stroke: Int?, text: String, mark: String) {
            val sw = TextView(a).apply {
                gravity = Gravity.CENTER; textSize = 12f; setTextColor(Color.rgb(8, 28, 18)); this.text = mark
                background = if (stroke == null) ui.round(fill, 6) else ui.outline(fill, stroke, 6, 1)
            }
            legend.addView(sw, LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)).apply { rightMargin = ui.dp(6) })
            legend.addView(ui.txt(text, 13f, Color.WHITE), LinearLayout.LayoutParams(-2, -2).apply { rightMargin = ui.dp(16) })
        }
        legendItem(Pal.green, null, "Cả ngày", "✓")
        legendItem(Pal.orange, null, "Nửa ngày", "½")
        legendItem(Pal.select, Color.WHITE, "Đang chọn", "")
        body.addView(legend, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))
        body.addView(ui.txt("Chạm vào ngày: 1 lần = chọn ô, 2 lần = nửa ngày, 3 lần = cả ngày, 4 lần = về như cũ.", 12.5f, Pal.muted).apply { setPadding(ui.dp(6), ui.dp(6), 0, 0) })

        // --- lưới lịch
        val wk = ui.row()
        listOf("T.2", "T.3", "T.4", "T.5", "T.6", "T.7", "CN").forEachIndexed { i, n ->
            val color = when (i) { 5 -> Pal.blue; 6 -> Pal.orange; else -> Color.WHITE }
            wk.addView(ui.txt(n, 13f, color, true).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(6), 0, ui.dp(6)); background = ui.round(Pal.panel, 8) }, ui.lpM(0, -2, 1f, 1, 0, 1, 0))
        }
        body.addView(wk, ui.lpM(-1, -2, 0f, 0, 12, 0, 4))

        val cells = HashMap<Int, Cell>()
        val lower = ui.col()                          // phần tổng kết, vẽ lại mỗi lần chạm
        lateinit var renderLower: () -> Unit

        fun save() { sheet = sheet.withMarks(marks); Payroll.upsertSheet(a, sheet) }
        fun refreshAll() {
            cells.forEach { (d, c) -> styleCell(c, (offset + d - 1) % 7, d == todayDay, marks[d] ?: 0.0, d in picked) }
            save(); renderLower()
        }
        /** Chạm liên tiếp trên một ô: chọn ô -> nửa ngày -> cả ngày -> về như cũ (không đánh dấu). */
        fun tap(d: Int) {
            val cur = marks[d]
            when {
                cur == null && d !in picked -> picked.add(d)
                cur == null -> { picked.remove(d); marks[d] = 0.5 }
                cur < 1.0 -> marks[d] = 1.0
                else -> marks.remove(d)
            }
            cells[d]?.let { styleCell(it, (offset + d - 1) % 7, d == todayDay, marks[d] ?: 0.0, d in picked) }
            save(); renderLower()
        }

        val rows = (offset + days + 6) / 7
        var day = 1
        for (r in 0 until rows) {
            val line = ui.row()
            for (c in 0 until 7) {
                val idx = r * 7 + c
                if (idx < offset || day > days) {
                    line.addView(View(a), ui.lpM(0, ui.dp(56), 1f, 2, 2, 2, 2))
                } else {
                    val d = day
                    val box = ui.col().apply { gravity = Gravity.CENTER }
                    val num = ui.txt(d.toString(), 16f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
                    val sym = ui.txt("", 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
                    box.addView(num, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
                    box.addView(sym, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
                    val cell = Cell(box, num, sym)
                    styleCell(cell, c, d == todayDay, marks[d] ?: 0.0, false)
                    box.setOnClickListener { tap(d) }
                    cells[d] = cell
                    line.addView(box, ui.lpM(0, ui.dp(56), 1f, 2, 2, 2, 2))
                    day++
                }
            }
            body.addView(line)
        }

        // --- điền cả tháng (luôn hỏi xác nhận) và xóa hết
        fun fillMonth() {
            marks.clear(); picked.clear()
            for (d in 1..days) marks[d] = 1.0
            refreshAll()
        }
        fun askFillMonth() {
            val extra = if (marks.isNotEmpty()) "\n\nCác dấu chấm công hiện có của tháng này sẽ bị thay thế." else ""
            AlertDialog.Builder(a).setTitle("Điền cả tháng $mm/$year?")
                .setMessage("Đánh dấu cả $days ngày là đi làm cả ngày ($days công).$extra")
                .setNegativeButton("Hủy", null).setPositiveButton("Điền cả tháng") { _, _ -> fillMonth() }.show()
        }
        fun askClear() {
            if (marks.isEmpty() && picked.isEmpty()) return
            AlertDialog.Builder(a).setTitle("Xóa hết dấu chấm công?")
                .setMessage("Toàn bộ dấu chấm công của tháng $mm/$year sẽ bị xóa.")
                .setNegativeButton("Hủy", null).setPositiveButton("Xóa hết") { _, _ -> marks.clear(); picked.clear(); refreshAll() }.show()
        }
        fun quick(label: String, color: Int, click: () -> Unit): TextView =
            ui.txt(label, 13.5f, color, true).apply {
                gravity = Gravity.CENTER; background = ui.outline(Color.TRANSPARENT, color, 10, 1)
                setPadding(ui.dp(4), ui.dp(11), ui.dp(4), ui.dp(11)); setOnClickListener { click() }
            }
        val quickRow = ui.row()
        quickRow.addView(quick("Điền 1 tháng", Pal.blue) { askFillMonth() }, ui.lpM(0, -2, 1f, 0, 0, 4, 0))
        quickRow.addView(quick("Xóa hết", Pal.red) { askClear() }, ui.lpM(0, -2, 1f, 4, 0, 0, 0))
        body.addView(quickRow, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))

        // --- tổng kết: số công, lương, thực lĩnh, nút ghi chi
        fun kv(label: String, value: String, valueColor: Int, sub: String? = null, bold: Boolean = false): View {
            val r = ui.row().apply { setPadding(0, ui.dp(5), 0, ui.dp(5)) }
            val l = ui.col()
            l.addView(ui.txt(label, if (bold) 15f else 14f, if (bold) Color.WHITE else Pal.muted, bold))
            if (sub != null) l.addView(ui.txt(sub, 12f, Pal.dim))
            r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(ui.txt(value, if (bold) 20f else 14.5f, valueColor, bold))
            return r
        }

        renderLower = {
            lower.removeAllViews()
            val p = Payroll.calc(w, sheet)
            val q = sheet.qty
            val fullDays = marks.values.count { it >= 1.0 }
            val halfDays = marks.size - fullDays

            val card = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(14)); background = ui.round(Pal.panel, 18) }
            val top = ui.row().apply { gravity = Gravity.BOTTOM }
            top.addView(ui.txt(fmtNum(q), 34f, Color.WHITE, true))
            top.addView(ui.txt("  công", 16f, Pal.muted).apply { setPadding(0, 0, 0, ui.dp(5)) })
            card.addView(top)
            val detail = if (legacyQty > 0.0 && marks.isEmpty()) "Số công nhập tay từ phiên bản cũ. Chạm vào lịch để chấm lại theo từng ngày."
                         else "Cả ngày: $fullDays   ·   Nửa ngày: $halfDays"
            card.addView(ui.txt(detail, 13f, if (legacyQty > 0.0 && marks.isEmpty()) Pal.orange else Pal.muted).apply { setPadding(0, ui.dp(2), 0, ui.dp(10)) })
            card.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 0, 0, 0, 6))

            val formula = when (w.mode) {
                Payroll.MONTH -> "${Store.money(w.rate)} × ${fmtNum(q)}/${fmtNum(w.stdDays)} công"
                Payroll.HOUR -> "${fmtNum(q)} công × 8 giờ × ${Store.money(w.rate)}"
                else -> "${fmtNum(q)} công × ${Store.money(w.rate)}"
            }
            card.addView(kv("Lương theo công", Store.money(p.base), Color.WHITE, formula))
            if (sheet.otHours > 0.0 || p.ot > 0L) card.addView(kv("Tăng ca ${fmtNum(sheet.otHours)} giờ", "+ " + Store.money(p.ot), Pal.green))
            if (p.bonus > 0L) card.addView(kv("Thưởng / phụ cấp", "+ " + Store.money(p.bonus), Pal.green))
            if (p.deduct > 0L) card.addView(kv("Khấu trừ", "− " + Store.money(p.deduct), Pal.red))
            if (p.advance > 0L) card.addView(kv("Đã ứng trước", "− " + Store.money(p.advance), Pal.red))
            card.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 0, 6, 0, 6))
            card.addView(kv("THỰC LĨNH", Store.money(p.net), if (p.net >= 0L) Pal.green else Pal.red, null, true))
            lower.addView(card, ui.lpM(-1, -2, 0f, 0, 0, 0, 0))

            lower.addView(ui.txt("＋  Tăng ca, thưởng, khấu trừ, ứng trước", 14.5f, Pal.blue, true).apply {
                gravity = Gravity.CENTER; background = ui.outline(Color.TRANSPARENT, Pal.blue, 12, 1)
                setPadding(ui.dp(8), ui.dp(13), ui.dp(8), ui.dp(13)); setOnClickListener { dialogs.showExtras(w, key) { a.reload() } }
            }, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))

            if (sheet.paid) {
                lower.addView(ui.txt("✓ Đã ghi vào sổ chi ${Store.money(sheet.paidAmount)} lúc ${Dates.stamp(sheet.paidTime)}", 13.5f, Pal.green, true).apply { setPadding(ui.dp(4), ui.dp(14), 0, 0) })
                if (sheet.paidAmount != p.net) lower.addView(ui.txt("Số tính hiện tại là ${Store.money(p.net)}, khác với số đã ghi.", 12.5f, Pal.orange).apply { setPadding(ui.dp(4), ui.dp(2), 0, 0) })
                lower.addView(ui.txt("Bỏ đánh dấu đã trả", 13.5f, Pal.blue, true).apply {
                    setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(4)); setOnClickListener { dialogs.unmarkPaid(w, key) { a.reload() } }
                })
            } else {
                lower.addView(ui.action("Trả lương → ghi vào sổ chi", Pal.green) { dialogs.confirmPay(w, key) { a.reload() } }, ui.lpM(-1, ui.dp(50), 0f, 0, 12, 0, 0))
            }
        }
        renderLower()
        body.addView(lower, ui.lpM(-1, -2, 0f, 0, 16, 0, 0))

        scroll.addView(body)
        return scroll
    }
}
