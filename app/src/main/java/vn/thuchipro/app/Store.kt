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
        QuickWidget.refresh(c)
    }
    fun add(c: Context, type: String, amount: Long, category: String, note: String) {
        val list = all(c); list.add(0, Entry(UUID.randomUUID().toString(),type,amount,category,note,System.currentTimeMillis())); save(c,list)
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
     *  - bản cũ: một mảng JSON các giao dịch;
     *  - bản mới: {"entries": [...], "shortcuts": [...]} (có thêm các mục nhập nhanh).
     * Đọc và kiểm tra xong toàn bộ rồi mới ghi, nên tệp hỏng sẽ không làm mất dữ liệu đang có.
     */
    fun replace(c: Context, json: String) {
        val t = json.trim()
        if (t.startsWith("[")) {
            save(c, parseEntries(JSONArray(t)))
        } else {
            val o = JSONObject(t)
            val entries = parseEntries(o.getJSONArray("entries"))
            val shortcuts = if (o.has("shortcuts")) ShortcutStore.parse(o.getJSONArray("shortcuts")) else null
            save(c, entries)
            if (shortcuts != null) ShortcutStore.save(c, shortcuts)
        }
    }

    fun export(c: Context): String {
        val o = JSONObject()
        o.put("version", 2)
        o.put("entries", entriesJson(all(c)))
        o.put("shortcuts", ShortcutStore.toJson(c))
        return o.toString(2)
    }
}
