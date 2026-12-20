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

/** Hộp thoại của mục Tính lương: thêm / sửa / xóa người, tăng ca - thưởng - khấu trừ - ứng, ghi lương vào sổ chi. */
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

    // ---------------------------------------------------------------- tăng ca, thưởng, khấu trừ, ứng trước

    /** Các khoản ngoài số công (công thì chấm trên lịch). Lưu xong gọi onDone để vẽ lại trang. */
    fun showExtras(w: Worker, month: Int, onDone: () -> Unit) {
        val old = Payroll.sheet(a, w.id, month) ?: Sheet(w.id, month, 0.0, 0.0, 0L, 0L, 0L, 0L, 0L)
        lateinit var dialog: AlertDialog

        val scroll = ScrollView(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(4)) }
        scroll.addView(box)

        val ot = decimalField("0", if (old.otHours > 0.0) fmtNum(old.otHours) else "")
        val bonus = moneyField(old.bonus)
        val ded = moneyField(old.deduct)
        val adv = moneyField(old.advance, last = true)
        box.addView(ui.txt("Đơn giá ${rateText(w)}  ·  hệ số tăng ca ×${fmtNum(w.otMult)}", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(6), 0, 0) })
        box.addView(label("Giờ tăng ca (nếu có)")); box.addView(ot)
        box.addView(label("Thưởng / phụ cấp (đ)")); box.addView(bonus)
        box.addView(label("Khấu trừ: phạt, bảo hiểm... (đ)")); box.addView(ded)
        box.addView(label("Đã ứng trước trong tháng (đ)")); box.addView(adv)

        val netV = ui.txt("", 15f, Color.WHITE, true).apply { setPadding(0, ui.dp(18), 0, ui.dp(6)) }
        box.addView(netV)

        fun current(): Sheet = old.copy(otHours = num(ot) ?: 0.0, bonus = money(bonus) ?: 0L, deduct = money(ded) ?: 0L, advance = money(adv) ?: 0L)
        fun refresh() {
            val p = Payroll.calc(w, current())
            netV.text = "Thực lĩnh tạm tính: " + Store.money(p.net)
            netV.setTextColor(if (p.net >= 0L) Pal.green else Pal.red)
        }
        listOf(ot, bonus, ded, adv).forEach { watch(it) { refresh() } }
        refresh()

        dialog = AlertDialog.Builder(a).setTitle("Tăng ca, thưởng, trừ, ứng").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                val o = num(ot); val b = money(bonus); val d = money(ded); val v = money(adv)
                when {
                    o == null -> { ot.error = "Nhập số hợp lệ"; ot.requestFocus() }
                    b == null -> { bonus.error = "Nhập số tiền hợp lệ"; bonus.requestFocus() }
                    d == null -> { ded.error = "Nhập số tiền hợp lệ"; ded.requestFocus() }
                    v == null -> { adv.error = "Nhập số tiền hợp lệ"; adv.requestFocus() }
                    else -> { Payroll.upsertSheet(a, old.copy(otHours = o, bonus = b, deduct = d, advance = v)); dialog.dismiss(); onDone() }
                }
            }
        }
        dialog.show()
    }

    // ---------------------------------------------------------------- ghi lương vào sổ chi

    fun confirmPay(w: Worker, month: Int, onDone: () -> Unit) {
        val s = Payroll.sheet(a, w.id, month) ?: Sheet(w.id, month, 0.0, 0.0, 0L, 0L, 0L, 0L, 0L)
        val net = Payroll.calc(w, s).net
        if (net <= 0L) { Toast.makeText(a, "Thực lĩnh phải lớn hơn 0 mới ghi chi được.", Toast.LENGTH_LONG).show(); return }
        AlertDialog.Builder(a).setTitle("Ghi khoản chi lương?")
            .setMessage("Ghi vào sổ khoản CHI ${Store.money(net)}\nMục: Lương ${w.name}\nGhi chú: Lương tháng ${monthLabel(month)}")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Ghi chi") { _, _ ->
                Store.add(a, "CHI", net, "Lương ${w.name}", "Lương tháng ${monthLabel(month)}")
                Payroll.upsertSheet(a, s.copy(paidAmount = net, paidTime = System.currentTimeMillis()))
                Toast.makeText(a, "Đã ghi khoản chi vào sổ.", Toast.LENGTH_LONG).show()
                onDone()
            }.show()
    }

    fun unmarkPaid(w: Worker, month: Int, onDone: () -> Unit) {
        val s = Payroll.sheet(a, w.id, month) ?: return
        Payroll.upsertSheet(a, s.copy(paidAmount = 0L, paidTime = 0L))
        Toast.makeText(a, "Đã bỏ đánh dấu. Khoản chi đã ghi trong sổ vẫn còn, hãy xóa ở mục Nhập vào hoặc Lịch nếu cần.", Toast.LENGTH_LONG).show()
        onDone()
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
                Payroll.HOUR -> "Lương mỗi giờ (đ), một ngày công tính 8 giờ"
                Payroll.MONTH -> "Lương cố định cả tháng (đ)"
                else -> "Lương mỗi ngày công (đ)"
            }
            val vis = if (mode == Payroll.MONTH) View.VISIBLE else View.GONE
            stdLabel.visibility = vis; std.visibility = vis
            explain.text = when (mode) {
                Payroll.HOUR -> "Lương = số ngày công × 8 giờ × lương mỗi giờ. Công chấm trên lịch: cả ngày = 1 công, nửa ngày = 0,5 công. Tăng ca = lương giờ × giờ tăng ca × hệ số."
                Payroll.MONTH -> "Lương = lương tháng × số ngày công ÷ ngày công chuẩn. Công chấm trên lịch: cả ngày = 1 công, nửa ngày = 0,5 công; đủ công chuẩn thì nhận đủ lương tháng. Tăng ca tính theo giờ = lương tháng ÷ ngày chuẩn ÷ 8 × hệ số."
                else -> "Lương = số ngày công × lương mỗi ngày. Công chấm trên lịch: cả ngày = 1 công, nửa ngày = 0,5 công. Tăng ca tính theo giờ = lương ngày ÷ 8 × hệ số."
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
