package vn.thuchipro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

data class Entry(val id: String, val type: String, val amount: Long, val category: String, val note: String, val time: Long)

object Store {
    private const val PREF = "thuchi_data"
    private const val KEY = "entries"
    fun all(c: Context): MutableList<Entry> {
        val raw = c.getSharedPreferences(PREF, 0).getString(KEY, "[]") ?: "[]"
        val a = JSONArray(raw); val out = mutableListOf<Entry>()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); out.add(Entry(o.optString("id"), o.optString("type"), o.optLong("amount"), o.optString("category"), o.optString("note"), o.optLong("time"))) }
        return out.sortedByDescending { it.time }.toMutableList()
    }
    fun save(c: Context, entries: List<Entry>) {
        c.getSharedPreferences(PREF,0).edit().putString(KEY, entriesJson(entries).toString()).apply()
        ThuChiWidget.refresh(c)
    }
    fun add(c: Context, type: String, amount: Long, category: String, note: String) {
        val list = all(c); list.add(0, Entry(UUID.randomUUID().toString(),type,amount,category,note,System.currentTimeMillis())); save(c,list)
        if (type == "CHI") Reminder.clearNotification(c)   // đã ghi chi hôm nay: gỡ thông báo nhắc đang treo
    }
    fun delete(c: Context, id: String) { val l = all(c); l.removeAll { it.id == id }; save(c, l) }
    fun money(v: Long): String = NumberFormat.getNumberInstance(Locale("vi","VN")).format(v) + " đ"
    fun balance(c: Context): Long = all(c).sumOf { if (it.type == "THU") it.amount else -it.amount }
    fun total(c: Context, type: String): Long = all(c).filter { it.type == type }.sumOf { it.amount }

    private fun entriesJson(entries: List<Entry>): JSONArray {
        val a = JSONArray()
        entries.forEach { e -> a.put(JSONObject().put("id",e.id).put("type",e.type).put("amount",e.amount).put("category",e.category).put("note",e.note).put("time",e.time)) }
        return a
    }

    private fun parseEntries(a: JSONArray): List<Entry> {
        val list = mutableListOf<Entry>()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); list.add(Entry(o.getString("id"),o.getString("type"),o.getLong("amount"),o.getString("category"),o.optString("note"),o.getLong("time"))) }
        return list
    }

    /**
     * Khôi phục từ tệp sao lưu. Hiểu cả hai định dạng:
     *  - mảng JSON các giao dịch (định dạng hiện tại và của các bản cũ);
     *  - {"entries": [...], ...} (tệp sao lưu của bản có "mục nhập nhanh"; phần mục nhập nhanh được bỏ qua).
     * Đọc và kiểm tra xong toàn bộ rồi mới ghi, nên tệp hỏng sẽ không làm mất dữ liệu đang có.
     */
    fun replace(c: Context, json: String) {
        val t = json.trim()
        val entries = if (t.startsWith("[")) parseEntries(JSONArray(t)) else parseEntries(JSONObject(t).getJSONArray("entries"))
        save(c, entries)
    }

    fun export(c: Context): String = entriesJson(all(c)).toString(2)
}
