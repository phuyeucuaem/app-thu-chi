package vn.thuchipro.app

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

/**
 * Nhạc chuông báo sự kiện (chọn chung cho mọi sự kiện có bật "Phát chuông").
 * Mặc định là chuông dài khoảng 30 giây đi kèm app (res/raw/chuong_su_kien.ogg); có thể đổi sang chuông điện thoại,
 * chuông báo thức hoặc một bài bất kỳ trong máy.
 */
object EventSound {
    const val APP = 0
    const val PHONE = 1
    const val ALARM = 2
    const val CUSTOM = 3

    private fun prefs(c: Context) = c.getSharedPreferences("thuchi_event_sound", Context.MODE_PRIVATE)

    /** Lựa chọn đã lưu. Bài tự chọn mà thiếu địa chỉ thì coi như chuông của app. */
    fun mode(c: Context): Int {
        val m = prefs(c).getInt("mode", APP)
        if (m == CUSTOM && customUri(c).isBlank()) return APP
        return if (m in APP..CUSTOM) m else APP
    }

    fun customUri(c: Context): String = prefs(c).getString("uri", "") ?: ""

    fun set(c: Context, mode: Int, uri: String = "") {
        prefs(c).edit().putInt("mode", mode).putString("uri", if (mode == CUSTOM) uri else "").apply()
    }

    /** Địa chỉ âm thanh đưa cho kênh thông báo. */
    fun uri(c: Context): Uri = when (mode(c)) {
        PHONE -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ALARM -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        CUSTOM -> Uri.parse(customUri(c))
        else -> Uri.parse("android.resource://" + c.packageName + "/" + R.raw.chuong_su_kien)
    }

    /**
     * Khóa ngắn nằm trong mã kênh thông báo. Android không cho đổi âm thanh của kênh đã tạo, nên mỗi nhạc chuông
     * khác nhau dùng một kênh riêng.
     */
    fun key(c: Context): String = when (mode(c)) {
        PHONE -> "dt"
        ALARM -> "bt"
        CUSTOM -> "tu" + Integer.toHexString(customUri(c).hashCode())
        else -> "app"
    }

    /** Tên hiển thị của nhạc chuông đang chọn. */
    fun label(c: Context): String = when (mode(c)) {
        PHONE -> "Chuông điện thoại"
        ALARM -> "Chuông báo thức"
        CUSTOM -> {
            val t = try { RingtoneManager.getRingtone(c, Uri.parse(customUri(c)))?.getTitle(c) } catch (e: Exception) { null }
            val s = if (t.isNullOrBlank()) "Bài đã chọn" else t
            if (s.length > 26) s.substring(0, 25) + "…" else s
        }
        else -> "Chuông dài của app"
    }
}
