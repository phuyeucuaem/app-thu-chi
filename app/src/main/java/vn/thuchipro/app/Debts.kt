package vn.thuchipro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

/** Một lần trả nợ (trả một phần hoặc trả hết). */
data class Payment(val id: String, val time: Long, val amount: Long, val note: String)

/**
 * Một khoản nợ trong sổ nợ.
 *  - [lend] = true: mình cho người ta vay (họ nợ mình); false: mình đi vay (mình nợ họ).
 *  - [amount]: số tiền gốc; [date]: ngày vay; [due]: hạn trả (0 = không đặt hạn).
 *  - [remind]: bật thì đến hạn app báo bằng chuông qua mục Sự kiện & Nhắc nhở.
 */
data class DebtItem(
    val id: String, val person: String, val lend: Boolean, val amount: Long, val date: Long, val due: Long,
    val note: String, val remind: Boolean, val payments: List<Payment>
)

object Debts {
    private const val PREF = "thuchi_debts"
    private const val KEY = "list"
    private const val DAY = 86_400_000L
    /** Sự kiện nhắc hạn trả của khoản nợ có mã này: "no-<mã nợ>". */
    fun eventId(d: DebtItem) = "no-" + d.id

    fun newId(): String = UUID.randomUUID().toString()

    // ================================================================ lưu trữ

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    private fun toJson(d: DebtItem): JSONObject {
        val p = JSONArray()
        d.payments.forEach { p.put(JSONObject().put("id", it.id).put("time", it.time).put("amount", it.amount).put("note", it.note)) }
        return JSONObject().put("id", d.id).put("person", d.person).put("lend", d.lend).put("amount", d.amount).put("date", d.date)
            .put("due", d.due).put("note", d.note).put("remind", d.remind).put("payments", p)
    }

    fun toJson(list: List<DebtItem>): JSONArray { val a = JSONArray(); list.forEach { a.put(toJson(it)) }; return a }

    fun parse(a: JSONArray): MutableList<DebtItem> {
        val out = mutableListOf<DebtItem>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val ps = mutableListOf<Payment>()
            val pa = o.optJSONArray("payments")
            if (pa != null) for (j in 0 until pa.length()) {
                val p = pa.getJSONObject(j)
                ps.add(Payment(p.optString("id", UUID.randomUUID().toString()), p.optLong("time"), p.optLong("amount").coerceAtLeast(0), p.optString("note")))
            }
            out.add(DebtItem(o.getString("id"), o.optString("person"), o.optBoolean("lend", true), o.optLong("amount").coerceAtLeast(0),
                o.optLong("date"), o.optLong("due", 0L), o.optString("note"), o.optBoolean("remind", true), ps))
        }
        return out
    }

    fun all(c: Context): MutableList<DebtItem> =
        try { parse(JSONArray(prefs(c).getString(KEY, "[]") ?: "[]")) } catch (e: Exception) { mutableListOf() }

    fun save(c: Context, list: List<DebtItem>) { prefs(c).edit().putString(KEY, toJson(list).toString()).apply() }
    fun get(c: Context, id: String): DebtItem? = all(c).firstOrNull { it.id == id }
    fun hasData(c: Context): Boolean = all(c).isNotEmpty()
    fun backup(c: Context): JSONArray = toJson(all(c))

    /** Thêm hoặc sửa một khoản nợ rồi cập nhật lời nhắc hạn trả. */
    fun upsert(c: Context, d: DebtItem) {
        val l = all(c); val i = l.indexOfFirst { it.id == d.id }
        if (i >= 0) l[i] = d else l.add(d)
        save(c, l); syncEvent(c, d)
    }

    fun delete(c: Context, id: String) {
        val d = get(c, id)
        save(c, all(c).filter { it.id != id })
        if (d != null) removeEvent(c, d)
    }

    fun addPayment(c: Context, id: String, p: Payment) { get(c, id)?.let { upsert(c, it.copy(payments = it.payments + p)) } }
    fun removePayment(c: Context, id: String, paymentId: String) { get(c, id)?.let { upsert(c, it.copy(payments = it.payments.filter { p -> p.id != paymentId })) } }

    /** Khôi phục từ sao lưu: thay toàn bộ sổ nợ rồi đồng bộ lại các lời nhắc. */
    fun replace(c: Context, list: List<DebtItem>) { save(c, list); syncAll(c) }

    // ================================================================ tính toán

    fun paid(d: DebtItem): Long = d.payments.sumOf { it.amount }
    fun remaining(d: DebtItem): Long = (d.amount - paid(d)).coerceAtLeast(0)
    fun isDone(d: DebtItem): Boolean = remaining(d) <= 0

    /** Tổng còn lại của các khoản chưa trả xong: [lend] = true là tiền người ta nợ mình, false là tiền mình nợ người ta. */
    fun totalRemaining(list: List<DebtItem>, lend: Boolean): Long = list.filter { it.lend == lend }.sumOf { remaining(it) }
    fun countOpen(list: List<DebtItem>, lend: Boolean): Int = list.count { it.lend == lend && !isDone(it) }

    /** Chữ + mức cảnh báo của hạn trả: 0 bình thường, 1 sắp tới hạn (trong 3 ngày), 2 quá hạn, 3 đã xong. */
    fun dueInfo(d: DebtItem, now: Long): Pair<String, Int> {
        if (isDone(d)) return Pair("Đã trả xong", 3)
        if (d.due <= 0) return Pair("Không đặt hạn", 0)
        val days = Math.round((Dates.startOfDay(d.due) - Dates.startOfDay(now)) / DAY.toDouble()).toInt()
        return when {
            days < 0 -> Pair("Quá hạn ${-days} ngày", 2)
            days == 0 -> Pair("Hạn là hôm nay", 1)
            days == 1 -> Pair("Hạn là ngày mai", 1)
            days <= 3 -> Pair("Còn $days ngày", 1)
            else -> Pair("Còn $days ngày", 0)
        }
    }

    /** Khoản cần chú ý trước: quá hạn / sắp hạn lên đầu (hạn gần nhất trước), rồi các khoản chưa đặt hạn (mới nhất trước), cuối cùng khoản đã xong. */
    fun sorted(list: List<DebtItem>): List<DebtItem> =
        list.sortedWith(compareBy<DebtItem>({ isDone(it) }, { if (it.due > 0) 0 else 1 }, { if (it.due > 0) it.due else -it.date }))

    // ================================================================ lời nhắc hạn trả (dùng lại mục Sự kiện & Nhắc nhở)

    private fun eventOf(d: DebtItem): EventItem {
        val c = Calendar.getInstance(); c.timeInMillis = d.due
        val title = (if (d.lend) "Thu nợ: " else "Trả nợ: ") + d.person
        val note = "Còn lại " + Store.money(remaining(d)) + (if (d.note.isBlank()) "" else " · " + d.note)
        return EventItem(eventId(d), title, note, false, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            Recurring.HOUR, 0, Events.NONE, listOf(0, 1440), true, true, true)
    }

    private fun removeEvent(c: Context, d: DebtItem) {
        if (Events.get(c, eventId(d)) == null) return
        try { EventAlarms.cancel(c, eventId(d)) } catch (e: Exception) { }
        Events.delete(c, eventId(d))
    }

    /** Có hạn, bật nhắc và chưa trả xong thì có sự kiện nhắc; ngược lại bỏ sự kiện nhắc (nếu có). */
    fun syncEvent(c: Context, d: DebtItem) {
        if (d.remind && d.due > 0 && !isDone(d)) {
            val e = eventOf(d)
            Events.upsert(c, e)
            try { EventAlarms.schedule(c, e) } catch (ex: Exception) { }
        } else removeEvent(c, d)
    }

    fun syncAll(c: Context) {
        val list = all(c)
        list.forEach { syncEvent(c, it) }
        // Sự kiện nhắc của khoản nợ đã không còn trong sổ (ví dụ khôi phục từ tệp khác): gỡ đi
        val keep = list.map { eventId(it) }.toSet()
        Events.all(c).filter { it.id.startsWith("no-") && it.id !in keep }.forEach {
            try { EventAlarms.cancel(c, it.id) } catch (e: Exception) { }
            Events.delete(c, it.id)
        }
    }
}
