package vn.thuchipro.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import kotlin.math.abs

/**
 * Báo thức và thông báo cho Sự kiện & Nhắc nhở.
 * Mỗi sự kiện giữ ĐÚNG MỘT báo thức: mốc nhắc gần nhất sắp tới. Khi nổ, app phát thông báo rồi đặt báo thức cho mốc kế tiếp
 * (mốc trước giờ khác, hoặc lần lặp sau), nên không bao giờ phải đặt hàng trăm báo thức một lúc.
 * Chuông và rung chọn theo từng sự kiện bằng 4 kênh thông báo (chuông+rung, chỉ chuông, chỉ rung, im lặng).
 * Nhạc chuông là bài dài (mặc định ~30 giây) chọn chung trong EventSound.
 */
object EventAlarms {
    const val ACTION_FIRE = "vn.thuchipro.app.EVENT_FIRE"
    const val EXTRA_OPEN = "open_events"
    private const val STALE_MS = 60 * 60 * 1000L      // báo thức trễ quá 1 giờ (máy tắt, Doze) thì bỏ, tránh nhắc sai thời điểm

    // ---------------------------------------------------------------- báo thức

    private fun pending(c: Context, id: String, planned: Long, create: Boolean): PendingIntent? {
        val i = Intent(c, ReminderReceiver::class.java).setAction(ACTION_FIRE).setData(Uri.parse("thuchi://event/$id"))
            .putExtra("id", id).putExtra("planned", planned)
        val flags = PendingIntent.FLAG_IMMUTABLE or (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE)
        return PendingIntent.getBroadcast(c, 7300, i, flags)
    }

    /** Báo thức nên chính xác tới từng phút; nếu máy không cho phép báo thức chính xác thì dùng báo thức thường (có thể trễ vài phút). */
    private fun setAlarm(am: AlarmManager, t: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        }
    }

    fun cancel(c: Context, id: String) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(c, id, 0L, false) ?: return
        am.cancel(pi); pi.cancel()
    }

    /** Đặt (hoặc đặt lại) báo thức cho mốc nhắc kế tiếp sau [after] của sự kiện. Sự kiện đã tắt thì chỉ hủy báo thức. */
    fun schedule(c: Context, e: EventItem, after: Long = System.currentTimeMillis()) {
        cancel(c, e.id)
        if (!e.enabled) return
        val t = Events.nextFires(e, after).firstOrNull()?.second ?: return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        setAlarm(am, t, pending(c, e.id, t, true)!!)
    }

    /** Đặt lại tất cả (mở app, khởi động máy, đổi giờ / múi giờ, cập nhật app, khôi phục dữ liệu). An toàn khi gọi nhiều lần. */
    fun scheduleAll(c: Context) { Events.all(c).forEach { schedule(c, it) } }

    /** Chạy khi báo thức nổ. [now] chỉ để kiểm thử, bình thường là giờ hiện tại. */
    fun onFire(c: Context, id: String, planned: Long, now: Long = System.currentTimeMillis()) {
        val e = Events.get(c, id) ?: return
        // Các mốc nhắc rơi đúng thời điểm báo thức này (thường là một; có thể hai nếu hai lần lặp trùng giờ phát)
        val due = e.offsets.mapNotNull { o -> Events.nextFire(e, o, planned - 1000)?.let { t -> if (t <= planned + 1000) Pair(o, t) else null } }
        // Đặt mốc kế tiếp TRƯỚC khi phát thông báo để chuỗi nhắc không đứt dù việc phát thông báo gặp lỗi
        schedule(c, e, maxOf(now, planned + 1000))
        if (!e.enabled || !Reminder.allowed(c)) return
        if (planned > 0 && now - planned > STALE_MS) return
        due.forEach { (o, t) -> try { notify(c, e, o, t + o * 60_000L, false) } catch (ex: Exception) { } }
    }

    /** Gửi thử một thông báo ngay, đúng với chuông / rung của sự kiện. */
    fun showTest(c: Context, e: EventItem) { notify(c, e, 0, System.currentTimeMillis(), true) }

    // ---------------------------------------------------------------- thông báo

    /** Mã kênh. Kênh có chuông mang khóa của nhạc chuông đang chọn (xem EventSound.key), nên đổi nhạc là sang kênh mới. */
    private fun channelId(c: Context, sound: Boolean, vibrate: Boolean): String =
        "su_kien_" + (if (sound) EventSound.key(c) else "im") + "_" + (if (vibrate) "rung" else "khongrung")

    private fun ensureChannel(c: Context, nm: NotificationManager, sound: Boolean, vibrate: Boolean) {
        if (Build.VERSION.SDK_INT < 26) return
        val name = when {
            sound && vibrate -> "Sự kiện: chuông và rung"
            sound -> "Sự kiện: chỉ chuông"
            vibrate -> "Sự kiện: chỉ rung"
            else -> "Sự kiện: im lặng"
        }
        val ch = NotificationChannel(channelId(c, sound, vibrate), name, if (sound || vibrate) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW)
        ch.description = "Nhắc sự kiện, cuộc họp theo giờ bạn đã đặt"
        if (sound) {
            // Nhạc chuông dài của app (hoặc bài đã chọn); phát đến hết bài, kéo thông báo đi là tắt
            ch.setSound(EventSound.uri(c), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        } else ch.setSound(null, null)
        ch.enableVibration(vibrate)
        if (vibrate) ch.vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
        nm.createNotificationChannel(ch)
        removeOldChannels(c, nm)
    }

    /** Xóa các kênh sự kiện của nhạc chuông cũ (kể cả kênh của bản trước dùng nhạc thông báo ngắn mặc định). */
    private fun removeOldChannels(c: Context, nm: NotificationManager) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val keep = HashSet<String>()
            for (sound in listOf(true, false)) for (vib in listOf(true, false)) keep.add(channelId(c, sound, vib))
            for (ch in nm.notificationChannels) if (ch.id.startsWith("su_kien_") && ch.id !in keep) nm.deleteNotificationChannel(ch.id)
        } catch (e: Exception) { }
    }

    private fun hhmm(ts: Long): String = Dates.timeLabel(ts)

    @Suppress("DEPRECATION")
    private fun notify(c: Context, e: EventItem, offset: Int, occ: Long, test: Boolean) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(c, nm, e.sound, e.vibrate)
        val whenText = hhmm(occ) + " · " + if (e.lunar) Events.dateWithLunar(occ) else Dates.dayLabel(occ)
        val head = when {
            test -> "Thông báo thử"
            offset <= 0 -> "Đến giờ rồi"
            else -> "Còn ${Events.offsetLabel(offset)} nữa"
        }
        val body = head + " · " + whenText + (if (e.note.isBlank()) "" else "\n" + e.note)
        val open = Intent(c, MainActivity::class.java).putExtra(EXTRA_OPEN, "1").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(c, 7401, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, channelId(c, e.sound, e.vibrate)) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_event)
            .setContentTitle(e.title)
            .setContentText(head + " · " + whenText)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setWhen(occ).setShowWhen(true)
            .setColor(0xFF4DA6E8.toInt())
            .setCategory(Notification.CATEGORY_EVENT)
        if (Build.VERSION.SDK_INT < 26) {
            // Máy đời cũ không có kênh thông báo: chuông / rung đặt trực tiếp trên thông báo
            var d = 0
            if (e.sound) b.setSound(EventSound.uri(c))
            if (e.vibrate) d = d or Notification.DEFAULT_VIBRATE
            b.setDefaults(d).setPriority(Notification.PRIORITY_HIGH)
        }
        val nid = if (test) 9100 else 9200 + abs((e.id + "#" + offset).hashCode() % 100000)
        nm.notify(nid, b.build())      // cùng sự kiện + cùng mốc: thông báo mới thay thông báo cũ
    }
}
