package vn.thuchipro.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

/**
 * Một khoản thu / chi lặp lại (tiền nhà, tiền net, lương...). Đến hạn app tự ghi vào Thu Chi lúc [Recurring.HOUR] giờ.
 *  - [type]: "THU" hoặc "CHI" (cùng quy ước với [Entry]).
 *  - [year]/[month]/[day]: ngày của lần ghi đầu tiên (tháng 1..12). Ngày trong quá khứ thì các lần đã qua được ghi bù ngay.
 *  - [lastGen]: thời điểm của lần đã ghi gần nhất (0 = chưa ghi lần nào). Mỗi lần diễn ra chỉ được ghi đúng một lần.
 */
data class RecurItem(
    val id: String, val type: String, val amount: Long, val category: String, val note: String,
    val repeat: Int, val year: Int, val month: Int, val day: Int, val lastGen: Long, val enabled: Boolean
)

object Recurring {
    const val DAILY = 1; const val WEEKLY = 2; const val MONTHLY = 3; const val YEARLY = 4
    const val HOUR = 8                      // giờ tự ghi trong ngày
    const val MAX_BACKFILL = 366            // ghi bù tối đa bấy nhiêu lần một lúc (lấy các lần gần nhất)
    const val ACTION_RUN = "vn.thuchipro.app.RECURRING_RUN"
    private const val PREF = "thuchi_recurring"
    private const val KEY = "list"
    private const val CHANNEL = "thu_chi_lap_lai"
    private const val NOTIF_ID = 9002
    private const val GUARD = 40_000        // chặn vòng lặp vô hạn nếu dữ liệu lạ

    fun newId(): String = UUID.randomUUID().toString()

    // ================================================================ lưu trữ

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    private fun toJson(r: RecurItem): JSONObject = JSONObject().put("id", r.id).put("type", r.type).put("amount", r.amount)
        .put("category", r.category).put("note", r.note).put("repeat", r.repeat).put("year", r.year).put("month", r.month)
        .put("day", r.day).put("lastGen", r.lastGen).put("enabled", r.enabled)

    fun toJson(list: List<RecurItem>): JSONArray { val a = JSONArray(); list.forEach { a.put(toJson(it)) }; return a }

    /** Đọc danh sách; giá trị lạ được đưa về khoảng hợp lệ để tệp sao lưu hỏng không làm app lỗi. */
    fun parse(a: JSONArray): MutableList<RecurItem> {
        val out = mutableListOf<RecurItem>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val type = if (o.optString("type") == "THU") "THU" else "CHI"
            out.add(RecurItem(o.getString("id"), type, o.optLong("amount").coerceAtLeast(0), o.optString("category"), o.optString("note"),
                o.optInt("repeat", MONTHLY).coerceIn(DAILY, YEARLY), o.optInt("year", 2026), o.optInt("month", 1).coerceIn(1, 12),
                o.optInt("day", 1).coerceIn(1, 31), o.optLong("lastGen", 0L), o.optBoolean("enabled", true)))
        }
        return out
    }

    fun all(c: Context): MutableList<RecurItem> =
        try { parse(JSONArray(prefs(c).getString(KEY, "[]") ?: "[]")) } catch (e: Exception) { mutableListOf() }

    fun save(c: Context, list: List<RecurItem>) { prefs(c).edit().putString(KEY, toJson(list).toString()).apply() }

    fun upsert(c: Context, r: RecurItem) {
        val l = all(c); val i = l.indexOfFirst { it.id == r.id }
        if (i >= 0) l[i] = r else l.add(r)
        save(c, l)
    }

    fun delete(c: Context, id: String) { save(c, all(c).filter { it.id != id }) }
    fun hasData(c: Context): Boolean = all(c).isNotEmpty()
    fun backup(c: Context): JSONArray = toJson(all(c))
    fun replace(c: Context, list: List<RecurItem>) = save(c, list)

    // ================================================================ tính các lần diễn ra

    private fun at(y: Int, m: Int, d: Int): Long {
        val c = Calendar.getInstance(); c.clear(); c.set(y, m - 1, d, HOUR, 0, 0); return c.timeInMillis
    }

    /** Lần diễn ra thứ n (n >= 0). Ngày 31 hoặc 29/2 rơi vào tháng không có ngày đó thì lùi về ngày cuối tháng. */
    fun occurrence(r: RecurItem, n: Int): Long = when (r.repeat) {
        DAILY -> at(r.year, r.month, r.day + n)
        WEEKLY -> at(r.year, r.month, r.day + 7 * n)
        MONTHLY -> {
            val total = (r.month - 1) + n
            val y = r.year + total / 12; val m = total % 12 + 1
            at(y, m, minOf(r.day, Dates.daysIn(y, m - 1)))
        }
        else -> { val y = r.year + n; at(y, r.month, minOf(r.day, Dates.daysIn(y, r.month - 1))) }
    }

    /** Các lần đến hạn mà chưa được ghi: sau [RecurItem.lastGen] và không muộn hơn [now]. Tối đa [MAX_BACKFILL] lần gần nhất. */
    fun due(r: RecurItem, now: Long): List<Long> {
        val out = ArrayList<Long>()
        var n = 0
        while (n < GUARD) {
            val t = occurrence(r, n++)
            if (t > now) break
            if (t > r.lastGen) out.add(t)
        }
        return if (out.size > MAX_BACKFILL) out.subList(out.size - MAX_BACKFILL, out.size).toList() else out
    }

    /** Lần diễn ra kế tiếp sau thời điểm [after] (không tính chính [after]). */
    fun nextAfter(r: RecurItem, after: Long): Long {
        var n = 0; var t = occurrence(r, 0)
        while (t <= after && n < GUARD) t = occurrence(r, ++n)
        return t
    }

    // ================================================================ tự ghi

    /**
     * Ghi các lần đã đến hạn của mọi khoản đang bật vào danh sách giao dịch (mỗi lần với đúng thời điểm của nó).
     * An toàn khi gọi nhiều lần: lần đã ghi không bị ghi lại. Trả về các giao dịch vừa tạo.
     */
    fun run(c: Context, now: Long = System.currentTimeMillis()): List<Entry> {
        val list = all(c)
        val made = ArrayList<Entry>()
        val updated = ArrayList<RecurItem>()
        for (r in list) {
            if (!r.enabled) { updated.add(r); continue }
            val d = due(r, now)
            d.forEach { t -> made.add(Entry(UUID.randomUUID().toString(), r.type, r.amount, r.category, r.note, t)) }
            updated.add(if (d.isEmpty()) r else r.copy(lastGen = d.last()))
        }
        if (made.isEmpty()) return made
        Store.addMany(c, made)              // ghi giao dịch trước, rồi mới đánh dấu đã ghi
        save(c, updated)
        if (made.any { it.type == "CHI" && Dates.dayKey(it.time) == Dates.dayKey(now) }) Reminder.clearNotification(c)
        return made
    }

    /** Hẹn báo thức đánh thức app đúng lần đến hạn kế tiếp (báo thức thường, trễ vài phút cũng không sao). Không còn khoản nào thì hủy. */
    fun schedule(c: Context) {
        try {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val next = all(c).filter { it.enabled }.map { nextAfter(it, it.lastGen) }.minOrNull()
            if (next == null) { cancelAlarm(c, am); return }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, runIntent(c, PendingIntent.FLAG_UPDATE_CURRENT)!!)
        } catch (e: Exception) { }
    }

    private fun runIntent(c: Context, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(c, 7320, Intent(c, ReminderReceiver::class.java).setAction(ACTION_RUN), flag or PendingIntent.FLAG_IMMUTABLE)

    private fun cancelAlarm(c: Context, am: AlarmManager) {
        val pi = runIntent(c, PendingIntent.FLAG_NO_CREATE) ?: return
        am.cancel(pi); pi.cancel()
    }

    /** Chạy khi báo thức nổ (hoặc khởi động máy): ghi các khoản đến hạn, báo cho người dùng biết, rồi hẹn lần kế tiếp. */
    fun onAlarm(c: Context, now: Long = System.currentTimeMillis()) {
        val made = try { run(c, now) } catch (e: Exception) { emptyList() }
        schedule(c)
        if (made.isNotEmpty() && Reminder.allowed(c)) try { notifyMade(c, made) } catch (e: Exception) { }
    }

    /** "Đã tự ghi 2 khoản thu chi" kèm danh sách. Thông báo êm (không chuông). */
    @Suppress("DEPRECATION")
    fun notifyMade(c: Context, made: List<Entry>) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Khoản thu chi lặp lại", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Báo khi app tự ghi khoản thu chi lặp lại đến hạn"
            nm.createNotificationChannel(ch)
        }
        val lines = made.take(6).joinToString("\n") { (if (it.type == "THU") "+ " else "− ") + it.category + ": " + Store.money(it.amount) } +
            (if (made.size > 6) "\n... và ${made.size - 6} khoản khác" else "")
        val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(c, 7321, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_coin)
            .setContentTitle("Đã tự ghi ${made.size} khoản thu chi lặp lại")
            .setContentText(lines.lineSequence().first())
            .setStyle(Notification.BigTextStyle().bigText(lines))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setColor(0xFF35CD80.toInt())
        nm.notify(NOTIF_ID, b.build())
    }

    /** Ước tính tổng THU hoặc CHI mỗi tháng của các khoản đang bật (tuần = 52/12 lần, ngày = 365/12 lần, năm = 1/12). */
    fun monthlyEstimate(list: List<RecurItem>, type: String): Long = Math.round(list.filter { it.enabled && it.type == type }.sumOf { r ->
        r.amount * when (r.repeat) { DAILY -> 365.0 / 12; WEEKLY -> 52.0 / 12; MONTHLY -> 1.0; else -> 1.0 / 12 }
    })

    // ================================================================ chữ hiển thị

    fun repeatLabel(repeat: Int): String = when (repeat) { DAILY -> "Hằng ngày"; WEEKLY -> "Hằng tuần"; MONTHLY -> "Hằng tháng"; else -> "Hằng năm" }

    /** "mỗi ngày 5", "mỗi thứ Hai", "mỗi 25/12" cho dòng mô tả. */
    fun whenLabel(r: RecurItem): String = when (r.repeat) {
        DAILY -> "mỗi ngày"
        WEEKLY -> "mỗi " + Dates.weekday(occurrence(r, 0)).replaceFirstChar { it.lowercase() }
        MONTHLY -> "ngày ${r.day} hằng tháng"
        else -> "ngày ${r.day}/${r.month} hằng năm"
    }
}
