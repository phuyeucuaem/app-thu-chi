package vn.thuchipro.app

import java.util.Calendar

/** Các hàm ngày tháng dùng cho Lịch và Báo cáo. Tháng đánh số từ 0 (như Calendar): 0 = tháng 1. */
object Dates {
    private val WEEKDAYS = arrayOf("", "Chủ nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")

    fun two(n: Int): String = n.toString().padStart(2, '0')

    fun startOfDay(ts: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Khóa ngày dạng số 20261209 để so sánh hai thời điểm có cùng ngày hay không. */
    fun dayKey(ts: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** 0h00 ngày 1 của tháng; month = 12 tự nhảy sang tháng 1 năm sau. */
    fun monthStart(year: Int, month: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(year, month, 1, 0, 0, 0)
        return c.timeInMillis
    }

    fun yearStart(year: Int): Long = monthStart(year, 0)

    /** 0h00 của ngày (year, month, day). */
    fun dayStart(year: Int, month: Int, day: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(year, month, day, 0, 0, 0)
        return c.timeInMillis
    }

    fun daysIn(year: Int, month: Int): Int {
        val c = Calendar.getInstance()
        c.clear()
        c.set(year, month, 1)
        return c.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun monthLabel(year: Int, month: Int): String =
        "${two(month + 1)}/$year (01/${two(month + 1)} - ${two(daysIn(year, month))}/${two(month + 1)})"

    fun yearLabel(year: Int): String = "$year (01/01 - 31/12)"

    fun weekday(ts: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        return WEEKDAYS[c.get(Calendar.DAY_OF_WEEK)]
    }

    fun dayLabel(ts: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        return "${weekday(ts)}, ${two(c.get(Calendar.DAY_OF_MONTH))}/${two(c.get(Calendar.MONTH) + 1)}/${c.get(Calendar.YEAR)}"
    }

    /** "00:00 10/12/2026" */
    fun stamp(ts: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        return "${timeLabel(ts)} ${two(c.get(Calendar.DAY_OF_MONTH))}/${two(c.get(Calendar.MONTH) + 1)}/${c.get(Calendar.YEAR)}"
    }

    fun timeLabel(ts: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        return "${two(c.get(Calendar.HOUR_OF_DAY))}:${two(c.get(Calendar.MINUTE))}"
    }
}

/** Định dạng số tiền ngắn gọn cho ô lịch: 350k, 1,5tr, 2tỷ. */
object Fmt {
    private fun tenths(t: Long, unit: String): String = (if (t % 10 == 0L) "${t / 10}" else "${t / 10},${t % 10}") + unit

    fun compact(v: Long): String = when {
        v >= 1_000_000_000L -> tenths(v / 100_000_000L, "tỷ")
        v >= 1_000_000L -> tenths(v / 100_000L, "tr")
        v >= 1_000L -> tenths(v / 100L, "k")
        else -> v.toString()
    }

    /** Phần trăm một chữ số thập phân, dấu phẩy kiểu Việt: 45,5% */
    fun percent(part: Long, total: Long): String {
        if (total <= 0L) return "0%"
        val t = (part * 1000L / total).toInt()
        return if (t % 10 == 0) "${t / 10}%" else "${t / 10},${t % 10}%"
    }
}
