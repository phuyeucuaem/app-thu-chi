package vn.thuchipro.app

/**
 * Chuyển số tiền thành câu để giọng đọc tiếng Việt đọc đúng: 35000 -> "ba mươi lăm nghìn đồng".
 * Câu đọc (giống loa báo tiền):
 *   tiền ra  : "Thanh toán thành công ba mươi lăm nghìn đồng"
 *   tiền vào : "MB Bank đã nhận thành công ba mươi lăm nghìn đồng"
 * Không đọc tên người chuyển / nhận.
 */
object VietSpeech {
    private val DIGITS = arrayOf("không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín")
    private val UNITS = arrayOf("", "nghìn", "triệu", "tỷ", "nghìn tỷ", "triệu tỷ", "tỷ tỷ")

    // ------------------------------------------------------------------ số tiền
    /** Đọc một nhóm 3 chữ số; [full] = không phải nhóm đứng đầu nên hàng trăm bằng 0 vẫn đọc "không trăm". */
    private fun group(x: Int, full: Boolean): String {
        val h = x / 100; val r = x % 100
        val sb = StringBuilder()
        if (h > 0) sb.append(DIGITS[h]).append(" trăm") else if (full) sb.append("không trăm")
        if (r == 0) return sb.toString()
        if (r < 10) { if (h > 0 || full) sb.append(" lẻ"); sb.append(' ').append(DIGITS[r]) }
        else if (r < 20) { sb.append(" mười"); val u = r - 10; if (u == 5) sb.append(" lăm") else if (u > 0) sb.append(' ').append(DIGITS[u]) }
        else {
            val t = r / 10; val u = r % 10
            sb.append(' ').append(DIGITS[t]).append(" mươi")
            if (u == 1) sb.append(" mốt") else if (u == 5) sb.append(" lăm") else if (u > 0) sb.append(' ').append(DIGITS[u])
        }
        return sb.toString().trim()
    }

    /** 1250000 -> "một triệu hai trăm năm mươi nghìn". */
    fun number(n: Long): String {
        if (n == 0L) return "không"
        if (n < 0L) return "âm " + number(-n)
        val g = IntArray(UNITS.size); var x = n; var top = 0; var i = 0
        while (x > 0 && i < g.size) { g[i] = (x % 1000).toInt(); x /= 1000; if (g[i] > 0) top = i; i++ }
        val parts = ArrayList<String>()
        for (k in top downTo 0) {
            if (g[k] == 0) continue
            parts.add(group(g[k], k < top) + (if (UNITS[k].isEmpty()) "" else " " + UNITS[k]))
        }
        return parts.joinToString(" ")
    }

    fun money(n: Long): String = number(n) + " đồng"

    /** Tên ngân hàng như giọng đọc nên phát âm ("MB" đọc là "em bê", "Bank" là "banh"). Hiển thị trên màn hình dùng "MB Bank". */
    const val BRAND_SPOKEN = "Em bê banh"
    const val BRAND_SHOWN = "MB Bank"

    /** Câu đọc sau tiếng "ting ting". [brand] chỉ đổi cách viết tên ngân hàng (màn hình dùng BRAND_SHOWN, giọng đọc dùng BRAND_SPOKEN). */
    fun sentence(income: Boolean, amount: Long, brand: String = BRAND_SPOKEN): String =
        if (income) "$brand đã nhận thành công ${money(amount)}" else "Thanh toán thành công ${money(amount)}"
}
