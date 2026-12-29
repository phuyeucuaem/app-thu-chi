package vn.thuchipro.app

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.Calendar
import java.util.Random

/**
 * Thông báo nhắc ghi chi tiêu 4 lần mỗi ngày (sáng, trưa, chiều, tối), chỉ khi hôm nay chưa có khoản CHI nào
 * và chưa bấm "Hôm nay không chi". Mỗi lần một câu khác nhau, có nhắc chuỗi ngày ghi chép liên tiếp.
 */
object Reminder {
    private const val PREF = "thuchi_reminder"
    const val ACTION_REMIND = "vn.thuchipro.app.REMIND"
    const val ACTION_NO_SPEND = "vn.thuchipro.app.NO_SPEND"
    private const val CHANNEL = "nhac_nho_chi_tieu"
    private const val NOTIF_ID = 9001
    val HOURS = intArrayOf(8, 12, 17, 21)

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    fun enabled(c: Context): Boolean = prefs(c).getBoolean("on", true)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("on", on).apply()
        schedule(c)
        if (!on) (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID)
    }

    /** Người dùng đã cho phép app hiện thông báo chưa (Android 13+ phải được cấp quyền, và có thể tắt trong cài đặt). */
    fun allowed(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 24) return true
        return (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()
    }

    /** Android 13+: xin quyền hiện thông báo. Mặc định chỉ hỏi một lần; force = true khi người dùng tự bật nhắc nhở. */
    fun ensurePermission(a: Activity, force: Boolean = false) {
        if (Build.VERSION.SDK_INT < 33) return
        val perm = "android.permission.POST_NOTIFICATIONS"
        if (a.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return
        if (!force && prefs(a).getBoolean("asked", false)) return
        prefs(a).edit().putBoolean("asked", true).apply()
        a.requestPermissions(arrayOf(perm), 81)
    }

    fun statusLine(c: Context): String = when {
        !enabled(c) -> "Đang tắt"
        !allowed(c) -> "Đã bật nhưng chưa được cấp quyền hiện thông báo"
        else -> "Đang bật"
    }

    // ---------------------------------------------------------------- lịch báo thức

    /** Mốc nhắc kế tiếp sau thời điểm now: trả về (thời điểm, chỉ số buổi 0..3). */
    fun nextSlot(now: Long): Pair<Long, Int> {
        val cal = Calendar.getInstance()
        for (day in 0..1) {
            for (i in HOURS.indices) {
                cal.timeInMillis = now
                cal.add(Calendar.DAY_OF_MONTH, day)
                cal.set(Calendar.HOUR_OF_DAY, HOURS[i]); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                if (cal.timeInMillis > now + 1000) return Pair(cal.timeInMillis, i)
            }
        }
        throw IllegalStateException("không có mốc kế tiếp")
    }

    private fun alarmIntent(c: Context, slot: Int, planned: Long): PendingIntent {
        val i = Intent(c, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra("slot", slot).putExtra("planned", planned)
        return PendingIntent.getBroadcast(c, 7002, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Đặt báo thức cho mốc nhắc kế tiếp (hoặc hủy nếu đã tắt). Gọi lại nhiều lần vẫn an toàn. */
    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val (t, slot) = nextSlot(System.currentTimeMillis())
        val pi = alarmIntent(c, slot, t)
        if (enabled(c)) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) else am.cancel(pi)
    }

    // ---------------------------------------------------------------- điều kiện nhắc

    private fun noSpendDays(c: Context): MutableSet<Int> =
        (prefs(c).getString("nospend", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()

    /** Bấm "Hôm nay không chi": hôm nay không nhắc nữa và vẫn tính là một ngày trong chuỗi. */
    fun markNoSpend(c: Context) {
        val days = noSpendDays(c)
        days.add(Dates.dayKey(System.currentTimeMillis()))
        val keep = days.sortedDescending().take(60)
        prefs(c).edit().putString("nospend", keep.joinToString(",")).apply()
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID)
    }

    /** Gỡ thông báo nhắc đang hiện (khi người dùng vừa ghi khoản chi). */
    fun clearNotification(c: Context) {
        try { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID) } catch (e: Exception) { }
    }

    fun loggedToday(c: Context, entries: List<Entry>, now: Long): Boolean {
        val key = Dates.dayKey(now)
        if (key in noSpendDays(c)) return true
        val from = Dates.startOfDay(now)
        return entries.any { it.type == "CHI" && it.time >= from }
    }

    /** Số ngày liên tiếp (tính đến hôm qua) đã ghi ít nhất một khoản chi hoặc bấm "Hôm nay không chi". */
    fun streak(entries: List<Entry>, noSpend: Set<Int>, now: Long): Int {
        val days = HashSet<Int>(noSpend)
        entries.filter { it.type == "CHI" }.forEach { days.add(Dates.dayKey(it.time)) }
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        var n = 0
        cal.add(Calendar.DAY_OF_MONTH, -1)
        while (n < 365 && Dates.dayKey(cal.timeInMillis) in days) { n++; cal.add(Calendar.DAY_OF_MONTH, -1) }
        return n
    }

    // ---------------------------------------------------------------- phát thông báo

    /** Chạy khi báo thức nổ. Bỏ qua nếu báo thức trễ quá lâu, đã tắt, chưa được cấp quyền hoặc hôm nay đã ghi chi. */
    fun fire(c: Context, slot: Int, planned: Long) {
        if (!enabled(c)) return
        val now = System.currentTimeMillis()
        if (planned > 0 && now - planned > 90 * 60 * 1000L) return   // máy tắt / Doze làm trễ quá 90 phút thì thôi
        if (!allowed(c)) return
        val entries = Store.all(c)
        if (loggedToday(c, entries, now)) return
        show(c, slot, entries, now)
    }

    /** Gửi thử một thông báo thật ngay bây giờ (không kiểm tra điều kiện). */
    fun showSample(c: Context) {
        val now = System.currentTimeMillis()
        show(c, slotNow(now), Store.all(c), now)
    }

    private fun slotNow(now: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        return when (cal.get(Calendar.HOUR_OF_DAY)) { in 5..9 -> 0; in 10..13 -> 1; in 14..18 -> 2; else -> 3 }
    }

    private fun show(c: Context, slot: Int, entries: List<Entry>, now: Long) {
        val n = streak(entries, noSpendDays(c), now)
        val recent = (prefs(c).getString("recent", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        val msg = ReminderTexts.pick(slot, n, recent, Random())
        prefs(c).edit().putString("recent", (listOf(msg.id) + recent).take(8).joinToString(",")).apply()
        notify(c, ReminderTexts.fill(msg.title, n), ReminderTexts.fill(msg.body, n))
    }

    @Suppress("DEPRECATION")
    private fun notify(c: Context, title: String, body: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Nhắc ghi chi tiêu", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Lời nhắc ghi khoản chi sáng, trưa, chiều, tối khi hôm nay chưa ghi"
            nm.createNotificationChannel(ch)
        }
        // Chạm vào thông báo: mở app và hiện ngay hộp ghi khoản CHI
        val open = Intent(c, MainActivity::class.java).putExtra("quick_type", "CHI").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(c, 7101, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val skip = Intent(c, ReminderReceiver::class.java).setAction(ACTION_NO_SPEND)
        val skipPi = PendingIntent.getBroadcast(c, 7102, skip, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_coin)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setColor(0xFF35CD80.toInt())
            .setCategory(Notification.CATEGORY_REMINDER)
            .addAction(0, "＋ Ghi khoản chi", openPi)
            .addAction(0, "Hôm nay không chi", skipPi)
        nm.notify(NOTIF_ID, b.build())    // cùng một id: thông báo mới thay thông báo cũ, không chồng chất
    }
}

/**
 * Nhận báo thức nhắc ghi chi tiêu, báo thức Sự kiện & Nhắc nhở, nút "Hôm nay không chi" trên thông báo,
 * và đặt lại mọi lịch sau khi khởi động máy / cập nhật app / đổi giờ.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Reminder.ACTION_REMIND -> {
                Reminder.schedule(app)    // đặt mốc kế tiếp TRƯỚC để chuỗi nhắc không đứt
                try { Reminder.fire(app, intent.getIntExtra("slot", 0), intent.getLongExtra("planned", 0L)) } catch (e: Exception) { }
            }
            Reminder.ACTION_NO_SPEND -> Reminder.markNoSpend(app)
            BankAuto.ACTION_UNDO -> BankAuto.undo(app, intent.getStringExtra(BankAuto.EXTRA_ID), intent.getIntExtra(BankAuto.EXTRA_NID, 0))   // bấm Hoàn tác ở thông báo tự ghi
            Recurring.ACTION_RUN -> Recurring.onAlarm(app)       // đến hạn khoản thu chi lặp lại: tự ghi
            EventAlarms.ACTION_FIRE -> {
                val id = intent.getStringExtra("id") ?: return
                try { EventAlarms.onFire(app, id, intent.getLongExtra("planned", 0L)) } catch (e: Exception) { }
            }
            EventAlarms.ACTION_SNOOZE_REQUEST -> {     // bấm "Lặp lại" trên thông báo
                val a = AlertInfo.from(intent) ?: return
                try { EventAlarms.snooze(app, a) } catch (e: Exception) { }
            }
            EventAlarms.ACTION_SNOOZE_FIRE -> {        // hết thời gian "Lặp lại": báo lại
                val a = AlertInfo.from(intent) ?: return
                try { EventAlarms.onSnooze(app, a) } catch (e: Exception) { }
            }
            EventAlarms.ACTION_STOP -> {               // bấm "Dừng" trên thông báo
                try { EventAlarms.stop(app, intent.getIntExtra("nid", 0)) } catch (e: Exception) { }
            }
            else -> {
                Reminder.schedule(app)
                try { EventAlarms.scheduleAll(app) } catch (e: Exception) { }
                Recurring.onAlarm(app)         // ghi bù các khoản lặp lại đến hạn lúc máy tắt, rồi hẹn lại
                EventWidget.refresh(app)       // khởi động máy / đổi giờ / cập nhật app: hẹn lại lần làm mới của widget sự kiện
            }
        }
    }
}
