package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.util.Calendar

/**
 * Tiện ích "Thu chi lặp lại": khoản thu / chi xảy ra đều đặn (tiền nhà, tiền net, lương...). Đến hạn app tự ghi vào Thu Chi
 * lúc 08:00 (kể cả khi chưa mở app), có thông báo êm báo đã ghi.
 */
class RecurringScreen(private val a: MainActivity, private val ui: Ui) {
    private val f = Forms(a, ui)

    fun title(): String = "Thu chi lặp lại"

    fun build(): View {
        val now = System.currentTimeMillis()
        val list = Recurring.all(a)
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(24)) }
        body.addView(ui.txt("Khoản thu hoặc chi lặp đi lặp lại như tiền nhà, tiền mạng, lương. Đến ngày app tự ghi vào Thu Chi lúc ${Dates.two(Recurring.HOUR)}:00.", 13f, Pal.muted))

        if (list.any { it.enabled }) {
            val sum = ui.row().apply { setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12)); background = ui.round(Pal.panel, 14) }
            sum.addView(ui.txt("Ước tính mỗi tháng\n+ ${Store.money(Recurring.monthlyEstimate(list, "THU"))}", 13f, Pal.green), ui.lp(0, -2, 1f))
            sum.addView(ui.txt("\n− ${Store.money(Recurring.monthlyEstimate(list, "CHI"))}", 13f, Pal.red), ui.lp(0, -2, 1f))
            body.addView(sum, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))
        }
        body.addView(ui.action("＋  Thêm khoản lặp lại", Pal.blue) { showForm(null) }, ui.lpM(-1, ui.dp(50), 0f, 0, 14, 0, 0))

        if (list.isEmpty()) body.addView(ui.txt("Chưa có khoản nào. Bấm \"Thêm khoản lặp lại\" để tạo, ví dụ: Tiền nhà 3.000.000 đ, hằng tháng, ngày 5.", 14f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(16), ui.dp(4), ui.dp(8)) })
        list.sortedWith(compareBy({ !it.enabled }, { Recurring.nextAfter(it, now) })).forEach { body.addView(card(it, now), ui.lpM(-1, -2, 0f, 0, 12, 0, 0)) }
        scroll.addView(body)
        return scroll
    }

    private fun card(r: RecurItem, now: Long): View {
        val thu = r.type == "THU"
        val card = f.card().apply { alpha = if (r.enabled) 1f else 0.62f }
        val top = ui.row()
        top.addView(ui.txt(r.category, 16f, Color.WHITE, true), ui.lp(0, -2, 1f))
        top.addView(ui.txt((if (thu) "+ " else "− ") + Store.money(r.amount), 16f, if (thu) Pal.green else Pal.red, true))
        card.addView(top)
        val tags = ui.row().apply { setPadding(0, ui.dp(7), 0, 0) }
        tags.addView(f.chip(Recurring.repeatLabel(r.repeat), Pal.blue))
        tags.addView(f.chip(if (thu) "Thu" else "Chi", if (thu) Pal.green else Pal.red), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.dp(6) })
        card.addView(tags)
        card.addView(ui.txt(Recurring.whenLabel(r), 13.5f, Color.WHITE).apply { setPadding(0, ui.dp(8), 0, 0) })
        val next = Recurring.nextAfter(r, now)
        card.addView(ui.txt(if (r.enabled) "Lần tới: ${Dates.dayLabel(next)}" else "Đang tạm dừng", 13f, if (r.enabled) Pal.muted else Pal.orange).apply { setPadding(0, ui.dp(3), 0, 0) })
        if (r.note.isNotBlank()) card.addView(ui.txt(r.note, 13f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        val foot = ui.row().apply { setPadding(0, ui.dp(6), 0, 0) }
        foot.addView(ui.txt(if (r.enabled) "Tạm dừng" else "Tiếp tục", 13.5f, if (r.enabled) Pal.muted else Pal.green, true).apply {
            setPadding(0, ui.dp(8), ui.dp(12), ui.dp(8)); setOnClickListener { toggle(r) }
        }, ui.lp(0, -2, 1f))
        foot.addView(f.icon(R.drawable.ic_edit, "Sửa khoản lặp lại") { showForm(r) }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
        foot.addView(f.icon(R.drawable.ic_trash, "Xóa khoản lặp lại") { confirmDelete(r) }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
        card.addView(foot)
        return card
    }

    private fun toggle(r: RecurItem) {
        Recurring.upsert(a, r.copy(enabled = !r.enabled))
        if (!r.enabled) {                       // bật lại: các lần trong lúc tạm dừng không ghi bù, tính từ bây giờ
            val now = System.currentTimeMillis()
            val missed = Recurring.due(r.copy(enabled = true), now)
            if (missed.isNotEmpty()) Recurring.upsert(a, r.copy(enabled = true, lastGen = missed.last()))
        }
        Recurring.schedule(a); a.reload()
    }

    private fun confirmDelete(r: RecurItem) {
        AlertDialog.Builder(a).setTitle("Xóa khoản lặp lại?")
            .setMessage("Xóa \"${r.category}\"? Các giao dịch đã được ghi trước đó vẫn được giữ lại.")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> Recurring.delete(a, r.id); Recurring.schedule(a); a.reload() }.show()
    }

    /** Hộp thêm / sửa một khoản lặp lại. */
    private fun showForm(editing: RecurItem?) {
        var type = editing?.type ?: "CHI"
        var repeat = editing?.repeat ?: Recurring.MONTHLY
        val c0 = Calendar.getInstance()
        var y = editing?.year ?: c0.get(Calendar.YEAR); var m = editing?.month ?: (c0.get(Calendar.MONTH) + 1); var d = editing?.day ?: c0.get(Calendar.DAY_OF_MONTH)

        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(4)) }
        val cat = f.text("", editing?.category ?: "")
        fun catHint() { cat.hint = if (type == "THU") "Nguồn tiền (ví dụ: Lương, tiền thuê nhà)" else "Mục đích chi (ví dụ: Tiền nhà, tiền mạng)" }
        catHint()
        box.addView(f.choice(listOf("Khoản chi", "Khoản thu"), if (type == "CHI") 0 else 1, listOf(Pal.red, Pal.green)) { type = if (it == 0) "CHI" else "THU"; catHint() })
        val amount = f.money("Số tiền (VNĐ)", editing?.amount ?: 0L)
        box.addView(amount); box.addView(cat)
        val note = f.text("Ghi chú (không bắt buộc)", editing?.note ?: "", true)
        box.addView(note)
        box.addView(ui.txt("Lặp lại", 12.5f, Pal.muted).apply { setPadding(ui.dp(2), ui.dp(12), 0, ui.dp(6)) })
        box.addView(f.choice(listOf("Hằng ngày", "Hằng tuần", "Hằng tháng", "Hằng năm"), repeat - 1, listOf(Pal.blue)) { repeat = it + 1 })
        val dateBtn = f.button("")
        fun renderDate() { dateBtn.text = "Bắt đầu: " + Dates.two(d) + "/" + Dates.two(m) + "/" + y + "   ›" }
        renderDate()
        dateBtn.setOnClickListener { a.pickDate(Dates.dayStart(y, m - 1, d)) { yy, mm, dd -> y = yy; m = mm + 1; d = dd; renderDate() } }
        box.addView(dateBtn)
        box.addView(f.hint("Chọn ngày bắt đầu trong quá khứ thì các lần đã qua được ghi bù ngay (tối đa ${Recurring.MAX_BACKFILL} lần)."))
        val scroll = ScrollView(a); scroll.addView(box)

        val dialog = AlertDialog.Builder(a).setTitle(if (editing == null) "Thêm khoản lặp lại" else "Sửa khoản lặp lại").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit() {
            val n = parseMoney(amount.text.toString()); val cText = cat.text.toString().trim()
            if (n == null || n <= 0) { amount.error = "Nhập số tiền hợp lệ"; amount.requestFocus(); return }
            if (cText.isBlank()) { cat.error = "Hãy nhập tên khoản"; cat.requestFocus(); return }
            Recurring.upsert(a, RecurItem(editing?.id ?: Recurring.newId(), type, n, cText, note.text.toString().trim(), repeat, y, m, d, editing?.lastGen ?: 0L, editing?.enabled ?: true))
            val made = Recurring.run(a)         // ngày bắt đầu trong quá khứ / hôm nay đã qua giờ ghi: ghi ngay
            Recurring.schedule(a)
            dialog.dismiss(); a.reload()
            if (made.isNotEmpty()) Toast.makeText(a, "Đã ghi ${made.size} giao dịch vào Thu Chi", Toast.LENGTH_LONG).show()
        }
        dialog.setOnShowListener { dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }
}
