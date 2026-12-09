package vn.thuchipro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Một "mục nhập nhanh", ví dụ: Đi chợ (CHI, mục tiêu 2.000.000 đ/tháng).
 * type = "THU" hoặc "CHI". goal = mục tiêu mỗi tháng, 0 nghĩa là không đặt mục tiêu.
 */
data class Shortcut(val id: String, val name: String, val type: String, val goal: Long)

object ShortcutStore {
    private const val PREF = "thuchi_shortcuts"
    private const val KEY = "list"
    private const val PENDING = "pending"

    fun all(c: Context): List<Shortcut> {
        val raw = c.getSharedPreferences(PREF, 0).getString(KEY, "[]") ?: "[]"
        return try { parse(JSONArray(raw)) } catch (e: Exception) { emptyList() }
    }

    fun find(c: Context, id: String): Shortcut? = all(c).firstOrNull { it.id == id }

    fun save(c: Context, list: List<Shortcut>) {
        c.getSharedPreferences(PREF, 0).edit().putString(KEY, toJson(list).toString()).apply()
        QuickWidget.refresh(c)
    }

    fun upsert(c: Context, s: Shortcut) {
        val list = all(c).toMutableList()
        val i = list.indexOfFirst { it.id == s.id }
        if (i >= 0) list[i] = s else list.add(s)
        save(c, list)
    }

    fun remove(c: Context, id: String) = save(c, all(c).filter { it.id != id })

    fun toJson(list: List<Shortcut>): JSONArray {
        val a = JSONArray()
        list.forEach { s -> a.put(JSONObject().put("id", s.id).put("name", s.name).put("type", s.type).put("goal", s.goal)) }
        return a
    }

    fun toJson(c: Context): JSONArray = toJson(all(c))

    /** Đọc danh sách từ JSON; ném lỗi nếu tệp sai định dạng (để khôi phục không bị hỏng dở dang). */
    fun parse(a: JSONArray): List<Shortcut> {
        val out = mutableListOf<Shortcut>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(Shortcut(o.getString("id"), o.getString("name"), o.getString("type"), o.optLong("goal")))
        }
        return out
    }

    /**
     * Số tiền đã thu / chi trong THÁNG HIỆN TẠI của mục này (so khớp tên mục với tên nguồn / mục đích đã ghi).
     * Truyền sẵn danh sách giao dịch để màn hình có nhiều mục chỉ phải đọc dữ liệu một lần.
     */
    fun spent(entries: List<Entry>, s: Shortcut): Long {
        val now = Calendar.getInstance()
        val from = Dates.monthStart(now.get(Calendar.YEAR), now.get(Calendar.MONTH))
        val to = Dates.monthStart(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)
        val name = s.name.trim()
        return entries.filter { it.type == s.type && it.time >= from && it.time < to && it.category.trim().equals(name, ignoreCase = true) }
            .sumOf { it.amount }
    }

    /** Dòng mô tả tiến độ dùng trong app. */
    fun progressText(s: Shortcut, spent: Long): String {
        val verb = if (s.type == "THU") "Đã thu" else "Đã chi"
        return if (s.goal > 0) "$verb ${Store.money(spent)} / ${Store.money(s.goal)} · ${Fmt.percent(spent, s.goal)}"
        else "$verb tháng này: ${Store.money(spent)}"
    }

    /** Bản ngắn gọn cho widget nhỏ: "350k / 2tr · 17%". */
    fun shortText(s: Shortcut, spent: Long): String =
        if (s.goal > 0) "${Fmt.compact(spent)} / ${Fmt.compact(s.goal)} · ${spent * 100 / s.goal}%"
        else (if (s.type == "THU") "Đã thu " else "Đã chi ") + Fmt.compact(spent) + " tháng này"

    /** Màu cảnh báo theo tiến độ: chi gần hoặc vượt mục tiêu thì cam / đỏ, thu đạt mục tiêu thì xanh. */
    fun progressColor(s: Shortcut, spent: Long): Int {
        if (s.goal <= 0) return Pal.muted
        val pct = spent * 100 / s.goal
        return if (s.type == "THU") { if (pct >= 100) Pal.green else Pal.muted }
        else when { pct > 100 -> Pal.red; pct >= 80 -> Pal.orange; else -> Pal.green }
    }

    // ---- Gắn widget màn hình chính với mục nhập nhanh ----

    /** Mục đang chờ gắn vào widget sắp được ghim. */
    fun setPending(c: Context, id: String?) {
        val e = c.getSharedPreferences(PREF, 0).edit()
        if (id == null) e.remove(PENDING) else e.putString(PENDING, id)
        e.apply()
    }

    fun takePending(c: Context): String? {
        val p = c.getSharedPreferences(PREF, 0)
        val id = p.getString(PENDING, null)
        if (id != null) p.edit().remove(PENDING).apply()
        return id
    }

    fun bindWidget(c: Context, widgetId: Int, shortcutId: String) {
        c.getSharedPreferences(PREF, 0).edit().putString("w_$widgetId", shortcutId).apply()
    }

    fun widgetShortcut(c: Context, widgetId: Int): String? = c.getSharedPreferences(PREF, 0).getString("w_$widgetId", null)

    fun unbindWidget(c: Context, widgetId: Int) {
        c.getSharedPreferences(PREF, 0).edit().remove("w_$widgetId").apply()
    }
}
