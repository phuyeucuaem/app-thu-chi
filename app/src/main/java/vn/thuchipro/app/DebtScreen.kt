package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import java.util.Calendar

/**
 * Tiện ích "Sổ nợ": ghi ai đang nợ mình (cho vay) và mình đang nợ ai (đi vay), trả dần từng lần, hạn trả có chuông nhắc.
 * Sổ nợ tách riêng, không tự cộng / trừ vào số dư Thu Chi.
 */
class DebtScreen(private val a: MainActivity, private val ui: Ui) {
    private val f = Forms(a, ui)
    private var openId: String? = null          // đang xem chi tiết khoản nợ nào (null = danh sách)
    private var showDone = false                // danh sách: false = đang nợ, true = đã trả xong

    /** Nút Quay lại: đang xem chi tiết thì về danh sách. */
    fun back(): Boolean { if (openId == null) return false; openId = null; return true }

    fun title(): String = openId?.let { Debts.get(a, it)?.person } ?: "Sổ nợ"

    fun build(): View {
        val id = openId
        val d = if (id == null) null else Debts.get(a, id)
        if (id != null && d == null) openId = null
        return if (d != null) detail(d) else list()
    }

    private fun money(v: Long) = Store.money(v)

    // ================================================================ danh sách

    private fun list(): View {
        val now = System.currentTimeMillis()
        val all = Debts.all(a)
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(24)) }

        val sum = ui.row().apply { setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)); background = ui.round(Pal.panel, 16) }
        val l = ui.col(); val r = ui.col()
        l.addView(ui.txt("HỌ NỢ MÌNH", 11.5f, Pal.muted, true))
        l.addView(ui.txt(money(Debts.totalRemaining(all, true)), 17f, Pal.green, true).apply { setPadding(0, ui.dp(4), 0, 0) })
        l.addView(ui.txt("${Debts.countOpen(all, true)} khoản", 12f, Pal.muted))
        r.addView(ui.txt("MÌNH NỢ HỌ", 11.5f, Pal.muted, true))
        r.addView(ui.txt(money(Debts.totalRemaining(all, false)), 17f, Pal.red, true).apply { setPadding(0, ui.dp(4), 0, 0) })
        r.addView(ui.txt("${Debts.countOpen(all, false)} khoản", 12f, Pal.muted))
        sum.addView(l, ui.lp(0, -2, 1f)); sum.addView(r, ui.lp(0, -2, 1f))
        body.addView(sum)

        body.addView(ui.action("＋  Thêm khoản nợ", Pal.blue) { showForm(null) }, ui.lpM(-1, ui.dp(50), 0f, 0, 14, 0, 0))
        body.addView(ui.tabs(listOf("Đang nợ", "Đã trả xong"), if (showDone) 1 else 0, listOf(Pal.blue, Pal.blue)) { showDone = it == 1; a.reload() }, ui.lpM(-1, -2, 0f, 0, 10, 0, 0))

        val shown = Debts.sorted(all).filter { Debts.isDone(it) == showDone }
        if (shown.isEmpty()) body.addView(ui.txt(
            if (all.isEmpty()) "Chưa có khoản nợ nào. Bấm \"Thêm khoản nợ\" để ghi người vay, số tiền và hạn trả." else if (showDone) "Chưa có khoản nào trả xong." else "Không còn khoản nào đang nợ.",
            14f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(16), ui.dp(4), ui.dp(8)) })
        shown.forEach { body.addView(card(it, now), ui.lpM(-1, -2, 0f, 0, 12, 0, 0)) }
        body.addView(f.hint("Sổ nợ tách riêng, không tự cộng hay trừ vào số dư Thu Chi. Khoản có hạn trả sẽ báo chuông trước 1 ngày và đúng ngày hạn."))
        scroll.addView(body)
        return scroll
    }

    private fun dueColor(level: Int): Int = when (level) { 2 -> Pal.red; 1 -> Pal.orange; 3 -> Pal.green; else -> Pal.muted }

    private fun card(d: DebtItem, now: Long): View {
        val card = f.card().apply { setOnClickListener { openId = d.id; a.reload() } }
        val top = ui.row()
        top.addView(ui.txt(d.person, 16f, Color.WHITE, true), ui.lp(0, -2, 1f))
        top.addView(ui.txt(money(Debts.remaining(d)), 16f, if (d.lend) Pal.green else Pal.red, true))
        card.addView(top)
        card.addView(ui.txt((if (d.lend) "Họ nợ mình" else "Mình nợ họ") + " · gốc ${money(d.amount)}" + (if (Debts.paid(d) > 0) " · đã trả ${money(Debts.paid(d))}" else ""), 12.5f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, ui.dp(8)) })
        card.addView(f.bar(if (d.amount > 0) (Debts.paid(d) * 100 / d.amount).toInt() else 100, if (d.lend) Pal.green else Pal.red))
        val (label, level) = Debts.dueInfo(d, now)
        val foot = ui.row().apply { setPadding(0, ui.dp(8), 0, ui.dp(6)) }
        foot.addView(ui.txt(label, 13f, dueColor(level), level != 0), ui.lp(0, -2, 1f))
        if (d.due > 0 && !Debts.isDone(d)) foot.addView(ui.txt("Hạn " + f.day(d.due), 12.5f, Pal.muted))
        card.addView(foot)
        return card
    }

    // ================================================================ chi tiết một khoản

    private fun detail(d: DebtItem): View {
        val now = System.currentTimeMillis()
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(24)) }
        val col = if (d.lend) Pal.green else Pal.red
        val done = Debts.isDone(d)

        val card = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16)); background = ui.round(Pal.panel, 18) }
        card.addView(ui.txt(if (d.lend) "HỌ NỢ MÌNH · CÒN LẠI" else "MÌNH NỢ HỌ · CÒN LẠI", 12f, Pal.muted))
        card.addView(ui.txt(money(Debts.remaining(d)), 29f, if (done) Pal.green else col, true).apply { setPadding(0, ui.dp(6), 0, ui.dp(10)) })
        card.addView(f.bar(if (d.amount > 0) (Debts.paid(d) * 100 / d.amount).toInt() else 100, col))
        val sums = ui.row().apply { setPadding(0, ui.dp(10), 0, 0) }
        sums.addView(ui.txt("Gốc\n${money(d.amount)}", 13.5f, Color.WHITE), ui.lp(0, -2, 1f))
        sums.addView(ui.txt("Đã trả\n${money(Debts.paid(d))}", 13.5f, Pal.green), ui.lp(0, -2, 1f))
        card.addView(sums)
        body.addView(card)

        val info = f.card().apply { setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12)) }
        info.addView(ui.txt("Ngày vay: " + f.day(d.date), 13.5f, Color.WHITE))
        val (label, level) = Debts.dueInfo(d, now)
        info.addView(ui.txt(if (d.due > 0) "Hạn trả: ${f.day(d.due)} · $label" else label, 13.5f, dueColor(level), level != 0).apply { setPadding(0, ui.dp(4), 0, 0) })
        if (d.due > 0 && !done) info.addView(ui.txt(if (d.remind) "Có chuông nhắc trước 1 ngày và đúng ngày hạn" else "Không nhắc khi đến hạn", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, 0) })
        if (d.note.isNotBlank()) info.addView(ui.txt(d.note, 13f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, 0) })
        body.addView(info, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))

        val actions = ui.row().apply { setPadding(0, ui.dp(14), 0, 0) }
        if (!done) {
            actions.addView(ui.action(if (d.lend) "＋  Họ trả tiền" else "＋  Mình trả tiền", col) { showPay(d) }, ui.lp(0, ui.dp(50), 1.4f))
            actions.addView(ui.gap(), ui.lp(ui.dp(8), 1))
        }
        actions.addView(ui.action("Sửa", Pal.select) { showForm(d) }, ui.lp(0, ui.dp(50), 1f))
        actions.addView(ui.gap(), ui.lp(ui.dp(8), 1))
        actions.addView(ui.action("Xóa", Pal.select) { confirmDelete(d) }, ui.lp(0, ui.dp(50), 1f))
        body.addView(actions)

        body.addView(ui.section("LỊCH SỬ TRẢ"))
        if (d.payments.isEmpty()) body.addView(ui.txt("Chưa trả lần nào.", 14f, Pal.muted).apply { setPadding(ui.dp(4), 0, 0, ui.dp(6)) })
        d.payments.sortedByDescending { it.time }.forEach { p ->
            val row = ui.row().apply { setPadding(ui.dp(13), ui.dp(8), ui.dp(6), ui.dp(8)); background = ui.round(Pal.panel, 12) }
            val left = ui.col()
            left.addView(ui.txt(f.day(p.time) + " " + Dates.timeLabel(p.time), 13.5f, Color.WHITE))
            if (p.note.isNotBlank()) left.addView(ui.txt(p.note, 12f, Pal.muted))
            row.addView(left, ui.lp(0, -2, 1f))
            row.addView(ui.txt(money(p.amount), 15f, Pal.green, true))
            row.addView(f.icon(R.drawable.ic_trash, "Xóa lần trả này") { confirmDeletePayment(d, p) }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)).apply { leftMargin = ui.dp(4) })
            body.addView(row, ui.lpM(-1, -2, 0f, 0, 0, 0, 8))
        }
        scroll.addView(body)
        return scroll
    }

    private fun confirmDelete(d: DebtItem) {
        AlertDialog.Builder(a).setTitle("Xóa khoản nợ?").setMessage("Xóa khoản nợ của ${d.person} cùng lịch sử trả?")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> Debts.delete(a, d.id); openId = null; a.reload() }.show()
    }

    private fun confirmDeletePayment(d: DebtItem, p: Payment) {
        AlertDialog.Builder(a).setTitle("Xóa lần trả này?").setMessage("Xóa lần trả ${money(p.amount)} ngày ${f.day(p.time)}? Số còn lại sẽ tăng lên tương ứng.")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> Debts.removePayment(a, d.id, p.id); a.reload() }.show()
    }

    // ================================================================ hộp nhập

    /** Ghi một lần trả: mặc định điền sẵn số còn lại (trả hết), sửa nhỏ hơn để trả từng phần. */
    private fun showPay(d: DebtItem) {
        val rest = Debts.remaining(d)
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        val amount = f.money("Số tiền trả (VNĐ)", rest)
        val note = f.text("Ghi chú (không bắt buộc)", "", true)
        box.addView(amount); box.addView(note)
        box.addView(f.hint("Còn lại ${money(rest)}. Nhập số nhỏ hơn nếu chỉ trả một phần."))
        val dialog = AlertDialog.Builder(a).setTitle(if (d.lend) "${d.person} trả tiền" else "Mình trả ${d.person}").setView(box)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit() {
            val n = parseMoney(amount.text.toString())
            if (n == null || n <= 0) { amount.error = "Nhập số tiền hợp lệ"; amount.requestFocus(); return }
            if (n > rest) { amount.error = "Lớn hơn số còn lại (${money(rest)})"; amount.requestFocus(); return }
            Debts.addPayment(a, d.id, Payment(Debts.newId(), System.currentTimeMillis(), n, note.text.toString().trim()))
            dialog.dismiss(); a.reload()
        }
        dialog.setOnShowListener { amount.requestFocus(); dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }

    /** Hộp thêm / sửa khoản nợ. */
    private fun showForm(editing: DebtItem?) {
        var lend = editing?.lend ?: true
        var date = editing?.date ?: System.currentTimeMillis()
        var due = editing?.due ?: 0L
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(4)) }
        box.addView(f.choice(listOf("Họ nợ mình", "Mình nợ họ"), if (lend) 0 else 1, listOf(Pal.green, Pal.red)) { lend = it == 0 })
        val person = f.text("Tên người (ví dụ: Anh Nam)", editing?.person ?: "")
        val amount = f.money("Số tiền gốc (VNĐ)", editing?.amount ?: 0L)
        val note = f.text("Ghi chú (không bắt buộc)", editing?.note ?: "", true)
        box.addView(person); box.addView(amount); box.addView(note)

        val dateBtn = f.button("")
        fun renderDate() { dateBtn.text = "Ngày vay: " + f.day(date) + "   ›" }
        renderDate()
        dateBtn.setOnClickListener { a.pickDate(date) { y, m, dd -> date = Dates.dayStart(y, m, dd) + 12 * 3_600_000L; renderDate() } }
        box.addView(dateBtn)

        val remind = Switch(a).apply { text = "Nhắc khi đến hạn (chuông)"; setTextColor(Color.WHITE); isChecked = editing?.remind ?: true }
        val dueBtn = f.button("")
        fun renderDue() {
            dueBtn.text = if (due > 0) "Hạn trả: " + f.day(due) + "   ›" else "Hạn trả: chưa đặt   ›"
            remind.visibility = if (due > 0) View.VISIBLE else View.GONE
        }
        renderDue()
        dueBtn.setOnClickListener { a.pickDate(if (due > 0) due else System.currentTimeMillis() + 7 * 86_400_000L) { y, m, dd -> due = Dates.dayStart(y, m, dd) + 12 * 3_600_000L; renderDue() } }
        box.addView(dueBtn)
        box.addView(ui.txt("Bỏ hạn trả", 13f, Pal.muted).apply { setPadding(ui.dp(2), 0, ui.dp(2), ui.dp(8)); setOnClickListener { due = 0L; renderDue() } })
        box.addView(remind)
        val scroll = ScrollView(a); scroll.addView(box)

        val dialog = AlertDialog.Builder(a).setTitle(if (editing == null) "Thêm khoản nợ" else "Sửa khoản nợ").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit() {
            val n = parseMoney(amount.text.toString()); val who = person.text.toString().trim()
            if (who.isBlank()) { person.error = "Hãy nhập tên người"; person.requestFocus(); return }
            if (n == null || n <= 0) { amount.error = "Nhập số tiền hợp lệ"; amount.requestFocus(); return }
            val saved = DebtItem(editing?.id ?: Debts.newId(), who, lend, n, date, due, note.text.toString().trim(), remind.isChecked, editing?.payments ?: emptyList())
            Debts.upsert(a, saved)
            if (due > 0 && saved.remind && !Debts.isDone(saved) && !Reminder.allowed(a)) Reminder.ensurePermission(a, true)
            dialog.dismiss(); a.reload()
        }
        dialog.setOnShowListener { dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }
}
