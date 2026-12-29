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
 * Một lần báo của sự kiện: đủ thông tin để hiện thông báo, màn hình báo toàn màn hình (AlarmActivity) và đặt lại khi bấm "Lặp lại".
 * Đi kèm trong Intent nên không cần đọc lại dữ liệu sự kiện (sự kiện thử cũng dùng được).
 */
class AlertInfo(
    val eventId: String, val title: String, val note: String, val occ: Long, val offset: Int,
    val lunar: Boolean, val sound: Boolean, val vibrate: Boolean, val test: Boolean
) {
    /** Mã thông báo: cùng sự kiện + cùng mốc thì thay thế nhau; thông báo thử luôn là 9100. */
    val nid: Int get() = if (test) 9100 else 9200 + abs((eventId + "#" + offset).hashCode() % 100000)

    /** Dòng mô tả mốc báo: "Đến giờ rồi", "Còn 15 phút nữa"... Tính theo giờ hiện tại nên bản "Lặp lại" vẫn đúng. */
    fun head(now: Long = System.currentTimeMillis()): String {
        if (test) return "Thông báo thử"
        if (offset <= 0) return "Đến giờ rồi"
        val left = occ - now
        if (left <= 0L) return "Đến giờ rồi"
        return "Còn ${Events.offsetLabel(((left + 59_999L) / 60_000L).toInt())} nữa"
    }

    fun dateText(): String = if (lunar) Events.dateWithLunar(occ) else Dates.dayLabel(occ)
    fun whenText(): String = Dates.timeLabel(occ) + " · " + dateText()

    fun putTo(i: Intent): Intent = i.putExtra("a_id", eventId).putExtra("a_title", title).putExtra("a_note", note)
        .putExtra("a_occ", occ).putExtra("a_off", offset).putExtra("a_lunar", lunar)
        .putExtra("a_sound", sound).putExtra("a_vib", vibrate).putExtra("a_test", test)

    companion object {
        fun from(i: Intent): AlertInfo? {
            val id = i.getStringExtra("a_id") ?: return null
            return AlertInfo(id, i.getStringExtra("a_title") ?: "", i.getStringExtra("a_note") ?: "", i.getLongExtra("a_occ", 0L),
                i.getIntExtra("a_off", 0), i.getBooleanExtra("a_lunar", false), i.getBooleanExtra("a_sound", false),
                i.getBooleanExtra("a_vib", false), i.getBooleanExtra("a_test", false))
        }
    }
}

/**
 * Báo thức và thông báo cho Sự kiện & Nhắc nhở.
 * Mỗi sự kiện giữ ĐÚNG MỘT báo thức: mốc nhắc gần nhất sắp tới. Khi nổ, app phát thông báo rồi đặt báo thức cho mốc kế tiếp
 * (mốc trước giờ khác, hoặc lần lặp sau), nên không bao giờ phải đặt hàng trăm báo thức một lúc.
 * Chuông và rung chọn theo từng sự kiện bằng 4 kênh thông báo (chuông+rung, chỉ chuông, chỉ rung, im lặng).
 * Nhạc chuông là bài dài (mặc định ~30 giây) chọn chung trong EventSound.
 * Sự kiện bật "Phát chuông" báo kiểu đồng hồ báo thức: chuông lặp lại đến khi bấm Dừng, hiện màn hình AlarmActivity toàn màn hình
 * (cả khi đang khóa máy) có nút "Lặp lại" (báo lại sau SNOOZE_MIN phút) và thanh "trượt để dừng".
 */
object EventAlarms {
    const val ACTION_FIRE = "vn.thuchipro.app.EVENT_FIRE"
    const val ACTION_SNOOZE_REQUEST = "vn.thuchipro.app.EVENT_SNOOZE"        // bấm "Lặp lại"
    const val ACTION_SNOOZE_FIRE = "vn.thuchipro.app.EVENT_SNOOZE_FIRE"      // báo thức "lặp lại" nổ
    const val ACTION_STOP = "vn.thuchipro.app.EVENT_STOP"                    // bấm "Dừng" trên thông báo
    const val EXTRA_OPEN = "open_events"
    const val SNOOZE_MIN = 5                                                 // "Lặp lại" báo lại sau 5 phút
    const val RING_TIMEOUT_MS = 5 * 60 * 1000L                               // chuông tự tắt sau 5 phút nếu không ai bấm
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
        EventWidget.refresh(c, now)
        if (!e.enabled || !Reminder.allowed(c)) return
        if (planned > 0 && now - planned > STALE_MS) return
        due.forEach { (o, t) -> try { postAlert(c, alertOf(e, o, t + o * 60_000L, false)) } catch (ex: Exception) { } }
    }

    private fun alertOf(e: EventItem, offset: Int, occ: Long, test: Boolean) =
        AlertInfo(e.id, e.title, e.note, occ, offset, e.lunar, e.sound, e.vibrate, test)

    /** Gửi thử ngay, đúng với chuông / rung của sự kiện. Đang mở app nên màn hình báo hiện luôn để xem. */
    fun showTest(c: Context, e: EventItem) {
        val a = alertOf(e, 0, System.currentTimeMillis(), true)
        postAlert(c, a)
        if (a.sound) try { c.startActivity(screenIntent(c, a)) } catch (ex: Exception) { }
    }

    /** Gửi thử sau [seconds] giây: để khóa máy, tắt màn hình rồi xem đúng cách báo thật. */
    fun scheduleTest(c: Context, e: EventItem, seconds: Int, now: Long = System.currentTimeMillis()) {
        val t = now + seconds * 1000L
        scheduleSnooze(c, alertOf(e, 0, t, true), t)
    }

    // ---------------------------------------------------------------- lặp lại / dừng

    private fun snoozePending(c: Context, a: AlertInfo, create: Boolean): PendingIntent? {
        val i = a.putTo(Intent(c, ReminderReceiver::class.java).setAction(ACTION_SNOOZE_FIRE).setData(Uri.parse("thuchi://snooze/${a.eventId}/${a.offset}")))
        val flags = PendingIntent.FLAG_IMMUTABLE or (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE)
        return PendingIntent.getBroadcast(c, 7310, i, flags)
    }

    private fun scheduleSnooze(c: Context, a: AlertInfo, at: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        setAlarm(am, at, snoozePending(c, a, true)!!)
    }

    /** Bấm "Lặp lại": tắt thông báo đang kêu và báo lại sau [minutes] phút. */
    fun snooze(c: Context, a: AlertInfo, minutes: Int = SNOOZE_MIN, now: Long = System.currentTimeMillis()) {
        stop(c, a.nid)
        scheduleSnooze(c, a, now + minutes * 60_000L)
    }

    /** Báo thức "lặp lại" nổ: báo lại. Sự kiện đã xóa hoặc đã tắt thì thôi. */
    fun onSnooze(c: Context, a: AlertInfo) {
        if (!a.test) { val e = Events.get(c, a.eventId) ?: return; if (!e.enabled) return }
        if (!Reminder.allowed(c)) return
        postAlert(c, a)
    }

    /** Dừng: tắt thông báo (chuông và rung của thông báo tắt theo). */
    fun stop(c: Context, nid: Int) {
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(nid)
    }

    /** Từ Android 14, quyền hiện toàn màn hình khi báo có thể bị tắt; tắt thì chỉ hiện thông báo nổi ở đầu màn hình. */
    fun canFullScreen(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 34) return true
        return (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
    }

    private fun screenIntent(c: Context, a: AlertInfo): Intent =
        a.putTo(Intent(c, AlarmActivity::class.java).setData(Uri.parse("thuchi://alarm/${a.nid}")))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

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

    @Suppress("DEPRECATION")
    private fun postAlert(c: Context, a: AlertInfo) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(c, nm, a.sound, a.vibrate)
        val head = a.head()
        val whenText = a.whenText()
        val body = head + " · " + whenText + (if (a.note.isBlank()) "" else "\n" + a.note)
        val open = Intent(c, MainActivity::class.java).putExtra(EXTRA_OPEN, "1").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(c, 7401, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, channelId(c, a.sound, a.vibrate)) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_event)
            .setContentTitle(a.title)
            .setContentText(head + " · " + whenText)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setWhen(a.occ).setShowWhen(true)
            .setColor(0xFF4DA6E8.toInt())
            .setCategory(if (a.sound) Notification.CATEGORY_ALARM else Notification.CATEGORY_EVENT)
        if (a.sound) {
            // Kiểu đồng hồ báo thức: hiện màn hình báo toàn màn hình (cả khi khóa máy) + nút Lặp lại / Dừng ngay trên thông báo
            val screenPi = PendingIntent.getActivity(c, 7410, screenIntent(c, a), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.setFullScreenIntent(screenPi, true)
            val snoozeIntent = a.putTo(Intent(c, ReminderReceiver::class.java).setAction(ACTION_SNOOZE_REQUEST).setData(Uri.parse("thuchi://snooze-req/${a.nid}")))
            val stopIntent = Intent(c, ReminderReceiver::class.java).setAction(ACTION_STOP).setData(Uri.parse("thuchi://stop/${a.nid}")).putExtra("nid", a.nid)
            b.addAction(0, "Lặp lại", PendingIntent.getBroadcast(c, 7420, snoozeIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            b.addAction(0, "Dừng", PendingIntent.getBroadcast(c, 7430, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(RING_TIMEOUT_MS)
        }
        if (Build.VERSION.SDK_INT < 26) {
            // Máy đời cũ không có kênh thông báo: chuông / rung đặt trực tiếp trên thông báo
            var d = 0
            if (a.sound) b.setSound(EventSound.uri(c))
            if (a.vibrate) d = d or Notification.DEFAULT_VIBRATE
            b.setDefaults(d).setPriority(if (a.sound) Notification.PRIORITY_MAX else Notification.PRIORITY_HIGH)
        }
        val n = b.build()
        if (a.sound) n.flags = n.flags or Notification.FLAG_INSISTENT     // chuông và rung lặp lại cho đến khi bấm Dừng / Lặp lại (hoặc hết 5 phút)
        nm.notify(a.nid, n)      // cùng sự kiện + cùng mốc: thông báo mới thay thông báo cũ
    }
}
