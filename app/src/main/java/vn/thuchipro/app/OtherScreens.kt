package vn.thuchipro.app

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** Tab "Tiện ích": để trống, sẽ bổ sung sau. */
class UtilityScreen(private val ui: Ui) {
    fun build(a: MainActivity): View {
        val box = ui.col().apply { gravity = Gravity.CENTER; setPadding(ui.dp(32), 0, ui.dp(32), ui.dp(60)) }
        box.addView(ui.txt("Chưa có tiện ích nào", 16f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        box.addView(ui.txt("Mục này đang để trống, các tiện ích sẽ được thêm vào sau.", 13.5f, Pal.muted).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(8), 0, 0) })
        return box
    }
}

/** Tab "Khác": sao lưu, khôi phục, sao lưu qua Telegram, nhắc nhở và thông tin tác giả. */
class MoreScreen(private val a: MainActivity, private val ui: Ui) {
    private val telegram = TelegramDialogs(a, ui)
    private val reminder = ReminderDialogs(a, ui)

    fun build(): View {
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(24)) }

        body.addView(ui.txt("DỮ LIỆU", 13f, Pal.muted, true).apply { setPadding(0, 0, 0, ui.dp(8)) })
        val group = ui.col().apply { background = ui.round(Pal.panel, 14) }
        group.addView(item("Sao lưu dữ liệu", "Xuất toàn bộ giao dịch ra một tệp", Pal.muted, null) { a.backupExport() })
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
        body.addView(ui.txt("Thu Chi · phiên bản 1.0", 12.5f, Pal.dim).apply { setPadding(ui.dp(4), ui.dp(6), ui.dp(4), 0) })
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
