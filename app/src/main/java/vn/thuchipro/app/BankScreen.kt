package vn.thuchipro.app

import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tiện ích "Tự ghi từ MB Bank": app đọc thông báo "biến động số dư" của MB Bank rồi tự ghi thu / chi.
 * Trang này có công tắc bật tắt, hướng dẫn cấp quyền, mục mặc định, luật gán mục theo từ khóa, nút thử đọc và nhật ký.
 */
class BankScreen(private val a: MainActivity, private val ui: Ui) {
    private val f = Forms(a, ui)

    fun title(): String = "Tự ghi từ MB Bank"

    private val sample = "TK 09xxx214|GD: -10,000VND 29/12/26 13:32 |SD: 3,630,908VND|DEN: NGUYEN TRAN PHU - 0969646214|ND: com"

    fun build(): View {
        val on = BankAuto.enabled(a); val ok = BankAuto.granted(a)
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(24)) }

        // ---- công tắc + trạng thái
        val card = f.card().apply { setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)) }
        val head = ui.row()
        val left = ui.col()
        left.addView(ui.txt("Tự ghi thu chi từ thông báo", 16f, Color.WHITE, true))
        left.addView(ui.txt(BankAuto.statusLine(a), 13f, if (!on) Pal.muted else if (ok) Pal.green else Pal.orange, true).apply { setPadding(0, ui.dp(4), 0, 0) })
        head.addView(left, ui.lp(0, -2, 1f))
        val sw = Switch(a).apply { isChecked = on }
        sw.setOnCheckedChangeListener { _, checked ->
            if (checked != BankAuto.enabled(a)) {
                BankAuto.setEnabled(a, checked)
                if (checked && !BankAuto.granted(a)) showGuide()
                a.reload()
            }
        }
        head.addView(sw)
        card.addView(head)
        if (on && !ok) card.addView(ui.action("Cấp quyền truy cập thông báo", Pal.orange) { showGuide() }, ui.lpM(-1, ui.dp(46), 0f, 0, 12, 0, 4))
        body.addView(card)
        body.addView(f.hint("Khi MB Bank báo biến động số dư, app đọc số tiền, giờ, người chuyển / nhận và nội dung rồi tự ghi một khoản thu (tiền vào) hoặc chi (tiền ra), kèm thông báo có nút Hoàn tác. Chỉ đọc thông báo của MB Bank, mọi thứ xử lý ngay trong máy, không gửi đi đâu."))

        // ---- đọc to
        body.addView(ui.section("ĐỌC TO KHI CÓ GIAO DỊCH"))
        body.addView(voiceCard())

        // ---- mục mặc định
        body.addView(ui.section("MỤC MẶC ĐỊNH"))
        val defaults = ui.col().apply { background = ui.round(Pal.panel, 14) }
        defaults.addView(row("Tiền vào ghi vào mục", BankAuto.catIn(a)) { editCategories() })
        defaults.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        defaults.addView(row("Tiền ra ghi vào mục", BankAuto.catOut(a)) { editCategories() })
        body.addView(defaults)

        // ---- luật theo từ khóa
        body.addView(ui.section("LUẬT GÁN MỤC THEO TỪ KHÓA"))
        body.addView(f.hint("Nội dung hoặc tên người chuyển / nhận có từ khóa (không phân biệt hoa thường và dấu) thì ghi vào mục của luật. Luật thêm sau được ưu tiên trước. Để trống mục thì bỏ qua, không ghi (ví dụ chuyển giữa các tài khoản của mình)."))
        body.addView(ui.action("＋  Thêm luật", Pal.blue) { showRule(null) }, ui.lpM(-1, ui.dp(48), 0f, 0, 6, 0, 8))
        val rules = BankAuto.rules(a)
        rules.forEachIndexed { i, r -> body.addView(ruleRow(r, i, rules), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }

        // ---- thử đọc
        body.addView(ui.section("THỬ ĐỌC"))
        body.addView(ui.action("Thử đọc một thông báo", Pal.select) { showTry(sample) }, ui.lpM(-1, ui.dp(48), 0f, 0, 0, 0, 4))
        body.addView(f.hint("Dán nội dung thông báo MB Bank vào để xem app đọc ra gì và sẽ ghi vào mục nào, không ghi thật."))

        // ---- nhật ký
        body.addView(ui.section("NHẬT KÝ GẦN ĐÂY"))
        val log = BankAuto.log(a)
        if (log.isEmpty()) body.addView(ui.txt("Chưa có thông báo MB Bank nào được xử lý.", 13.5f, Pal.muted).apply { setPadding(ui.dp(4), 0, 0, ui.dp(6)) })
        log.forEach { body.addView(logRow(it), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }
        if (log.isNotEmpty()) body.addView(ui.txt("Xóa nhật ký", 13.5f, Pal.muted, true).apply { setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8)); setOnClickListener { BankAuto.clearLog(a); a.reload() } })
        body.addView(f.hint("Nếu thấy \"Không đọc được\", bấm vào dòng đó để thử đọc và gửi nội dung cho tác giả chỉnh lại. Nếu app không tự ghi khi máy ở chế độ tiết kiệm pin, hãy vào Cài đặt → Pin → đặt Thu Chi là \"Không hạn chế\"."))
        scroll.addView(body)
        return scroll
    }

    /** Công tắc đọc to + chế độ im lặng + nút nghe thử. */
    private fun voiceCard(): View {
        val card = f.card().apply { setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)) }
        val on = BankVoice.enabled(a)
        val head = ui.row()
        val left = ui.col()
        left.addView(ui.txt("Đọc to khi có giao dịch", 16f, Color.WHITE, true))
        val ex = if (on) Pal.green else Pal.muted
        left.addView(ui.txt("Tiền ra: ting ting, \"" + VietSpeech.sentence(false, 35_000) + "\"", 13f, ex).apply { setPadding(0, ui.dp(4), 0, 0) })
        left.addView(ui.txt("Tiền vào: ting ting, \"" + VietSpeech.sentence(true, 35_000, VietSpeech.BRAND_SHOWN) + "\"", 13f, ex).apply { setPadding(0, ui.dp(2), 0, 0) })
        head.addView(left, ui.lp(0, -2, 1f))
        val sw = Switch(a).apply { isChecked = on }
        sw.setOnCheckedChangeListener { _, checked ->
            if (checked != BankVoice.enabled(a)) { BankVoice.setEnabled(a, checked); a.reload() }
        }
        head.addView(sw)
        card.addView(head)
        if (on) {
            card.addView(f.choice(listOf("Im lặng khi máy im lặng / rung", "Luôn đọc"), if (BankVoice.quiet(a)) 0 else 1, listOf(Pal.blue)) { BankVoice.setQuiet(a, it == 0) }, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))
            card.addView(ui.action("🔊  Nghe thử tiền ra", Pal.select) { testVoice(false) }, ui.lpM(-1, ui.dp(46), 0f, 0, 10, 0, 0))
            card.addView(ui.action("🔊  Nghe thử tiền vào", Pal.select) { testVoice(true) }, ui.lpM(-1, ui.dp(46), 0f, 0, 8, 0, 2))
        }
        card.addView(f.hint("Kêu \"ting ting\" rồi đọc số tiền bằng giọng tiếng Việt có sẵn trong máy, không đọc tên người. Chỉ báo giao dịch vừa xảy ra. Âm lượng theo âm lượng đa phương tiện."))
        return card
    }

    /** Kêu "ting ting" và đọc câu mẫu; máy chưa có giọng tiếng Việt thì hướng dẫn cài. */
    private fun testVoice(income: Boolean) {
        BankVoice.play(a, VietSpeech.sentence(income, 35_000)) { ok -> if (!ok) try { showVoiceMissing() } catch (e: Exception) { } }
    }

    private fun showVoiceMissing() {
        AlertDialog.Builder(a).setTitle("Chưa có giọng đọc tiếng Việt")
            .setMessage("Máy chưa có giọng đọc tiếng Việt, hoặc dữ liệu giọng chưa tải xong (tiếng \"ting ting\" vẫn kêu bình thường).\n\n" +
                "Bấm \"Mở cài đặt giọng đọc\" và chọn bộ máy \"Dịch vụ giọng nói của Google\" → Cài đặt dữ liệu giọng nói → Tiếng Việt, rồi quay lại bấm Nghe thử. " +
                "Nếu máy Samsung, có thể vào Cài đặt → Quản lý chung → Ngôn ngữ → Chuyển văn bản thành giọng nói để chọn và tải giọng.")
            .setPositiveButton("Mở cài đặt giọng đọc") { _, _ ->
                try { a.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (e: Exception) { }
            }
            .setNegativeButton("Đóng", null).show()
    }

    private fun row(title: String, value: String, click: () -> Unit): View {
        val r = ui.row().apply { setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)); setOnClickListener { click() } }
        r.addView(ui.txt(title, 14.5f, Color.WHITE), ui.lp(0, -2, 1f))
        r.addView(ui.txt(value, 14.5f, Pal.blue, true))
        r.addView(ui.txt("›", 22f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        return r
    }

    private fun ruleRow(r: BankRule, index: Int, all: List<BankRule>): View {
        val card = ui.row().apply { setPadding(ui.dp(14), ui.dp(10), ui.dp(6), ui.dp(10)); background = ui.round(Pal.panel, 12); setOnClickListener { showRule(index) } }
        val left = ui.col()
        left.addView(ui.txt("\"${r.keyword}\"  →  " + (if (r.category.isBlank()) "Bỏ qua, không ghi" else r.category), 14.5f, if (r.category.isBlank()) Pal.orange else Color.WHITE, true))
        left.addView(ui.txt("Áp dụng cho " + r.typeLabel(), 12f, Pal.muted).apply { setPadding(0, ui.dp(2), 0, 0) })
        card.addView(left, ui.lp(0, -2, 1f))
        card.addView(f.icon(R.drawable.ic_trash, "Xóa luật") {
            AlertDialog.Builder(a).setTitle("Xóa luật?").setMessage("Xóa luật \"${r.keyword}\"? Các giao dịch đã ghi không bị đổi.")
                .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> BankAuto.saveRules(a, all.filterIndexed { i, _ -> i != index }); a.reload() }.show()
        }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
        return card
    }

    private fun logRow(item: BankAuto.LogItem): View {
        val col = when (item.status) { BankAuto.RECORDED -> Pal.green; BankAuto.UNPARSED -> Pal.red; BankAuto.SKIPPED, BankAuto.UNDONE -> Pal.orange; else -> Pal.muted }
        val box = ui.col().apply { setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10)); background = ui.round(Pal.panel, 12); setOnClickListener { showTry(item.text) } }
        val top = ui.row()
        top.addView(ui.txt(BankAuto.statusLabel(item.status), 13.5f, col, true), ui.lp(0, -2, 1f))
        top.addView(ui.txt(SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(item.time)), 12f, Pal.muted))
        box.addView(top)
        box.addView(ui.txt(item.text.replace('\n', ' ').take(150), 12f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        return box
    }

    // ================================================================ hộp thoại

    /** Hướng dẫn cấp quyền "Truy cập thông báo", kể cả trường hợp Android chặn cài đặt cho app cài ngoài CH Play. */
    private fun showGuide() {
        AlertDialog.Builder(a).setTitle("Cấp quyền đọc thông báo")
            .setMessage("Android bắt buộc bạn tự bật quyền \"Truy cập thông báo\" cho app một lần.\n\n" +
                "1. Bấm \"Mở cài đặt\", tìm \"Thu Chi\" và bật công tắc, chọn Cho phép.\n\n" +
                "2. Nếu Android báo \"Cài đặt bị hạn chế\" hoặc không bật được: bấm \"Thông tin ứng dụng\", bấm dấu ⋮ ở góc phải trên, chọn \"Cho phép cài đặt bị hạn chế\", rồi quay lại bước 1.\n\n" +
                "App chỉ đọc thông báo của MB Bank, không đọc tin nhắn hay thông báo của app khác.")
            .setPositiveButton("Mở cài đặt") { _, _ -> a.reloadOnResume = true; openListenerSettings() }
            .setNeutralButton("Thông tin ứng dụng") { _, _ -> a.reloadOnResume = true; openAppInfo() }
            .setNegativeButton("Để sau", null).show()
    }

    private fun openListenerSettings() {
        try {
            val cn = ComponentName(a, BankNotificationService::class.java).flattenToString()
            a.startActivity(Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS").putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", cn))
        } catch (e: Exception) {
            try { a.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) } catch (e2: Exception) { }
        }
    }

    private fun openAppInfo() {
        try { a.startActivity(Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + a.packageName))) } catch (e: Exception) { }
    }

    private fun editCategories() {
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        val inCat = f.text("Mục cho tiền vào", BankAuto.catIn(a))
        val outCat = f.text("Mục cho tiền ra", BankAuto.catOut(a), true)
        box.addView(ui.txt("Tiền vào ghi vào mục", 12.5f, Pal.muted)); box.addView(inCat)
        box.addView(ui.txt("Tiền ra ghi vào mục", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(10), 0, 0) }); box.addView(outCat)
        box.addView(f.hint("Dùng cho giao dịch không khớp luật nào. Để trống thì dùng \"${BankAuto.DEFAULT_IN}\" và \"${BankAuto.DEFAULT_OUT}\"."))
        AlertDialog.Builder(a).setTitle("Mục mặc định").setView(box).setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu") { _, _ -> BankAuto.setCats(a, inCat.text.toString(), outCat.text.toString()); a.reload() }.show()
    }

    /** Thêm ([index] = null) hoặc sửa một luật. */
    private fun showRule(index: Int?) {
        val list = BankAuto.rules(a)
        val old = index?.let { list.getOrNull(it) }
        var type = old?.type ?: BankRule.ANY
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(4)) }
        val kw = f.text("Từ khóa (ví dụ: com, grab, tiền nhà)", old?.keyword ?: "")
        val cat = f.text("Ghi vào mục (để trống = bỏ qua, không ghi)", old?.category ?: "", true)
        box.addView(kw); box.addView(cat)
        box.addView(ui.txt("Áp dụng cho", 12.5f, Pal.muted).apply { setPadding(ui.dp(2), ui.dp(12), 0, ui.dp(6)) })
        box.addView(f.choice(listOf("Vào và ra", "Tiền vào", "Tiền ra"), type, listOf(Pal.blue)) { type = it })
        box.addView(f.hint("Từ khóa khớp nguyên từ: \"com\" khớp \"an com\" nhưng không khớp \"computer\"."))
        val scroll = ScrollView(a); scroll.addView(box)
        val dialog = AlertDialog.Builder(a).setTitle(if (old == null) "Thêm luật" else "Sửa luật").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                val k = kw.text.toString().trim()
                if (k.isBlank()) { kw.error = "Nhập từ khóa"; kw.requestFocus(); return@setOnClickListener }
                val rule = BankRule(k, cat.text.toString().trim(), type)
                if (index != null && old != null) list[index] = rule else list.add(0, rule)     // luật mới lên đầu: được ưu tiên
                BankAuto.saveRules(a, list); dialog.dismiss(); a.reload()
            }
        }
        dialog.show()
    }

    /** Dán nội dung thông báo để xem app đọc ra gì (không ghi). */
    private fun showTry(initial: String) {
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        val input = f.text("Dán nội dung thông báo MB Bank", initial, true).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; maxLines = 8 }
        box.addView(input)
        val scroll = ScrollView(a); scroll.addView(box)
        AlertDialog.Builder(a).setTitle("Thử đọc thông báo").setView(scroll).setNegativeButton("Đóng", null)
            .setPositiveButton("Xem kết quả") { _, _ ->
                AlertDialog.Builder(a).setTitle("Kết quả").setMessage(BankAuto.preview(a, input.text.toString())).setPositiveButton("Đóng", null).show()
            }.show()
    }
}
