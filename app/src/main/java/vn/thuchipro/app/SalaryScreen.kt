package vn.thuchipro.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

/** Mục "Tính lương" trong tab Tiện ích: chọn tháng, xem lương từng người, bấm vào một người để nhập công và tính. */
class SalaryScreen(private val a: MainActivity, private val ui: Ui) {
    private val dialogs = SalaryDialogs(a, ui)
    private var year = Calendar.getInstance().get(Calendar.YEAR)
    private var month0 = Calendar.getInstance().get(Calendar.MONTH)

    private fun shift(delta: Int) {
        month0 += delta
        if (month0 < 0) { month0 = 11; year-- } else if (month0 > 11) { month0 = 0; year++ }
        a.reload()
    }

    private fun chip(label: String, color: Int): TextView =
        ui.txt(label, 11f, color, true).apply { background = ui.outline(Color.TRANSPARENT, color, 10, 1); setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2)) }

    fun build(onBack: () -> Unit): View {
        val workers = Payroll.workers(a)
        val sheets = Payroll.sheets(a)
        val key = Payroll.monthKey(year, month0)

        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(10), ui.dp(18), ui.dp(24)) }

        // Đầu trang: nút quay lại mục Tiện ích
        val head = ui.row().apply { setOnClickListener { onBack() } }
        head.addView(ui.txt("‹", 30f, Color.WHITE).apply { setPadding(0, 0, ui.dp(10), ui.dp(4)) })
        head.addView(ui.txt("Tính lương", 20f, Color.WHITE, true))
        body.addView(head, ui.lp(-2, ui.dp(48)))

        // Chọn tháng
        val m = Dates.two(month0 + 1)
        body.addView(ui.periodBar("$m/$year", "(01/$m - ${Dates.two(Dates.daysIn(year, month0))}/$m)", { shift(-1) }, { shift(1) }) {
            a.pickDate(Dates.monthStart(year, month0)) { y, mo, _ -> year = y; month0 = mo; a.reload() }
        }, ui.lpM(-1, ui.dp(44), 0f, 0, 6, 0, 0))

        // Dòng tính của từng người trong tháng đang chọn
        class Item(val w: Worker, val s: Sheet?, val p: Pay?)
        val items = workers.map { w ->
            val s = sheets.firstOrNull { it.workerId == w.id && it.month == key }
            Item(w, s, if (s == null) null else Payroll.calc(w, s))
        }
        val total = items.sumOf { if (it.s != null && it.p != null) Payroll.amountOf(it.p, it.s) else 0L }
        val paid = items.sumOf { if (it.s != null && it.s.paid) it.s.paidAmount else 0L }

        val card = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16)); background = ui.round(Pal.panel, 18) }
        card.addView(ui.txt("TỔNG LƯƠNG THÁNG $m/$year", 12f, Pal.muted))
        card.addView(ui.txt(Store.money(total), 28f, Color.WHITE, true).apply { setPadding(0, ui.dp(6), 0, ui.dp(12)) })
        val sums = ui.row()
        sums.addView(ui.txt("✓ Đã trả\n${Store.money(paid)}", 14f, Pal.green), ui.lp(0, -2, 1f))
        sums.addView(ui.txt("Còn phải trả\n${Store.money(total - paid)}", 14f, Pal.orange), ui.lp(0, -2, 1f))
        card.addView(sums)
        body.addView(card, ui.lpM(-1, -2, 0f, 0, 14, 0, 0))

        body.addView(ui.section(if (workers.isEmpty()) "NHÂN SỰ" else "NHÂN SỰ (${workers.size} người)"))
        if (workers.isEmpty()) {
            body.addView(ui.txt("Chưa có ai. Bấm \"＋ Thêm người\" để tạo người đầu tiên, chọn cách tính lương rồi nhập công từng tháng.", 14f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(12)) })
        }
        items.forEach { it0 -> body.addView(row(it0.w, it0.s, it0.p, key), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }

        body.addView(ui.action("＋  Thêm người", Pal.blue) { dialogs.showWorker(null) { a.reload() } }, ui.lpM(-1, ui.dp(50), 0f, 0, 8, 0, 0))
        body.addView(ui.txt("Bấm vào một người để nhập công, tăng ca, thưởng, khấu trừ và tiền đã ứng. Nhập xong có thể ghi thẳng khoản chi lương vào sổ.", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(14), ui.dp(4), 0) })

        scroll.addView(body)
        return scroll
    }

    private fun row(w: Worker, s: Sheet?, p: Pay?, key: Int): View {
        val row = ui.row().apply {
            setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)); background = ui.round(Pal.panel, 14)
            setOnClickListener { dialogs.showSheet(w, key) { a.reload() } }
        }
        val left = ui.col()
        left.addView(ui.txt(w.name, 16f, Color.WHITE, true))
        left.addView(ui.txt(SalaryDialogs.rateText(w), 12.5f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        val detail = when {
            s == null -> "Chưa nhập công tháng này"
            else -> {
                val q = when (w.mode) {
                    Payroll.HOUR -> "${fmtNum(s.qty)} giờ"
                    Payroll.MONTH -> "${fmtNum(s.qty)}/${fmtNum(w.stdDays)} ngày công"
                    else -> "${fmtNum(s.qty)} ngày công"
                }
                if (s.otHours > 0.0) "$q · tăng ca ${fmtNum(s.otHours)} giờ" else q
            }
        }
        left.addView(ui.txt(detail, 12.5f, if (s == null) Pal.dim else Pal.muted).apply { setPadding(0, ui.dp(2), 0, 0) })
        row.addView(left, LinearLayout.LayoutParams(0, -2, 1f))

        val right = ui.col().apply { gravity = Gravity.END }
        if (s != null && p != null) {
            val shown = if (s.paid) s.paidAmount else p.net
            right.addView(ui.txt(Store.money(shown), 16f, if (shown >= 0L) Pal.green else Pal.red, true))
            val chip = if (s.paid) chip("Đã trả", Pal.green) else if (p.net > 0L) chip("Chưa trả", Pal.orange) else chip("Không phải trả", Pal.muted)
            right.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(5); gravity = Gravity.END })
        } else {
            right.addView(ui.txt("—", 16f, Pal.dim, true))
        }
        row.addView(right, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.dp(10) })
        row.addView(ui.txt("›", 24f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        return row
    }
}
