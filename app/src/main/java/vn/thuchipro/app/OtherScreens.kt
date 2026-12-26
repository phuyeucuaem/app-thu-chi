package vn.thuchipro.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** Tab "Tiện ích": danh sách tiện ích. Hiện có Tính lương và Sự kiện & Nhắc nhở; các tiện ích khác sẽ thêm sau. */
class UtilityScreen(private val a: MainActivity, private val ui: Ui) {
    private var page = 0                       // 0 = danh sách tiện ích, 1 = Tính lương, 2 = Sự kiện & Nhắc nhở
    private val salary = SalaryScreen(a, ui)
    private val events = EventScreen(a, ui)

    /** Nút Quay lại / bấm lại tab Tiện ích: lùi một bước (lịch -> danh sách người -> danh sách tiện ích). Trả về true nếu đã xử lý. */
    fun back(): Boolean {
        if (page == 0) return false
        if (page == 1 && salary.back()) return true
        if (page == 2 && events.back()) return true
        page = 0
        return true
    }

    /** Mở thẳng mục Sự kiện & Nhắc nhở (khi bấm vào thông báo sự kiện). */
    fun openEvents() { page = 2 }

    /** Tiêu đề thanh trên cùng: tên mục đang mở, còn ở danh sách thì là "Tiện ích". */
    fun title(): String = when (page) { 1 -> "Tính lương"; 2 -> events.title(); else -> "Tiện ích" }

    fun build(): View = when (page) { 1 -> salary.build(); 2 -> events.build(); else -> menu() }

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
        body.addView(group)
        body.addView(ui.txt("Các tiện ích khác sẽ được thêm vào sau.", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0) })
        scroll.addView(body)
        return scroll
    }
}

/** Tab "Khác": sao lưu, khôi phục, sao lưu qua Telegram, nhắc nhở và thông tin tác giả. */
class MoreScreen(private val a: MainActivity, private val ui: Ui) {
    /** Số phiên bản của bản đang cài (tăng dần theo mỗi lần build trên GitHub), để biết đã cập nhật đúng bản mới chưa. */
    @Suppress("DEPRECATION")
    private fun versionName(): String = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "1.0" } catch (e: Exception) { "1.0" }

    private val telegram = TelegramDialogs(a, ui)
    private val reminder = ReminderDialogs(a, ui)

    fun build(): View {
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(24)) }

        body.addView(ui.txt("DỮ LIỆU", 13f, Pal.muted, true).apply { setPadding(0, 0, 0, ui.dp(8)) })
        val group = ui.col().apply { background = ui.round(Pal.panel, 14) }
        group.addView(item("Sao lưu dữ liệu", "Xuất toàn bộ giao dịch (và dữ liệu tính lương) ra một tệp", Pal.muted, null) { a.backupExport() })
        group.addView(ui.divider(), ui.lpM(-1, ui.dp(1), 0f, 16, 0, 16, 0))
        group.addView(item("Khôi phục dữ liệu", "Nạp lại từ tệp sao lưu (thay thế dữ liệu hiện tại)", Pal.muted, null) { a.backupImport() })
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
        body.addView(ui.txt("Thu Chi · phiên bản " + versionName(), 12.5f, Pal.dim).apply { setPadding(ui.dp(4), ui.dp(6), ui.dp(4), 0) })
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
