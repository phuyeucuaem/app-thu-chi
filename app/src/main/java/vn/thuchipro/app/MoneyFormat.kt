package vn.thuchipro.app

/**
 * Chèn dấu chấm ngăn cách hàng nghìn khi gõ: "1000000" -> "1.000.000" (giống cách app hiển thị tiền).
 * Trả về cặp (chuỗi đã định dạng, vị trí con trỏ mới) để con trỏ không nhảy lung tung khi sửa giữa chuỗi.
 */
fun formatMoney(raw: String, cursor: Int): Pair<String, Int> {
    val digits = raw.filter { it in '0'..'9' }.trimStart('0')
    val formatted = digits.reversed().chunked(3).joinToString(".").reversed()
    val c = cursor.coerceIn(0, raw.length)
    val digitsBefore = minOf(raw.substring(0, c).count { it in '0'..'9' }, digits.length)
    var pos = 0
    var seen = 0
    while (pos < formatted.length && seen < digitsBefore) {
        if (formatted[pos] in '0'..'9') seen++
        pos++
    }
    return formatted to pos
}

/** Đọc lại số tiền từ chuỗi có dấu chấm ("1.000.000" -> 1000000); null nếu rỗng hoặc không hợp lệ. */
fun parseMoney(text: String): Long? = text.replace(".", "").trim().toLongOrNull()
