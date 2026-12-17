package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Hộp thoại của mục Tính lương: bảng lương một người trong một tháng, và thêm / sửa / xóa người. */
class SalaryDialogs(private val a: MainActivity, private val ui: Ui) {

    companion object {
        fun unit(mode: Int): String = when (mode) { Payroll.HOUR -> "giờ"; Payroll.MONTH -> "tháng"; else -> "ngày" }
        fun rateText(w: Worker): String = Store.money(w.rate) + "/" + unit(w.mode)
        fun monthLabel(m: Int): String = Dates.two(m % 100) + "/" + (m / 100)
    }

    private fun label(s: String): TextView = ui.txt(s, 12.5f, Pal.muted).apply { setPadding(0, ui.dp(12), 0, 0) }

    private fun field(hint: String, init: String, type: Int, last: Boolean): EditText =
        EditText(a).apply {
            this.hint = hint; inputType = type
            imeOptions = if (last) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT
            setTextColor(Color.WHITE); setHintTextColor(Pal.muted); setText(init)
        }

    /** Ô tiền: bàn phím số, tự chèn dấu chấm hàng nghìn. */
    private fun moneyField(init: Long, last: Boolean = false): EditText {
        val et = field("0", dottedMoney(init), InputType.TYPE_CLASS_NUMBER, last)
        a.attachMoneyFormatter(et)
        return et
    }

    /** Ô số thập phân (ngày công 22,5; giờ tăng ca 3,5): bàn phím số, chấp nhận dấu , hoặc . */
    private fun decimalField(hint: String, init: String, last: Boolean = false): EditText {
        val et = field(hint, init, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, last)
        // Nhận cả "," lẫn "." cho mọi ngôn ngữ máy; đặt lại kiểu bàn phím sau khi đổi bộ lọc để vẫn hiện bàn phím số
        et.keyListener = DigitsKeyListener.getInstance("0123456789.,")
        et.setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        return et
    }

    private fun num(et: EditText): Double? { val t = et.text.toString().trim(); return if (t.isEmpty()) 0.0 else parseNum(t) }
    private fun money(et: EditText): Long? { val t = et.text.toString().trim(); return if (t.isEmpty()) 0L else parseMoney(t) }

    private fun watch(et: EditText, onChange: () -> Unit) {
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(e: Editable?) { onChange() }
        })
    }

    // ---------------------------------------------------------------- bảng lương một người, một tháng

    fun showSheet(w: Worker, month: Int, onDone: () -> Unit) {
        val old = Payroll.sheet(a, w.id, month)
        val q0 = old?.qty ?: Payroll.defaultQty(w)
        val oh0 = old?.otHours ?: 0.0
        lateinit var dialog: AlertDialog

        val scroll = ScrollView(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(4)) }
        scroll.addView(box)

        box.addView(ui.txt("Đơn giá ${rateText(w)}  ·  hệ số tăng ca ×${fmtNum(w.otMult)}", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(6), 0, 0) })
        val qtyLabel = when (w.mode) {
            Payroll.HOUR -> "Số giờ làm"
            Payroll.MONTH -> "Ngày công thực tế (chuẩn ${fmtNum(w.stdDays)} ngày)"
            else -> "Số ngày công"
        }
        val qty = decimalField("0", if (q0 > 0.0) fmtNum(q0) else "")
        val ot = decimalField("0", if (oh0 > 0.0) fmtNum(oh0) else "")
        val bonus = moneyField(old?.bonus ?: 0L)
        val ded = moneyField(old?.deduct ?: 0L)
        val adv = moneyField(old?.advance ?: 0L, last = true)

        box.addView(label(qtyLabel)); box.addView(qty)
        box.addView(label("Giờ tăng ca (nếu có)")); box.addView(ot)
        box.addView(label("Thưởng / phụ cấp (đ)")); box.addView(bonus)
        box.addView(label("Khấu trừ: phạt, bảo hiểm... (đ)")); box.addView(ded)
        box.addView(label("Đã ứng trước trong tháng (đ)")); box.addView(adv)

        // Bảng tính trực tiếp: gõ đến đâu cập nhật đến đó
        val preview = ui.col().apply { setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10)); background = ui.round(Pal.panel, 12) }
        fun line(title: String, bold: Boolean = false): TextView {
            val r = ui.row().apply { setPadding(0, ui.dp(3), 0, ui.dp(3)) }
            r.addView(ui.txt(title, 13.5f, if (bold) Color.WHITE else Pal.muted, bold), ui.lp(0, -2, 1f))
            val v = ui.txt("", 13.5f, Color.WHITE, bold)
            r.addView(v)
            preview.addView(r)
            return v
        }
        val baseV = line("Lương cơ bản")
        val otV = line("Tăng ca")
        val bonusV = line("Thưởng / phụ cấp")
        val dedV = line("Khấu trừ")
        val advV = line("Đã ứng trước")
        preview.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 0, 4, 0, 4))
        val netV = line("THỰC LĨNH", true)
        box.addView(preview, ui.lpM(-1, -2, 0f, 0, 16, 0, 0))

        fun current(): Sheet = Sheet(w.id, month, num(qty) ?: 0.0, num(ot) ?: 0.0, money(bonus) ?: 0L, money(ded) ?: 0L, money(adv) ?: 0L,
            old?.paidAmount ?: 0L, old?.paidTime ?: 0L)

        fun refresh() {
            val p = Payroll.calc(w, current())
            baseV.text = Store.money(p.base); otV.text = Store.money(p.ot)
            bonusV.text = "+ " + Store.money(p.bonus); dedV.text = "− " + Store.money(p.deduct); advV.text = "− " + Store.money(p.advance)
            netV.text = Store.money(p.net); netV.setTextColor(if (p.net >= 0L) Pal.green else Pal.red)
        }
        listOf(qty, ot, bonus, ded, adv).forEach { watch(it) { refresh() } }
        refresh()

        /** Đọc các ô; báo lỗi đúng ô nhập sai và trả về null. */
        fun read(): Sheet? {
            val q = num(qty); val o = num(ot); val b = money(bonus); val d = money(ded); val v = money(adv)
            if (q == null) { qty.error = "Nhập số hợp lệ"; qty.requestFocus(); return null }
            if (o == null) { ot.error = "Nhập số hợp lệ"; ot.requestFocus(); return null }
            if (b == null) { bonus.error = "Nhập số tiền hợp lệ"; bonus.requestFocus(); return null }
            if (d == null) { ded.error = "Nhập số tiền hợp lệ"; ded.requestFocus(); return null }
            if (v == null) { adv.error = "Nhập số tiền hợp lệ"; adv.requestFocus(); return null }
            return Sheet(w.id, month, q, o, b, d, v, old?.paidAmount ?: 0L, old?.paidTime ?: 0L)
        }

        fun payNow() {
            val s = read() ?: return
            val net = Payroll.calc(w, s).net
            if (net <= 0L) { Toast.makeText(a, "Thực lĩnh phải lớn hơn 0 mới ghi chi được.", Toast.LENGTH_LONG).show(); return }
            AlertDialog.Builder(a).setTitle("Ghi khoản chi lương?")
                .setMessage("Ghi vào sổ khoản CHI ${Store.money(net)}\nMục: Lương ${w.name}\nGhi chú: Lương tháng ${monthLabel(month)}")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Ghi chi") { _, _ ->
                    Store.add(a, "CHI", net, "Lương ${w.name}", "Lương tháng ${monthLabel(month)}")
                    Payroll.upsertSheet(a, s.copy(paidAmount = net, paidTime = System.currentTimeMillis()))
                    dialog.dismiss()
                    Toast.makeText(a, "Đã ghi khoản chi vào sổ.", Toast.LENGTH_LONG).show()
                    onDone()
                }.show()
        }

        if (old != null && old.paid) {
            box.addView(ui.txt("✓ Đã ghi vào sổ chi ${Store.money(old.paidAmount)} lúc ${Dates.stamp(old.paidTime)}", 13f, Pal.green, true).apply { setPadding(0, ui.dp(14), 0, 0) })
            box.addView(ui.txt("Bỏ đánh dấu đã trả", 13.5f, Pal.blue, true).apply {
                setPadding(0, ui.dp(8), 0, ui.dp(4))
                setOnClickListener {
                    Payroll.upsertSheet(a, old.copy(paidAmount = 0L, paidTime = 0L))
                    dialog.dismiss()
                    Toast.makeText(a, "Đã bỏ đánh dấu. Khoản chi đã ghi trong sổ vẫn còn, hãy xóa ở mục Nhập vào hoặc Lịch nếu cần.", Toast.LENGTH_LONG).show()
                    onDone()
                }
            })
        } else {
            box.addView(ui.action("Trả lương → ghi vào sổ chi", Pal.green) { payNow() }, ui.lpM(-1, ui.dp(46), 0f, 0, 14, 0, 0))
        }
        box.addView(ui.txt("Sửa thông tin ${w.name}", 14f, Pal.blue, true).apply {
            setPadding(0, ui.dp(12), 0, ui.dp(8))
            setOnClickListener { dialog.dismiss(); showWorker(w, onDone) }
        })

        dialog = AlertDialog.Builder(a).setTitle("${w.name} · tháng ${monthLabel(month)}").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                val s = read()
                if (s != null) { Payroll.upsertSheet(a, s); dialog.dismiss(); onDone() }
            }
        }
        dialog.show()
    }

    // ---------------------------------------------------------------- thêm / sửa / xóa một người

    fun showWorker(existing: Worker?, onDone: () -> Unit) {
        var mode = existing?.mode ?: Payroll.DAY
        lateinit var dialog: AlertDialog

        val scroll = ScrollView(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(4)) }
        scroll.addView(box)

        val name = field("Họ tên", existing?.name ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, false)
        val modeHolder = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val rateLabel = label("")
        val rate = moneyField(existing?.rate ?: 0L)
        val stdLabel = label("Số ngày công chuẩn của một tháng")
        val std = decimalField("26", fmtNum(existing?.stdDays ?: 26.0))
        val otm = decimalField("1,5", fmtNum(existing?.otMult ?: 1.5), last = true)
        val explain = ui.txt("", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(14), 0, ui.dp(4)) }

        fun renderMode() {
            modeHolder.removeAllViews()
            modeHolder.addView(ui.tabs(listOf("Theo ngày", "Theo giờ", "Theo tháng"), mode, listOf(Pal.blue, Pal.blue, Pal.blue)) { mode = it; renderMode() })
            rateLabel.text = when (mode) {
                Payroll.HOUR -> "Lương mỗi giờ (đ)"
                Payroll.MONTH -> "Lương cố định cả tháng (đ)"
                else -> "Lương mỗi ngày công (đ)"
            }
            val vis = if (mode == Payroll.MONTH) View.VISIBLE else View.GONE
            stdLabel.visibility = vis; std.visibility = vis
            explain.text = when (mode) {
                Payroll.HOUR -> "Lương = số giờ làm × lương mỗi giờ. Tăng ca = lương giờ × giờ tăng ca × hệ số."
                Payroll.MONTH -> "Lương = lương tháng × ngày công thực tế ÷ ngày công chuẩn. Làm đủ công thì nhận đủ lương tháng. Tăng ca tính theo giờ = lương tháng ÷ ngày chuẩn ÷ 8 × hệ số."
                else -> "Lương = số ngày công × lương mỗi ngày (nhập 0,5 cho nửa ngày). Tăng ca tính theo giờ = lương ngày ÷ 8 × hệ số."
            }
        }

        box.addView(label("Họ tên")); box.addView(name)
        box.addView(label("Cách tính lương")); box.addView(modeHolder)
        box.addView(rateLabel); box.addView(rate)
        box.addView(stdLabel); box.addView(std)
        box.addView(label("Hệ số tăng ca (1,5 nghĩa là trả gấp rưỡi)")); box.addView(otm)
        box.addView(explain)
        renderMode()

        fun submit() {
            val n = name.text.toString().trim()
            val r = parseMoney(rate.text.toString())
            val sd = if (mode == Payroll.MONTH) parseNum(std.text.toString()) else (existing?.stdDays ?: 26.0)
            val om = if (otm.text.toString().isBlank()) 1.5 else parseNum(otm.text.toString())
            if (n.isEmpty()) { name.error = "Nhập họ tên"; name.requestFocus(); return }
            if (r == null || r <= 0L) { rate.error = "Nhập mức lương"; rate.requestFocus(); return }
            if (sd == null || sd <= 0.0) { std.error = "Nhập số ngày công chuẩn (ví dụ 26)"; std.requestFocus(); return }
            if (om == null) { otm.error = "Nhập hệ số hợp lệ (ví dụ 1,5)"; otm.requestFocus(); return }
            Payroll.upsertWorker(a, Worker(existing?.id ?: Payroll.newId(), n, mode, r, sd, om))
            dialog.dismiss()
            onDone()
        }

        val b = AlertDialog.Builder(a).setTitle(if (existing == null) "Thêm người" else "Thông tin người").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null)
        if (existing != null) b.setNegativeButton("Xóa", null)
        dialog = b.create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener { submit() }
            if (existing != null) dialog.getButton(-2).setOnClickListener {
                AlertDialog.Builder(a).setTitle("Xóa ${existing.name}?")
                    .setMessage("Toàn bộ bảng lương đã lưu của người này cũng bị xóa. Các khoản chi lương đã ghi vào sổ thì không bị xóa.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Xóa") { _, _ -> Payroll.deleteWorker(a, existing.id); dialog.dismiss(); onDone() }.show()
            }
        }
        dialog.show()
    }
}
