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
    /** Thêm nhiều giao dịch một lúc (với thời gian riêng của từng khoản), chỉ lưu và cập nhật widget một lần. */
    fun addMany(c: Context, added: List<Entry>) { if (added.isEmpty()) return; save(c, all(c) + added) }
    /** Sửa số tiền, mục đích và ghi chú của một khoản; giữ nguyên loại thu/chi, thời gian và mã. */
    fun update(c: Context, id: String, amount: Long, category: String, note: String) {
        val l = all(c); val i = l.indexOfFirst { it.id == id }
        if (i < 0) return
        l[i] = l[i].copy(amount = amount, category = category, note = note); save(c, l)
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
     *  - mảng JSON các giao dịch (định dạng của các bản cũ, và bản hiện tại khi chưa có dữ liệu tính lương);
     *  - {"entries": [...], "workers": [...], "sheets": [...]}: giao dịch kèm danh sách người và bảng lương.
     *    Tệp không có "workers" thì giữ nguyên dữ liệu tính lương hiện có; phần mục nhập nhanh của bản cũ được bỏ qua.
     * Đọc và kiểm tra xong toàn bộ rồi mới ghi, nên tệp hỏng sẽ không làm mất dữ liệu đang có.
     */
    fun replace(c: Context, json: String) {
        val t = json.trim()
        if (t.startsWith("[")) { save(c, parseEntries(JSONArray(t))); return }
        val o = JSONObject(t)
        val entries = parseEntries(o.getJSONArray("entries"))
        val pay = if (o.has("workers")) Payroll.parseBackup(o.getJSONArray("workers"), if (o.has("sheets")) o.getJSONArray("sheets") else null) else null
        val events = if (o.has("events")) Events.parse(o.getJSONArray("events")) else null
        val recurring = if (o.has("recurring")) Recurring.parse(o.getJSONArray("recurring")) else null
        val debts = if (o.has("debts")) Debts.parse(o.getJSONArray("debts")) else null
        val bank = if (o.has("bank")) BankAuto.parseBackup(o.getJSONObject("bank")) else null
        val groups = if (o.has("catGroups")) CategoryGroups.parseBackup(o.getJSONObject("catGroups")) else null
        val voice = if (o.has("voice")) BankVoice.parseBackup(o.getJSONObject("voice")) else null
        save(c, entries)
        if (pay != null) Payroll.replace(c, pay.first, pay.second)
        if (events != null) Events.replace(c, events)
        if (recurring != null) Recurring.replace(c, recurring)
        if (debts != null) Debts.replace(c, debts)       // đặt sau sự kiện: đồng bộ lại lời nhắc hạn trả nợ
        if (bank != null) BankAuto.restore(c, bank)
        if (groups != null) CategoryGroups.restore(c, groups)
        if (voice != null) BankVoice.restore(c, voice)
    }

    /**
     * Tệp sao lưu: mảng giao dịch như cũ; nếu có thêm dữ liệu khác thì dạng
     * {"entries", "workers", "sheets", "events", "recurring", "debts", "bank", "catGroups", "voice"} (chỉ có khóa của phần nào đang có dữ liệu).
     */
    fun export(c: Context): String {
        val pay = Payroll.hasData(c); val ev = Events.hasData(c); val rec = Recurring.hasData(c); val debt = Debts.hasData(c); val bank = BankAuto.hasData(c); val cg = CategoryGroups.hasData(c); val vo = BankVoice.hasData(c)
        if (!pay && !ev && !rec && !debt && !bank && !cg && !vo) return entriesJson(all(c)).toString(2)
        val o = JSONObject().put("app", "ThuChi").put("version", 7).put("entries", entriesJson(all(c)))
        if (pay) o.put("workers", Payroll.workersBackup(c)).put("sheets", Payroll.sheetsBackup(c))
        if (ev) o.put("events", Events.backup(c))
        if (rec) o.put("recurring", Recurring.backup(c))
        if (debt) o.put("debts", Debts.backup(c))
        if (bank) o.put("bank", BankAuto.backup(c))
        if (cg) o.put("catGroups", CategoryGroups.backup(c))
        if (vo) o.put("voice", BankVoice.backup(c))
        return o.toString(2)
    }
}
