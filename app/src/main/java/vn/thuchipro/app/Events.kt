package vn.thuchipro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

/**
 * Một sự kiện nhắc nhở (họp, đóng tiền, giỗ, sinh nhật...). Tháng đánh số 1..12 (khác Calendar).
 *  - Dương lịch: [year]/[month]/[day] là ngày bắt đầu, lặp theo [repeat].
 *  - Âm lịch: [day]/[month] là ngày tháng ÂM, luôn lặp hằng năm ([year] chỉ là năm tạo).
 *  - [offsets]: các mốc nhắc, tính bằng phút trước giờ diễn ra; 0 = đúng giờ.
 */
data class EventItem(
    val id: String, val title: String, val note: String,
    val lunar: Boolean, val year: Int, val month: Int, val day: Int,
    val hour: Int, val minute: Int, val repeat: Int,
    val offsets: List<Int>, val sound: Boolean, val vibrate: Boolean, val enabled: Boolean
)

object Events {
    const val NONE = 0; const val DAILY = 1; const val WEEKLY = 2; const val MONTHLY = 3; const val YEARLY = 4
    const val MAX_OFFSET = 365 * 24 * 60      // nhắc sớm nhất 365 ngày trước
    const val MAX_OFFSETS = 12                // tối đa 12 mốc nhắc cho một sự kiện
    private const val PREF = "thuchi_events"
    private const val KEY = "list"

    fun newId(): String = UUID.randomUUID().toString()

    // ================================================================ lưu trữ

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    private fun toJson(e: EventItem): JSONObject = JSONObject().put("id", e.id).put("title", e.title).put("note", e.note)
        .put("lunar", e.lunar).put("year", e.year).put("month", e.month).put("day", e.day).put("hour", e.hour).put("minute", e.minute)
        .put("repeat", e.repeat).put("offsets", e.offsets.joinToString(",")).put("sound", e.sound).put("vibrate", e.vibrate).put("enabled", e.enabled)

    fun toJson(list: List<EventItem>): JSONArray { val a = JSONArray(); list.forEach { a.put(toJson(it)) }; return a }

    /** Đọc danh sách sự kiện; giá trị lạ được đưa về khoảng hợp lệ để tệp sao lưu hỏng không làm app lỗi. */
    fun parse(a: JSONArray): MutableList<EventItem> {
        val out = mutableListOf<EventItem>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val lunar = o.optBoolean("lunar", false)
            val offs = (o.optString("offsets", "0")).split(",").mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 0..MAX_OFFSET }.distinct().sorted().take(MAX_OFFSETS)
            out.add(EventItem(
                o.getString("id"), o.getString("title"), o.optString("note"), lunar,
                o.optInt("year", 2026), o.optInt("month", 1).coerceIn(1, 12), o.optInt("day", 1).coerceIn(1, if (lunar) 30 else 31),
                o.optInt("hour", 8).coerceIn(0, 23), o.optInt("minute", 0).coerceIn(0, 59),
                if (lunar) YEARLY else o.optInt("repeat", NONE).coerceIn(NONE, YEARLY),
                if (offs.isEmpty()) listOf(0) else offs, o.optBoolean("sound", true), o.optBoolean("vibrate", true), o.optBoolean("enabled", true)))
        }
        return out
    }

    fun all(c: Context): MutableList<EventItem> =
        try { parse(JSONArray(prefs(c).getString(KEY, "[]") ?: "[]")) } catch (e: Exception) { mutableListOf() }

    fun save(c: Context, list: List<EventItem>) {
        prefs(c).edit().putString(KEY, toJson(list).toString()).apply()
        EventWidget.refresh(c)          // widget "Sự kiện sắp tới" luôn khớp với danh sách mới
    }

    fun get(c: Context, id: String): EventItem? = all(c).firstOrNull { it.id == id }

    fun upsert(c: Context, e: EventItem) {
        val l = all(c); val i = l.indexOfFirst { it.id == e.id }
        if (i >= 0) l[i] = e else l.add(e)
        save(c, l)
    }

    fun delete(c: Context, id: String) { save(c, all(c).filter { it.id != id }) }

    fun hasData(c: Context): Boolean = all(c).isNotEmpty()

    fun backup(c: Context): JSONArray = toJson(all(c))
    fun replace(c: Context, list: List<EventItem>) = save(c, list)

    // ================================================================ tính thời điểm diễn ra / thời điểm nhắc

    private fun at(y: Int, m: Int, d: Int, h: Int, mi: Int): Long {
        val c = Calendar.getInstance(); c.clear(); c.set(y, m - 1, d, h, mi, 0); return c.timeInMillis
    }

    /** Lần diễn ra thứ n (n >= 0) của sự kiện dương lịch. */
    private fun solarOccurrence(e: EventItem, n: Int): Long = when (e.repeat) {
        DAILY -> at(e.year, e.month, e.day + n, e.hour, e.minute)
        WEEKLY -> at(e.year, e.month, e.day + 7 * n, e.hour, e.minute)
        MONTHLY -> {
            val total = (e.month - 1) + n
            val y = e.year + total / 12; val m = total % 12 + 1
            at(y, m, minOf(e.day, Dates.daysIn(y, m - 1)), e.hour, e.minute)
        }
        YEARLY -> { val y = e.year + n; at(y, e.month, minOf(e.day, Dates.daysIn(y, e.month - 1)), e.hour, e.minute) }
        else -> at(e.year, e.month, e.day, e.hour, e.minute)
    }

    /** Ước lượng chỉ số lần diễn ra gần t để vòng lặp tìm chỉ cần vài bước. */
    private fun estimate(e: EventItem, t: Long): Int {
        val start = solarOccurrence(e, 0)
        if (t <= start) return 0
        val day = 86_400_000L
        val c = Calendar.getInstance(); c.timeInMillis = t
        val est = when (e.repeat) {
            DAILY -> ((t - start) / day).toInt()
            WEEKLY -> ((t - start) / (7 * day)).toInt()
            MONTHLY -> (c.get(Calendar.YEAR) - e.year) * 12 + (c.get(Calendar.MONTH) + 1 - e.month)
            YEARLY -> c.get(Calendar.YEAR) - e.year
            else -> 0
        }
        return (est - 2).coerceAtLeast(0)
    }

    /** Lần diễn ra đầu tiên có thời điểm >= t (inclusive) hoặc > t; null nếu sự kiện không lặp và đã qua hẳn. */
    private fun firstFrom(e: EventItem, t: Long, inclusive: Boolean): Long? {
        fun ok(x: Long) = if (inclusive) x >= t else x > t
        if (e.lunar) {
            val y = Calendar.getInstance().also { it.timeInMillis = t }.get(Calendar.YEAR)
            var best: Long? = null
            for (ly in (y - 1)..(y + 1)) {
                val s = LunarCalendar.toSolar(e.day, e.month, ly) ?: continue
                val x = at(s[2], s[1], s[0], e.hour, e.minute)
                if (ok(x) && (best == null || x < best)) best = x
            }
            return best
        }
        if (e.repeat == NONE) { val x = solarOccurrence(e, 0); return if (ok(x)) x else null }
        var n = estimate(e, t)
        var guard = 0
        while (guard++ < 5000) { val x = solarOccurrence(e, n); if (ok(x)) return x; n++ }
        return null
    }

    /** Ngày giờ diễn ra đầu tiên của sự kiện dương lịch (để hiện ngày của sự kiện một lần đã qua). */
    fun firstOccurrence(e: EventItem): Long = solarOccurrence(e, 0)

    /** Lần diễn ra kế tiếp tính từ now (kể cả đúng lúc now); null nếu đã qua hẳn. */
    fun nextOccurrence(e: EventItem, now: Long): Long? = firstFrom(e, now, true)

    /** Thời điểm phát thông báo kế tiếp (sau [after]) của một mốc nhắc [offset] phút trước giờ. */
    fun nextFire(e: EventItem, offset: Int, after: Long): Long? {
        val shift = offset * 60_000L
        val occ = firstFrom(e, after + shift, false) ?: return null
        return occ - shift
    }

    /** Tất cả mốc nhắc còn lại, sắp theo thời gian: (số phút trước giờ, thời điểm phát). */
    fun nextFires(e: EventItem, after: Long): List<Pair<Int, Long>> =
        e.offsets.mapNotNull { o -> nextFire(e, o, after)?.let { Pair(o, it) } }.sortedBy { it.second }

    // ================================================================ chữ hiển thị

    fun offsetLabel(m: Int): String = when {
        m <= 0 -> "Đúng giờ"
        m % 1440 == 0 -> "${m / 1440} ngày"
        m % 60 == 0 -> "${m / 60} giờ"
        m > 60 -> "${m / 60} giờ ${m % 60} phút"
        else -> "$m phút"
    }

    /** "Đúng giờ, trước 15 phút, trước 1 ngày" */
    fun offsetsSummary(list: List<Int>): String =
        list.sorted().joinToString(", ") { if (it <= 0) "Đúng giờ" else "trước " + offsetLabel(it) }

    fun repeatLabel(e: EventItem): String = if (e.lunar) "Hằng năm (âm lịch)" else when (e.repeat) {
        DAILY -> "Hằng ngày"; WEEKLY -> "Hằng tuần"; MONTHLY -> "Hằng tháng"; YEARLY -> "Hằng năm"; else -> "Một lần"
    }

    /** "Còn 4 ngày nữa", "Ngày mai", "Còn 3 giờ nữa", "Còn 25 phút nữa", "Đang diễn ra" (trong phút đầu), "Đã qua". */
    fun countdown(now: Long, occ: Long?): String {
        if (occ == null) return "Đã qua"
        val diff = occ - now
        if (diff < 0) return "Đã qua"
        val days = Math.round((Dates.startOfDay(occ) - Dates.startOfDay(now)) / 86_400_000.0).toInt()
        return when {
            days >= 2 -> "Còn $days ngày nữa"
            days == 1 -> "Ngày mai"
            diff < 60_000L -> "Ngay bây giờ"
            diff < 3_600_000L -> "Còn ${diff / 60_000L} phút nữa"
            else -> "Còn ${diff / 3_600_000L} giờ nữa"
        }
    }

    /** "30/12/2026 (22/11 ÂL)" */
    fun dateWithLunar(ts: Long): String {
        val c = Calendar.getInstance(); c.timeInMillis = ts
        val d = c.get(Calendar.DAY_OF_MONTH); val m = c.get(Calendar.MONTH) + 1; val y = c.get(Calendar.YEAR)
        return "${Dates.two(d)}/${Dates.two(m)}/$y (${LunarCalendar.toLunar(d, m, y).label()})"
    }
}
