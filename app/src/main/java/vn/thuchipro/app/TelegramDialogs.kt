package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.text.InputType
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Hộp thoại cài đặt sao lưu Telegram và hộp hướng dẫn lấy key bot / ID. */
class TelegramDialogs(private val a: MainActivity, private val ui: Ui) {

    fun showSettings(onChanged: () -> Unit) {
        val scroll = ScrollView(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(4)) }
        scroll.addView(box)

        val token = EditText(a).apply {
            hint = "Key bot (dạng 123456789:AAH...)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_NEXT; setTextColor(Color.WHITE); setHintTextColor(Pal.muted); setText(TelegramBackup.token(a))
        }
        val chat = EditText(a).apply {
            hint = "ID của bạn (dãy số, ví dụ 123456789)"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            imeOptions = EditorInfo.IME_ACTION_DONE; setTextColor(Color.WHITE); setHintTextColor(Pal.muted); setText(TelegramBackup.chatId(a))
        }
        val auto = Switch(a).apply { text = "Tự động gửi lúc 00:00 mỗi ngày"; setTextColor(Color.WHITE); isChecked = TelegramBackup.autoFlag(a) }
        val status = ui.txt("", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(10), 0, ui.dp(4)) }
        val rule = "Nếu lúc 00:00 máy không có mạng, app bỏ qua và thử lại vào 00:00 ngày hôm sau."
        status.text = if (TelegramBackup.enabled(a)) "Lần gửi tự động kế tiếp: ${Dates.stamp(TelegramBackup.nextMidnight())}.\n$rule" else rule

        fun say(msg: String, color: Int) { status.text = msg; status.setTextColor(color) }

        val test = ui.action("Gửi thử ngay", Pal.blue) { }
        fun doTest() {
            val tk = token.text.toString().trim(); val id = chat.text.toString().trim()
            val err = validate(tk, id)
            if (err != null) { say(err, Pal.red); return }
            test.text = "Đang gửi..."; test.isEnabled = false
            val json = Store.export(a); val n = Store.all(a).size
            Thread {
                val r = TelegramBackup.send(tk, id, json, n, "gửi thử")
                a.runOnUiThread {
                    test.text = "Gửi thử ngay"; test.isEnabled = true
                    if (r.ok) say("Đã gửi! Hãy mở Telegram kiểm tra xem có nhận được tệp sao lưu không.", Pal.green) else say(r.message, Pal.red)
                }
            }.start()
        }
        test.setOnClickListener { doTest() }

        val guide = ui.txt("!  Hướng dẫn lấy key bot và ID", 14f, Pal.orange, true).apply {
            setPadding(0, ui.dp(12), 0, ui.dp(12)); setOnClickListener { showGuide() }
        }

        box.addView(token); box.addView(chat)
        box.addView(auto, ui.lpM(-1, -2, 0f, 0, 14, 0, 0))
        box.addView(guide)
        box.addView(test, ui.lp(-1, ui.dp(46)))
        box.addView(status)

        val dialog = AlertDialog.Builder(a).setTitle("Sao lưu qua Telegram").setView(scroll)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        fun submit() {
            val tk = token.text.toString().trim(); val id = chat.text.toString().trim(); val on = auto.isChecked
            if (tk.isBlank() && id.isBlank() && !on) {          // để trống hết = xóa cấu hình
                TelegramBackup.save(a, "", "", false); dialog.dismiss(); onChanged(); return
            }
            val err = validate(tk, id)
            if (err != null) { say(err, Pal.red); return }
            TelegramBackup.save(a, tk, id, on)
            dialog.dismiss()
            Toast.makeText(a, if (on) "Đã lưu. Tự động gửi lúc 00:00 mỗi ngày." else "Đã lưu. Tự động gửi đang tắt.", Toast.LENGTH_LONG).show()
            onChanged()
        }
        dialog.setOnShowListener { dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }

    private fun validate(tk: String, id: String): String? {
        if (tk.isBlank()) return "Hãy nhập Key bot. Bấm dấu ! để xem cách lấy."
        if (!Regex("^\\d+:[A-Za-z0-9_-]+$").matches(tk)) return "Key bot chưa đúng dạng (phải giống 123456789:AAH...). Hãy sao chép lại từ @BotFather."
        if (id.isBlank()) return "Hãy nhập ID của bạn. Bấm dấu ! để xem cách lấy."
        if (!Regex("^-?\\d+$").matches(id)) return "ID chỉ gồm chữ số (nhóm Telegram có thêm dấu - ở đầu)."
        return null
    }

    /** Hướng dẫn từng bước lấy Key bot và ID. */
    fun showGuide() {
        val msg = "BƯỚC 1 · Tạo bot và lấy KEY BOT\n" +
            "• Mở Telegram, tìm @BotFather (có dấu tích xanh), bấm Start.\n" +
            "• Gửi lệnh /newbot, đặt tên bot, rồi đặt tên đăng nhập kết thúc bằng \"bot\" (ví dụ thuchi_cuaban_bot).\n" +
            "• BotFather trả lời một dòng sau chữ \"Use this token to access the HTTP API\", dạng 123456789:AAH...xyz. Đó là KEY BOT. Bấm giữ để sao chép rồi dán vào ô Key bot.\n\n" +
            "BƯỚC 2 · Bấm Start cho bot của bạn\n" +
            "• Mở bot vừa tạo (bấm vào đường dẫn t.me/... BotFather gửi) và bấm Start hoặc nhắn một tin bất kỳ. Nếu bỏ bước này, bot không gửi được tin cho bạn.\n\n" +
            "BƯỚC 3 · Lấy ID của bạn\n" +
            "• Tìm @userinfobot trên Telegram, bấm Start. Bot trả lời dòng \"Id: 123456789\". Đó là ID, dán vào ô ID.\n" +
            "• Cách khác: sau khi nhắn cho bot của bạn, mở trình duyệt vào https://api.telegram.org/bot<KEY>/getUpdates (thay <KEY> bằng key bot) và tìm \"chat\":{\"id\": ... }.\n\n" +
            "BƯỚC 4 · Kiểm tra\n" +
            "• Bấm \"Gửi thử ngay\". Nhận được tệp trong Telegram là xong, rồi bật công tắc tự động và bấm Lưu.\n\n" +
            "LƯU Ý\n" +
            "• Không chia sẻ key bot cho ai: ai có key đều điều khiển được bot của bạn.\n" +
            "• Báo thức 00:00 có thể trễ vài phút. Để chắc chắn app chạy khi máy ngủ: Cài đặt > Ứng dụng > Thu Chi > Pin > chọn \"Không hạn chế\", và đừng cho app vào danh sách ứng dụng ngủ.\n" +
            "• Nếu bạn buộc dừng (Force stop) app thì báo thức bị hủy cho đến lần mở app kế tiếp."
        val dialog = AlertDialog.Builder(a).setTitle("Cách lấy key bot và ID").setMessage(msg)
            .setNeutralButton("Mở @BotFather", null).setPositiveButton("Đã hiểu", null).create()
        dialog.setOnShowListener { dialog.getButton(-3).setOnClickListener { a.openLink("https://t.me/BotFather") } }
        dialog.show()
    }
}
