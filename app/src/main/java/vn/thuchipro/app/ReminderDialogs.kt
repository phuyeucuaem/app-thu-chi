package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast

/** Hộp thoại cài đặt nhắc nhở ghi chi tiêu (thông báo sáng, trưa, chiều, tối). */
class ReminderDialogs(private val a: MainActivity, private val ui: Ui) {

    fun show(onChanged: () -> Unit) {
        val scroll = ScrollView(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(4)) }
        scroll.addView(box)

        val on = Switch(a).apply { text = "Nhắc tôi ghi chi tiêu"; setTextColor(Color.WHITE); isChecked = Reminder.enabled(a) }
        val times = ui.txt("Sáng 08:00  ·  Trưa 12:00  ·  Chiều 17:00  ·  Tối 21:00", 14f, Color.WHITE, true).apply { setPadding(0, ui.dp(14), 0, ui.dp(6)) }
        val rule = ui.txt(
            "• Chỉ nhắc khi hôm nay bạn chưa ghi khoản CHI nào. Ghi xong là Đồng tiền im lặng đến hết ngày.\n" +
            "• Hôm nào thật sự không tiêu gì: bấm \"Hôm nay không chi\" ngay trên thông báo, hôm đó sẽ không nhắc nữa.\n" +
            "• Mỗi lần một câu khác nhau. Ghi chi tiêu nhiều ngày liên tiếp thì Đồng tiền sẽ nhắc bạn giữ chuỗi.\n" +
            "• Bấm vào thông báo để mở thẳng hộp ghi khoản chi.", 12.5f, Pal.muted)
        val status = ui.txt("", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(12), 0, ui.dp(4)) }
        fun say(msg: String, color: Int) { status.text = msg; status.setTextColor(color) }
        say("Trạng thái: " + Reminder.statusLine(a), if (Reminder.enabled(a) && !Reminder.allowed(a)) Pal.orange else Pal.muted)

        val test = ui.action("Gửi thử một thông báo", Pal.blue) { }
        test.setOnClickListener {
            if (!Reminder.allowed(a)) {
                Reminder.ensurePermission(a, true)
                say("Chưa được cấp quyền hiện thông báo. Hãy bấm \"Cho phép\" nếu máy hỏi, hoặc mở cài đặt thông báo bên dưới và bật cho Thu Chi.", Pal.orange)
            } else {
                Reminder.showSample(a)
                say("Đã gửi! Kéo thanh thông báo từ trên xuống để xem.", Pal.green)
            }
        }
        val settings = ui.txt("Mở cài đặt thông báo của app", 14f, Pal.blue, true).apply {
            setPadding(0, ui.dp(12), 0, ui.dp(8)); setOnClickListener { a.openNotificationSettings() }
        }

        box.addView(on); box.addView(times); box.addView(rule)
        box.addView(test, ui.lpM(-1, ui.dp(46), 0f, 0, 14, 0, 0))
        box.addView(settings); box.addView(status)

        val dialog = AlertDialog.Builder(a).setTitle("Nhắc ghi chi tiêu").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                val want = on.isChecked
                Reminder.setEnabled(a, want)
                if (want) Reminder.ensurePermission(a, true)
                dialog.dismiss()
                Toast.makeText(a, if (want) "Đã bật nhắc nhở lúc 08:00, 12:00, 17:00 và 21:00." else "Đã tắt nhắc nhở.", Toast.LENGTH_LONG).show()
                onChanged()
            }
        }
        dialog.show()
    }
}
