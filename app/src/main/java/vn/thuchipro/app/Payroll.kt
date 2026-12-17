package vn.thuchipro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToLong

/** Một người được tính lương. mode: 0 theo ngày công, 1 theo giờ, 2 lương cố định theo tháng. */
data class Worker(val id: String, val name: String, val mode: Int, val rate: Long, val stdDays: Double, val otMult: Double)

/**
 * Bảng công và các khoản cộng trừ của một người trong một tháng (month = năm*100 + tháng, ví dụ 202612).
 * qty: số ngày công (mode 0), số giờ làm (mode 1) hoặc ngày công thực tế (mode 2).
 * paidTime > 0 nghĩa là đã ghi khoản chi lương vào sổ (paidAmount là số tiền đã ghi).
 */
data class Sheet(
    val workerId: String, val month: Int, val qty: Double, val otHours: Double,
    val bonus: Long, val deduct: Long, val advance: Long, val paidAmount: Long, val paidTime: Long
) {
    val paid: Boolean get() = paidTime > 0L
}

/** Kết quả tính lương của một người trong một tháng. */
class Pay(val base: Long, val ot: Long, val bonus: Long, val deduct: Long, val advance: Long) {
    val net: Long get() = base + ot + bonus - deduct - advance
}

/** Đọc số thập phân người dùng gõ (chấp nhận cả "1,5" và "1.5"); null nếu không hợp lệ hoặc âm. */
fun parseNum(text: String): Double? {
    val t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    val d = t.toDoubleOrNull() ?: return null
    return if (d.isNaN() || d.isInfinite() || d < 0.0) null else d
}

/** Hiện số kiểu Việt, tối đa 2 chữ số thập phân: 24 -> "24", 24.5 -> "24,5", 1.25 -> "1,25". */
fun fmtNum(d: Double): String {
    val r = (d * 100).roundToLong()
    val whole = r / 100
    val frac = (r % 100).toInt()
    return when {
        frac == 0 -> whole.toString()
        frac % 10 == 0 -> "$whole,${frac / 10}"
        else -> "$whole,${frac.toString().padStart(2, '0')}"
    }
}

/** Số tiền có dấu chấm hàng nghìn để điền sẵn vào ô nhập; 0 cho chuỗi rỗng. */
fun dottedMoney(v: Long): String = if (v <= 0L) "" else formatMoney(v.toString(), 0).first

object Payroll {
    const val DAY = 0
    const val HOUR = 1
    const val MONTH = 2
    private const val PREF = "thuchi_payroll"

    fun monthKey(year: Int, month0: Int): Int = year * 100 + month0 + 1

    // ---------------------------------------------------------------- tính toán (hàm thuần)

    private fun std(w: Worker): Double = if (w.stdDays > 0.0) w.stdDays else 26.0

    /** Đơn giá một giờ làm thường, dùng để tính tăng ca. */
    fun hourly(w: Worker): Double = when (w.mode) {
        HOUR -> w.rate.toDouble()
        MONTH -> w.rate / std(w) / 8.0
        else -> w.rate / 8.0
    }

    fun calc(w: Worker, s: Sheet): Pay {
        val base = if (w.mode == MONTH) w.rate * s.qty / std(w) else w.rate * s.qty
        val ot = hourly(w) * s.otHours * w.otMult
        return Pay(base.roundToLong(), ot.roundToLong(), s.bonus, s.deduct, s.advance)
    }

    /** Giá trị công điền sẵn khi mở bảng lương mới: lương tháng cố định mặc định đủ công. */
    fun defaultQty(w: Worker): Double = if (w.mode == MONTH) std(w) else 0.0

    /** Số tiền thực trả: không âm (nếu đã ứng vượt thì trả 0). */
    fun payable(net: Long): Long = if (net > 0L) net else 0L

    /** Số tiền tính vào tổng của tháng: đã ghi chi thì lấy đúng số đã ghi. */
    fun amountOf(p: Pay, s: Sheet): Long = if (s.paid) s.paidAmount else payable(p.net)

    // ---------------------------------------------------------------- lưu trữ

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    private fun workerJson(w: Worker): JSONObject =
        JSONObject().put("id", w.id).put("name", w.name).put("mode", w.mode).put("rate", w.rate).put("std", w.stdDays).put("ot", w.otMult)

    private fun sheetJson(s: Sheet): JSONObject =
        JSONObject().put("worker", s.workerId).put("month", s.month).put("qty", s.qty).put("otHours", s.otHours)
            .put("bonus", s.bonus).put("deduct", s.deduct).put("advance", s.advance).put("paidAmount", s.paidAmount).put("paidTime", s.paidTime)

    private fun workersJson(list: List<Worker>): JSONArray { val a = JSONArray(); list.forEach { a.put(workerJson(it)) }; return a }
    private fun sheetsJson(list: List<Sheet>): JSONArray { val a = JSONArray(); list.forEach { a.put(sheetJson(it)) }; return a }

    fun parseWorkers(a: JSONArray): MutableList<Worker> {
        val out = mutableListOf<Worker>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val mode = o.optInt("mode", DAY).coerceIn(DAY, MONTH)
            out.add(Worker(o.getString("id"), o.getString("name"), mode, o.optLong("rate"), o.optDouble("std", 26.0), o.optDouble("ot", 1.5)))
        }
        return out
    }

    fun parseSheets(a: JSONArray): MutableList<Sheet> {
        val out = mutableListOf<Sheet>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(Sheet(o.getString("worker"), o.optInt("month", 0), o.optDouble("qty", 0.0), o.optDouble("otHours", 0.0),
                o.optLong("bonus"), o.optLong("deduct"), o.optLong("advance"), o.optLong("paidAmount"), o.optLong("paidTime")))
        }
        return out
    }

    fun workers(c: Context): MutableList<Worker> = parseWorkers(JSONArray(prefs(c).getString("workers", "[]") ?: "[]"))
    fun sheets(c: Context): MutableList<Sheet> = parseSheets(JSONArray(prefs(c).getString("sheets", "[]") ?: "[]"))

    private fun write(c: Context, w: List<Worker>, s: List<Sheet>) {
        prefs(c).edit().putString("workers", workersJson(w).toString()).putString("sheets", sheetsJson(s).toString()).apply()
    }

    fun hasData(c: Context): Boolean = workers(c).isNotEmpty()

    fun newId(): String = UUID.randomUUID().toString()

    /** Thêm người mới hoặc cập nhật người đã có (cùng id). */
    fun upsertWorker(c: Context, w: Worker) {
        val list = workers(c)
        val i = list.indexOfFirst { it.id == w.id }
        if (i >= 0) list[i] = w else list.add(w)
        write(c, list, sheets(c))
    }

    /** Xóa người và toàn bộ bảng lương của người đó (các khoản chi đã ghi vào sổ thì giữ nguyên). */
    fun deleteWorker(c: Context, id: String) {
        write(c, workers(c).filter { it.id != id }, sheets(c).filter { it.workerId != id })
    }

    fun sheet(c: Context, workerId: String, month: Int): Sheet? = sheets(c).firstOrNull { it.workerId == workerId && it.month == month }

    fun upsertSheet(c: Context, s: Sheet) {
        val list = sheets(c)
        val i = list.indexOfFirst { it.workerId == s.workerId && it.month == s.month }
        if (i >= 0) list[i] = s else list.add(s)
        write(c, workers(c), list)
    }

    // ---------------------------------------------------------------- sao lưu / khôi phục (đi kèm tệp sao lưu giao dịch)

    fun workersBackup(c: Context): JSONArray = workersJson(workers(c))
    fun sheetsBackup(c: Context): JSONArray = sheetsJson(sheets(c))

    /** Đọc và kiểm tra xong toàn bộ trước khi ghi: tệp hỏng không làm mất dữ liệu đang có. */
    fun parseBackup(workers: JSONArray, sheets: JSONArray?): Pair<List<Worker>, List<Sheet>> {
        val w = parseWorkers(workers)
        val s = if (sheets == null) mutableListOf() else parseSheets(sheets)
        val ids = w.map { it.id }.toSet()
        return Pair(w, s.filter { it.workerId in ids })
    }

    fun replace(c: Context, w: List<Worker>, s: List<Sheet>) = write(c, w, s)
}
