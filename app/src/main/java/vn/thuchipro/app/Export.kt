package vn.thuchipro.app

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Kiểu ô (số thứ tự trong styles.xml do [Xlsx] viết ra). */
object XS { const val NORMAL = 0; const val HEADER = 1; const val MONEY = 2; const val DATE = 3; const val DATETIME = 4; const val BOLD = 5; const val BOLD_MONEY = 6 }

/** Một ô: chữ, số, ngày giờ hoặc công thức (kèm giá trị tính sẵn để xem được ngay cả khi chương trình đọc không tính lại). */
class Cell private constructor(val kind: Int, val text: String, val num: Double, val style: Int) {
    companion object {
        const val EMPTY = 0; const val TEXT = 1; const val NUM = 2; const val DATE = 3; const val FORMULA = 4
        fun text(s: String, style: Int = XS.NORMAL) = Cell(TEXT, s, 0.0, style)
        fun num(v: Long, style: Int = XS.MONEY) = Cell(NUM, "", v.toDouble(), style)
        fun date(ts: Long, style: Int = XS.DATETIME) = Cell(DATE, "", ts.toDouble(), style)
        fun formula(f: String, cached: Long, style: Int = XS.BOLD_MONEY) = Cell(FORMULA, f, cached.toDouble(), style)
        val empty = Cell(EMPTY, "", 0.0, XS.NORMAL)
    }
}

/** Một trang tính: hàng đầu là tiêu đề cột (được cố định khi cuộn). [widths] là độ rộng từng cột (ký tự). */
class XlsxSheet(val name: String, val widths: List<Int>, val rows: List<List<Cell>>)

/**
 * Ghi tệp .xlsx (Excel / Google Trang tính / LibreOffice đều mở được) mà không cần thư viện ngoài:
 * tệp .xlsx là một tệp zip chứa vài tệp XML. Chữ ghi dạng inline, ngày giờ là số ngày của Excel kèm định dạng.
 */
object Xlsx {
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val RNS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

    fun build(sheets: List<XlsxSheet>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(name: String, xml: String) { z.putNextEntry(ZipEntry(name)); z.write(xml.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", contentTypes(sheets.size))
            put("_rels/.rels", HEAD + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"$RNS/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            put("xl/workbook.xml", workbook(sheets))
            put("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            put("xl/styles.xml", styles())
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheet(s, i == 0)) }
        }
        return out.toByteArray()
    }

    private fun contentTypes(n: Int): String {
        val sb = StringBuilder(HEAD)
        sb.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        sb.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        sb.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        sb.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        sb.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
        for (i in 1..n) sb.append("<Override PartName=\"/xl/worksheets/sheet$i.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        return sb.append("</Types>").toString()
    }

    private fun workbook(sheets: List<XlsxSheet>): String {
        val sb = StringBuilder(HEAD)
        sb.append("<workbook xmlns=\"$NS\" xmlns:r=\"$RNS\"><sheets>")
        sheets.forEachIndexed { i, s -> sb.append("<sheet name=\"${esc(safeName(s.name))}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>") }
        return sb.append("</sheets></workbook>").toString()
    }

    private fun workbookRels(n: Int): String {
        val sb = StringBuilder(HEAD)
        sb.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        for (i in 1..n) sb.append("<Relationship Id=\"rId$i\" Type=\"$RNS/worksheet\" Target=\"worksheets/sheet$i.xml\"/>")
        sb.append("<Relationship Id=\"rId${n + 1}\" Type=\"$RNS/styles\" Target=\"styles.xml\"/>")
        return sb.append("</Relationships>").toString()
    }

    /** Thứ tự cellXfs phải khớp [XS]: 0 thường, 1 tiêu đề, 2 tiền, 3 ngày, 4 ngày giờ, 5 chữ đậm, 6 tiền đậm. */
    private fun styles(): String = HEAD + "<styleSheet xmlns=\"$NS\">" +
        "<numFmts count=\"2\"><numFmt numFmtId=\"164\" formatCode=\"dd/mm/yyyy\"/><numFmt numFmtId=\"165\" formatCode=\"dd/mm/yyyy\\ hh:mm\"/></numFmts>" +
        "<fonts count=\"3\">" +
        "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
        "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
        "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>" +
        "</fonts>" +
        "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>" +
        "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF2F5597\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>" +
        "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
        "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
        "<cellXfs count=\"7\">" +
        "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
        "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>" +
        "<xf numFmtId=\"3\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
        "<xf numFmtId=\"3\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\"/>" +
        "</cellXfs>" +
        "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>"

    private fun sheet(s: XlsxSheet, selected: Boolean): String {
        val sb = StringBuilder(HEAD)
        sb.append("<worksheet xmlns=\"$NS\">")
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"${if (selected) " tabSelected=\"1\"" else ""}>")
        sb.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/><selection pane=\"bottomLeft\" activeCell=\"A2\" sqref=\"A2\"/></sheetView></sheetViews>")
        sb.append("<sheetFormatPr defaultRowHeight=\"15\"/>")
        if (s.widths.isNotEmpty()) {
            sb.append("<cols>")
            s.widths.forEachIndexed { i, w -> sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        s.rows.forEachIndexed { r, row ->
            val rowNo = r + 1
            sb.append("<row r=\"$rowNo\">")
            row.forEachIndexed { cIdx, cell ->
                val ref = colName(cIdx) + rowNo
                when (cell.kind) {
                    Cell.TEXT -> sb.append("<c r=\"$ref\" s=\"${cell.style}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(cell.text)}</t></is></c>")
                    Cell.NUM -> sb.append("<c r=\"$ref\" s=\"${cell.style}\"><v>${plain(cell.num)}</v></c>")
                    Cell.DATE -> sb.append("<c r=\"$ref\" s=\"${cell.style}\"><v>${plain(serial(cell.num.toLong()))}</v></c>")
                    Cell.FORMULA -> sb.append("<c r=\"$ref\" s=\"${cell.style}\"><f>${esc(cell.text)}</f><v>${plain(cell.num)}</v></c>")
                    else -> { }
                }
            }
            sb.append("</row>")
        }
        return sb.append("</sheetData></worksheet>").toString()
    }

    /** Số ngày kiểu Excel (1/1/1900 = 1) của thời điểm [ts] theo giờ địa phương. */
    fun serial(ts: Long): Double = (ts + TimeZone.getDefault().getOffset(ts)) / 86_400_000.0 + 25569.0

    private fun plain(v: Double): String = BigDecimal.valueOf(v).stripTrailingZeros().toPlainString()

    /** A, B, ... Z, AA, AB... */
    fun colName(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }

    /** Tên trang tính: tối đa 31 ký tự, không chứa [ ] : * ? / \ */
    private fun safeName(n: String): String = n.filter { it !in "[]:*?/\\" }.take(31).ifBlank { "Sheet" }

    /** Thoát ký tự XML và bỏ ký tự điều khiển không hợp lệ. */
    private fun esc(s: String): String {
        val sb = StringBuilder()
        for (ch in s) when {
            ch == '&' -> sb.append("&amp;"); ch == '<' -> sb.append("&lt;"); ch == '>' -> sb.append("&gt;"); ch == '"' -> sb.append("&quot;")
            ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> { }
            else -> sb.append(ch)
        }
        return sb.toString()
    }
}

/** Gom dữ liệu thành các trang tính để xuất Excel. */
object Export {
    const val ALL = 0; const val THIS_MONTH = 1; const val LAST_MONTH = 2; const val THIS_YEAR = 3
    val RANGE_LABELS = listOf("Tất cả giao dịch", "Tháng này", "Tháng trước", "Năm nay")

    /** Khoảng thời gian [từ, đến) của lựa chọn. */
    fun bounds(range: Int, now: Long): Pair<Long, Long> {
        val c = Calendar.getInstance(); c.timeInMillis = now
        val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH)
        return when (range) {
            THIS_MONTH -> Pair(Dates.monthStart(y, m), Dates.monthStart(y, m + 1))
            LAST_MONTH -> Pair(Dates.monthStart(y, m - 1), Dates.monthStart(y, m))
            THIS_YEAR -> Pair(Dates.yearStart(y), Dates.yearStart(y + 1))
            else -> Pair(Long.MIN_VALUE, Long.MAX_VALUE)
        }
    }

    /** Phần đặt trong tên tệp, ví dụ "tatca", "thang12-2026", "nam2026" (chỉ ký tự không dấu). */
    fun fileLabel(range: Int, now: Long): String {
        val c = Calendar.getInstance(); c.timeInMillis = now
        val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH) + 1
        return when (range) {
            THIS_MONTH -> "thang$m-$y"
            LAST_MONTH -> if (m == 1) "thang12-${y - 1}" else "thang${m - 1}-$y"
            THIS_YEAR -> "nam$y"
            else -> "tatca"
        }
    }

    fun sheets(entries: List<Entry>, debts: List<DebtItem>, range: Int, now: Long): List<XlsxSheet> {
        val (from, to) = bounds(range, now)
        val list = entries.filter { it.time in from until to }.sortedBy { it.time }
        val out = ArrayList<XlsxSheet>()
        out.add(transactions(list)); out.add(byMonth(list)); out.add(byCategory(list))
        if (debts.isNotEmpty()) { out.add(debtSheet(debts, now)); if (debts.any { it.payments.isNotEmpty() }) out.add(paymentSheet(debts)) }
        return out
    }

    fun build(entries: List<Entry>, debts: List<DebtItem>, range: Int, now: Long = System.currentTimeMillis()): ByteArray =
        Xlsx.build(sheets(entries, debts, range, now))

    private fun h(vararg t: String): List<Cell> = t.map { Cell.text(it, XS.HEADER) }

    private fun transactions(list: List<Entry>): XlsxSheet {
        val rows = ArrayList<List<Cell>>()
        rows.add(h("Ngày giờ", "Loại", "Nguồn / Mục đích", "Thu", "Chi", "Ghi chú"))
        list.forEach { e ->
            val thu = e.type == "THU"
            rows.add(listOf(Cell.date(e.time), Cell.text(if (thu) "Thu" else "Chi"), Cell.text(e.category),
                if (thu) Cell.num(e.amount) else Cell.empty, if (thu) Cell.empty else Cell.num(e.amount), Cell.text(e.note)))
        }
        if (list.isNotEmpty()) {
            val last = list.size + 1
            val tin = list.filter { it.type == "THU" }.sumOf { it.amount }; val tout = list.filter { it.type == "CHI" }.sumOf { it.amount }
            rows.add(listOf(Cell.text("Tổng", XS.BOLD), Cell.empty, Cell.empty, Cell.formula("SUM(D2:D$last)", tin), Cell.formula("SUM(E2:E$last)", tout), Cell.empty))
            rows.add(listOf(Cell.text("Còn lại (Thu − Chi)", XS.BOLD), Cell.empty, Cell.empty, Cell.formula("D${last + 1}-E${last + 1}", tin - tout), Cell.empty, Cell.empty))
        }
        return XlsxSheet("Giao dịch", listOf(18, 8, 28, 16, 16, 40), rows)
    }

    private fun byMonth(list: List<Entry>): XlsxSheet {
        val rows = ArrayList<List<Cell>>()
        rows.add(h("Tháng", "Thu", "Chi", "Chênh lệch"))
        val groups = list.groupBy { val c = Calendar.getInstance(); c.timeInMillis = it.time; c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1 }.toSortedMap()
        var r = 1
        groups.forEach { (k, es) ->
            r++
            val tin = es.filter { it.type == "THU" }.sumOf { it.amount }; val tout = es.filter { it.type == "CHI" }.sumOf { it.amount }
            rows.add(listOf(Cell.text("${Dates.two(k % 100)}/${k / 100}"), Cell.num(tin), Cell.num(tout), Cell.formula("B$r-C$r", tin - tout, XS.MONEY)))
        }
        if (groups.isNotEmpty()) {
            val tin = list.filter { it.type == "THU" }.sumOf { it.amount }; val tout = list.filter { it.type == "CHI" }.sumOf { it.amount }
            rows.add(listOf(Cell.text("Tổng", XS.BOLD), Cell.formula("SUM(B2:B$r)", tin), Cell.formula("SUM(C2:C$r)", tout), Cell.formula("SUM(D2:D$r)", tin - tout)))
        }
        return XlsxSheet("Theo tháng", listOf(12, 18, 18, 18), rows)
    }

    private fun byCategory(list: List<Entry>): XlsxSheet {
        val rows = ArrayList<List<Cell>>()
        rows.add(h("Loại", "Nguồn / Mục đích", "Số lần", "Tổng tiền"))
        for (type in listOf("THU", "CHI")) {
            val g = list.filter { it.type == type }.groupBy { it.category.trim().lowercase() }
            g.values.sortedByDescending { es -> es.sumOf { it.amount } }.forEach { es ->
                rows.add(listOf(Cell.text(if (type == "THU") "Thu" else "Chi"), Cell.text(es.first().category.trim()), Cell.num(es.size.toLong(), XS.NORMAL), Cell.num(es.sumOf { it.amount })))
            }
        }
        return XlsxSheet("Theo mục", listOf(8, 32, 10, 18), rows)
    }

    private fun debtSheet(debts: List<DebtItem>, now: Long): XlsxSheet {
        val rows = ArrayList<List<Cell>>()
        rows.add(h("Người", "Loại", "Gốc", "Đã trả", "Còn lại", "Ngày vay", "Hạn trả", "Tình trạng", "Ghi chú"))
        Debts.sorted(debts).forEach { d ->
            rows.add(listOf(Cell.text(d.person), Cell.text(if (d.lend) "Họ nợ mình" else "Mình nợ họ"), Cell.num(d.amount), Cell.num(Debts.paid(d)), Cell.num(Debts.remaining(d)),
                if (d.date > 0) Cell.date(d.date, XS.DATE) else Cell.empty, if (d.due > 0) Cell.date(d.due, XS.DATE) else Cell.empty,
                Cell.text(Debts.dueInfo(d, now).first), Cell.text(d.note)))
        }
        val owedToMe = Debts.totalRemaining(debts, true); val iOwe = Debts.totalRemaining(debts, false)
        rows.add(listOf(Cell.text("Tổng họ nợ mình", XS.BOLD), Cell.empty, Cell.empty, Cell.empty, Cell.num(owedToMe, XS.BOLD_MONEY)))
        rows.add(listOf(Cell.text("Tổng mình nợ họ", XS.BOLD), Cell.empty, Cell.empty, Cell.empty, Cell.num(iOwe, XS.BOLD_MONEY)))
        return XlsxSheet("Sổ nợ", listOf(22, 14, 16, 16, 16, 13, 13, 18, 32), rows)
    }

    private fun paymentSheet(debts: List<DebtItem>): XlsxSheet {
        val rows = ArrayList<List<Cell>>()
        rows.add(h("Người", "Loại", "Ngày trả", "Số tiền", "Ghi chú"))
        debts.flatMap { d -> d.payments.map { Pair(d, it) } }.sortedBy { it.second.time }.forEach { (d, p) ->
            rows.add(listOf(Cell.text(d.person), Cell.text(if (d.lend) "Họ trả mình" else "Mình trả họ"), Cell.date(p.time), Cell.num(p.amount), Cell.text(p.note)))
        }
        return XlsxSheet("Lịch sử trả nợ", listOf(22, 14, 18, 16, 32), rows)
    }
}
