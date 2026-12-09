package vn.thuchipro.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SendResult(val ok: Boolean, val message: String)

/**
 * Sao lưu qua Telegram: người dùng tự tạo bot (lấy Key bot ở @BotFather) và nhập ID của mình.
 * App gửi tệp sao lưu JSON vào chat đó. Chế độ tự động: mỗi ngày lúc 00:00 (báo thức hệ thống);
 * nếu lúc đó không có mạng thì bỏ qua và để đến 00:00 ngày hôm sau.
 */
object TelegramBackup {
    private const val PREF = "thuchi_telegram"
    const val ACTION_DAILY = "vn.thuchipro.app.DAILY_BACKUP"

    /** Địa chỉ máy chủ Telegram Bot API (đổi được để kiểm thử với máy chủ giả). */
    var apiBase = "https://api.telegram.org"

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    fun token(c: Context): String = prefs(c).getString("token", "") ?: ""
    fun chatId(c: Context): String = prefs(c).getString("chat", "") ?: ""
    fun autoFlag(c: Context): Boolean = prefs(c).getBoolean("enabled", false)
    fun configured(c: Context): Boolean = token(c).isNotBlank() && chatId(c).isNotBlank()
    fun enabled(c: Context): Boolean = autoFlag(c) && configured(c)

    fun save(c: Context, token: String, chat: String, enabled: Boolean) {
        prefs(c).edit().putString("token", token).putString("chat", chat).putBoolean("enabled", enabled).apply()
        schedule(c)
    }

    private fun record(c: Context, ok: Boolean, msg: String) {
        prefs(c).edit().putLong("last_time", System.currentTimeMillis()).putBoolean("last_ok", ok).putString("last_msg", msg).apply()
    }

    fun lastTime(c: Context): Long = prefs(c).getLong("last_time", 0L)
    fun lastOk(c: Context): Boolean = prefs(c).getBoolean("last_ok", false)
    fun lastMessage(c: Context): String = prefs(c).getString("last_msg", "") ?: ""

    /** Dòng trạng thái ngắn hiện dưới mục "Sao lưu qua Telegram". */
    fun statusLine(c: Context): String {
        if (!configured(c)) return "Chưa cài đặt · bấm dấu ! để xem cách lấy key bot"
        val head = if (enabled(c)) "Đang bật" else "Đang tắt tự động"
        val t = lastTime(c)
        if (t == 0L) return head
        return head + " · Lần gửi gần nhất: " + Dates.stamp(t) + (if (lastOk(c)) " (thành công)" else " (lỗi)")
    }

    // ---------------------------------------------------------------- báo thức 00:00 hằng ngày

    /** 0h00 của ngày kế tiếp (luôn nằm trong tương lai). */
    fun nextMidnight(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_MONTH, 1)
        return cal.timeInMillis
    }

    private fun pending(c: Context): PendingIntent {
        val i = Intent(c, BackupReceiver::class.java).setAction(ACTION_DAILY)
        return PendingIntent.getBroadcast(c, 7001, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Đặt (hoặc hủy) báo thức cho 00:00 ngày kế tiếp. Gọi lại nhiều lần vẫn an toàn vì báo thức cũ bị thay thế. */
    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(c)
        if (enabled(c)) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnight(), pi) else am.cancel(pi)
    }

    private fun dayKey(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Chạy khi báo thức nổ (trên luồng nền). Không có mạng thì bỏ qua, ngày hôm sau báo thức sẽ nổ lại. */
    fun runDaily(c: Context) {
        if (!enabled(c)) return
        val today = dayKey()
        if (prefs(c).getInt("last_auto_day", 0) == today) return    // hôm nay đã xử lý rồi, tránh gửi trùng
        prefs(c).edit().putInt("last_auto_day", today).apply()
        if (!hasNetwork(c)) { record(c, false, "Không có mạng lúc gửi tự động, chuyển sang ngày hôm sau"); return }
        val r = send(token(c), chatId(c), Store.export(c), Store.all(c).size, "tự động")
        record(c, r.ok, r.message)
    }

    fun hasNetwork(c: Context): Boolean {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(n) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    // ---------------------------------------------------------------- gửi tệp lên Telegram (gọi trên luồng nền)

    fun send(token: String, chat: String, json: String, count: Int, label: String): SendResult {
        val now = Date()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(now)
        val caption = "Thu Chi · sao lưu $label · ${Dates.stamp(now.time)} · $count giao dịch"
        return post(token, chat, "ThuChi_saoluu_$stamp.json", json.toByteArray(Charsets.UTF_8), caption)
    }

    private fun post(token: String, chat: String, fileName: String, bytes: ByteArray, caption: String): SendResult {
        val boundary = "----ThuChi" + System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            conn = URL("$apiBase/bot$token/sendDocument").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.outputStream.use { out ->
                fun field(name: String, value: String) {
                    out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n").toByteArray(Charsets.UTF_8))
                }
                field("chat_id", chat)
                field("caption", caption)
                out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"document\"; filename=\"$fileName\"\r\nContent-Type: application/json\r\n\r\n").toByteArray(Charsets.UTF_8))
                out.write(bytes)
                out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code in 200..299) return SendResult(true, "Đã gửi")
            val desc = try { JSONObject(body).optString("description") } catch (e: Exception) { "" }
            return SendResult(false, explain(code, desc))
        } catch (e: java.io.IOException) {
            return SendResult(false, "Không kết nối được tới Telegram. Hãy kiểm tra mạng (nếu nhà mạng chặn Telegram, cần bật VPN).")
        } catch (e: Exception) {
            return SendResult(false, "Lỗi khi gửi: " + e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun explain(code: Int, desc: String): String = when {
        code == 401 || code == 404 -> "Key bot không đúng. Hãy sao chép lại đầy đủ từ @BotFather."
        code == 400 && desc.contains("chat not found", ignoreCase = true) -> "Không tìm thấy ID này. Hãy mở bot của bạn, bấm Start rồi kiểm tra lại ID."
        code == 403 -> "Bot chưa được phép nhắn cho bạn. Hãy mở bot, bấm Start (hoặc bỏ chặn bot)."
        code == 429 -> "Telegram đang giới hạn tốc độ, hãy thử lại sau ít phút."
        else -> "Telegram báo lỗi $code" + (if (desc.isBlank()) "" else ": $desc")
    }
}

/** Nhận báo thức 00:00 và việc khởi động lại máy / cập nhật app (báo thức bị xóa khi tắt máy nên phải đặt lại). */
class BackupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.action == TelegramBackup.ACTION_DAILY) {
            TelegramBackup.schedule(app)   // đặt báo thức cho ngày kế tiếp TRƯỚC, để chuỗi không đứt dù lần gửi này lỗi
            val pr = goAsync()
            Thread {
                try { TelegramBackup.runDaily(app) } catch (e: Exception) { } finally { pr.finish() }
            }.start()
        } else {
            TelegramBackup.schedule(app)
        }
    }
}
