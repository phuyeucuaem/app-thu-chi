package vn.thuchipro.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** Tab "Tiện ích": danh sách tiện ích (Tính lương, Sự kiện & Nhắc nhở, Sổ nợ). Thu chi lặp lại và Tự ghi từ MB Bank nằm ở tab Khác. */
class UtilityScreen(private val a: MainActivity, private val ui: Ui) {
    private var page = 0                       // 0 = danh sách tiện ích, 1 = Tính lương, 2 = Sự kiện & Nhắc nhở, 4 = Sổ nợ
    private val salary = SalaryScreen(a, ui)
    private val events = EventScreen(a, ui)
    private val debts = DebtScreen(a, ui)

    /** Nút Quay lại / bấm lại tab Tiện ích: lùi một bước (lịch -> danh sách người -> danh sách tiện ích). Trả về true nếu đã xử lý. */
    fun back(): Boolean {
        if (page == 0) return false
        if (page == 1 && salary.back()) return true
        if (page == 2 && events.back()) return true
        if (page == 4 && debts.back()) return true
        page = 0
        return true
    }

    /** Mở thẳng mục Sự kiện & Nhắc nhở (khi bấm vào thông báo sự kiện). */
    fun openEvents(startNew: Boolean = false) { page = 2; if (startNew) events.startNew() }

    /** Tiêu đề thanh trên cùng: tên mục đang mở, còn ở danh sách thì là "Tiện ích". */
    fun title(): String = when (page) { 1 -> "Tính lương"; 2 -> events.title(); 4 -> debts.title(); else -> "Tiện ích" }

    fun build(): View = when (page) { 1 -> salary.build(); 2 -> events.build(); 4 -> debts.build(); else -> menu() }

    /** Một dòng của danh sách tiện ích: tên, mô tả, dấu ›; bấm để mở trang [target]. */
    private fun menuRow(title: String, sub: String, target: Int): View {
        val row = ui.row().apply { setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(15)); setOnClickListener { page = target; a.reload() } }
        val left = ui.col()
        left.addView(ui.txt(title, 16f, Color.WHITE, true))
        left.addView(ui.txt(sub, 12.5f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        row.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(ui.txt("›", 24f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        return row
    }

    private fun menu(): View {
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(24)) }
        body.addView(ui.txt("TIỆN ÍCH", 13f, Pal.muted, true).apply { setPadding(0, 0, 0, ui.dp(8)) })
        val group = ui.col().apply { background = ui.round(Pal.panel, 14) }
        val row = ui.row().apply { setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(15)); setOnClickListener { page = 1; a.reload() } }
        val left = ui.col()
        left.addView(ui.txt("Tính lương", 16f, Color.WHITE, true))
        val n = Payroll.workers(a).size
        left.addView(ui.txt(if (n == 0) "Chấm công và tính lương cho từng người" else "Chấm công và tính lương cho từng người · $n người", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        row.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(ui.txt("›", 24f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        group.addView(row)
        group.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        val evRow = ui.row().apply { setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(15)); setOnClickListener { page = 2; a.reload() } }
        val evLeft = ui.col()
        evLeft.addView(ui.txt("Sự kiện & Nhắc nhở", 16f, Color.WHITE, true))
        val now = System.currentTimeMillis()
        val upcoming = Events.all(a).count { it.enabled && Events.nextOccurrence(it, now) != null }
        evLeft.addView(ui.txt(if (upcoming == 0) "Báo trước giờ họp, hạn đóng tiền, ngày giỗ (âm lịch), có chuông và rung" else "Báo trước giờ họp, hạn đóng tiền, ngày giỗ (âm lịch), có chuông và rung · $upcoming sự kiện sắp tới", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(3), 0, 0) })
        evRow.addView(evLeft, LinearLayout.LayoutParams(0, -2, 1f))
        evRow.addView(ui.txt("›", 24f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        group.addView(evRow)
        group.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        val dl = Debts.all(a)
        group.addView(menuRow("Sổ nợ", if (dl.isEmpty()) "Ai nợ mình, mình nợ ai, trả dần và nhắc hạn trả" else "Họ nợ mình ${Store.money(Debts.totalRemaining(dl, true))} · Mình nợ họ ${Store.money(Debts.totalRemaining(dl, false))}", 4))
        body.addView(group)
        scroll.addView(body)
        return scroll
    }
}

/** Tab "Khác": tự động ghi (Thu chi lặp lại, Tự ghi từ MB Bank), sao lưu, khôi phục, sao lưu qua Telegram, nhắc nhở, lịch sử phiên bản và thông tin tác giả. */
class MoreScreen(private val a: MainActivity, private val ui: Ui) {
    private val telegram = TelegramDialogs(a, ui)
    private val reminder = ReminderDialogs(a, ui)
    private val recurring = RecurringScreen(a, ui)
    private val bank = BankScreen(a, ui)
    private val versions = VersionDialog(a, ui)
    private var page = 0                       // 0 = danh sách của tab Khác, 3 = Thu chi lặp lại, 5 = Tự ghi từ MB Bank

    /** Nút Quay lại / bấm lại tab Khác: đang ở trang con thì về danh sách. Trả về true nếu đã xử lý. */
    fun back(): Boolean {
        if (page == 0) return false
        page = 0
        return true
    }

    /** Tiêu đề thanh trên cùng: tên mục đang mở, còn ở danh sách thì là "Khác". */
    fun title(): String = when (page) { 3 -> recurring.title(); 5 -> bank.title(); else -> "Khác" }

    fun build(): View = when (page) { 3 -> recurring.build(); 5 -> bank.build(); else -> menu() }

    private fun menu(): View {
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(24)) }

        // Tự động ghi thu chi: khoản lặp lại đúng hạn và đọc thông báo biến động số dư của MB Bank
        body.addView(ui.txt("TỰ ĐỘNG GHI", 13f, Pal.muted, true).apply { setPadding(0, 0, 0, ui.dp(8)) })
        val autoGroup = ui.col().apply { background = ui.round(Pal.panel, 14) }
        val rec = Recurring.all(a).filter { it.enabled }
        autoGroup.addView(item("Thu chi lặp lại", if (rec.isEmpty()) "Tiền nhà, tiền mạng, lương... tự ghi vào Thu Chi đúng hạn" else "Tự ghi đúng hạn · ${rec.size} khoản đang chạy", Pal.muted, null) { page = 3; a.reload() })
        autoGroup.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        val bankWarn = BankAuto.enabled(a) && !BankAuto.granted(a)
        autoGroup.addView(item("Tự ghi từ MB Bank", if (BankAuto.enabled(a)) BankAuto.statusLine(a) else "Đọc thông báo biến động số dư của MB Bank, tự ghi thu chi",
            if (bankWarn) Pal.orange else Pal.muted, null) { page = 5; a.reload() })
        body.addView(autoGroup)

        body.addView(ui.txt("DỮ LIỆU", 13f, Pal.muted, true).apply { setPadding(0, ui.dp(22), 0, ui.dp(8)) })
        val group = ui.col().apply { background = ui.round(Pal.panel, 14) }
        group.addView(item("Sao lưu dữ liệu", "Xuất toàn bộ dữ liệu (giao dịch, tính lương, sự kiện, khoản lặp lại, sổ nợ) ra một tệp", Pal.muted, null) { a.backupExport() })
        group.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        group.addView(item("Khôi phục dữ liệu", "Nạp lại từ tệp sao lưu (thay thế dữ liệu hiện tại)", Pal.muted, null) { a.backupImport() })
        group.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        group.addView(item("Xuất ra Excel (.xlsx)", "Giao dịch, tổng hợp theo tháng và theo mục, sổ nợ; chọn khoảng thời gian", Pal.muted, null) { a.exportExcel() })
        group.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        // Dấu "!" cam: bấm vào để xem hướng dẫn lấy key bot; bấm vào dòng để nhập key bot, ID và bật tự động gửi
        val last = TelegramBackup.lastTime(a) > 0 && !TelegramBackup.lastOk(a) && TelegramBackup.enabled(a)
        val bang = ui.badge("!", Pal.orange, 28) { telegram.showGuide() }
        group.addView(item("Sao lưu qua Telegram", "Tự gửi tệp sao lưu vào Telegram của bạn lúc 00:00 mỗi ngày\n" + TelegramBackup.statusLine(a),
            if (last) Pal.orange else Pal.muted, bang) { telegram.showSettings { a.reload() } })
        body.addView(group)

        body.addView(ui.txt("Dữ liệu được lưu trên điện thoại. Hãy sao lưu định kỳ để tránh mất dữ liệu khi đổi hoặc đặt lại máy.", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0) })

        // Nhắc nhở: thông báo đẩy sáng, trưa, chiều, tối khi hôm nay chưa ghi khoản chi nào
        body.addView(ui.txt("NHẮC NHỞ", 13f, Pal.muted, true).apply { setPadding(0, ui.dp(22), 0, ui.dp(8)) })
        val remGroup = ui.col().apply { background = ui.round(Pal.panel, 14) }
        val remWarn = Reminder.enabled(a) && !Reminder.allowed(a)
        remGroup.addView(item("Nhắc ghi chi tiêu", "Thông báo lúc 08:00, 12:00, 17:00, 21:00 nếu hôm nay chưa ghi khoản chi\n" + Reminder.statusLine(a),
            if (remWarn) Pal.orange else Pal.muted, null) { reminder.show { a.reload() } })
        body.addView(remGroup)

        val n = Store.all(a).size
        body.addView(ui.txt("Hiện có $n giao dịch.", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(16), ui.dp(4), 0) })
        // Lịch sử phiên bản: dòng phụ là bản đang dùng ("Thu Chi vX.Y - Tên"); bấm dòng hoặc dấu "!" để xem từng bản đã cập nhật gì
        val verGroup = ui.col().apply { background = ui.round(Pal.panel, 14) }
        verGroup.addView(item("Lịch sử phiên bản", AppInfo.LABEL, Pal.muted, ui.badge("!", Pal.orange, 28) { versions.show() }) { versions.show() })
        body.addView(verGroup, ui.lpM(-1, -2, 0f, 0, 12, 0, 0))
        body.addView(ui.txt("Tác giả: Trần Phú", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(6), ui.dp(4), 0) })
        body.addView(ui.txt("Telegram: @DINOMMO", 12.5f, Pal.blue, true).apply {
            setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(8)); setOnClickListener { a.openLink("https://t.me/DINOMMO") }
        })
        scroll.addView(body)
        return scroll
    }

    private fun item(title: String, sub: String, subColor: Int, extra: View?, click: () -> Unit): View {
        val row = ui.row().apply { setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(15)); setOnClickListener { click() } }
        val left = ui.col()
        left.addView(ui.txt(title, 16f, Color.WHITE, true))
        left.addView(ui.txt(sub, 12.5f, subColor).apply { setPadding(0, ui.dp(3), 0, 0) })
        row.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        if (extra != null) row.addView(extra, ui.lpM(ui.dp(28), ui.dp(28), 0f, 10, 0, 0, 0))
        row.addView(ui.txt("›", 24f, Pal.muted).apply { setPadding(ui.dp(10), 0, 0, 0) })
        return row
    }
}
