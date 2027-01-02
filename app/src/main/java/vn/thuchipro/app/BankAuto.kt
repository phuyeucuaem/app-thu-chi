package vn.thuchipro.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Calendar
import java.util.UUID

/**
 * Một giao dịch đọc được từ thông báo "Thông báo biến động số dư" của MB Bank, ví dụ:
 *   TK 09xxx214|GD: -10,000VND 29/12/26 13:32 |SD: 3,630,908VND|DEN: NGUYEN TRAN PHU - 0969646214|ND: com
 *   TK 09xxx214|GD: +10,000VND 29/12/26 13:33 |SD: 3,640,908VND|TU: NGUYEN TRAN PHU - 0969646214|ND: ... - Ma GD ACSP/hT593135
 */
class BankTx(
    val account: String,        // số tài khoản đã che ("09xxx214")
    val income: Boolean,        // + là tiền vào, - là tiền ra
    val amount: Long,           // luôn dương
    val time: Long,             // giờ giao dịch theo thông báo
    val balance: Long?,         // số dư sau giao dịch (SD)
    val partyName: String,      // người chuyển (TU) hoặc người nhận (DEN)
    val partyNumber: String,    // số tài khoản / số điện thoại của người đó (nếu có)
    val desc: String,           // nội dung chuyển khoản (ND) đã lọc bỏ các mã của ngân hàng (Ma GD, mã tham chiếu...)
    val code: String,           // mã giao dịch (Ma GD), có thể rỗng
    val keyDesc: String = desc  // nội dung theo cách đọc của v1.5, CHỈ dùng tạo khóa chống trùng (giữ nguyên để giao dịch đã ghi trước đó không bị ghi lại)
)

object BankParser {
    private val GD = Regex("""GD\s*:\s*([+\-−–])\s*([\d.,]+)\s*VND""", RegexOption.IGNORE_CASE)
    private val SD = Regex("""SD\s*:\s*([\d.,]+)\s*VND""", RegexOption.IGNORE_CASE)
    private val TIME = Regex("""(\d{1,2})/(\d{1,2})/(\d{2,4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?""")
    private val ACCOUNT = Regex("""TK\s*([^|\s]+)""", RegexOption.IGNORE_CASE)
    private val PARTY = Regex("""\|\s*(?:TU|TỪ|DEN|ĐẾN)\s*:\s*([^|]*)""", RegexOption.IGNORE_CASE)
    private val DESC = Regex("""\|\s*ND\s*:\s*(.*)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val CODE = Regex("""Ma\s*GD\s+(\S+)""", RegexOption.IGNORE_CASE)
    private val CODE_TAIL = Regex("""[\s\-–]*Ma\s*GD\s+\S+\s*$""", RegexOption.IGNORE_CASE)
    // lọc mã vô nghĩa của ngân hàng khỏi nội dung
    private val MAGD_TAIL = Regex("""[\s\-–.]*\bMa\s*GD\b.*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val CT_CLAUSE = Regex("""[\s.]*\bCT\s+tu\s+.+?\s+toi\s+.+?\s+tai\s+\S+""", RegexOption.IGNORE_CASE)   // "CT tu <stk> <tên> toi <stk> <tên> tai MB"
    private val LEAD_DOTTED = Regex("""^[A-Z]{3,6}\.\d[\d.]*""")                                                       // "MBVCB.17766506994.739314."
    private val LEAD_CHANNEL = Regex("""^(?:MB[A-Z]{2,4}|IBFT)\b[\s.:\-–]*""")                                           // "MBCT ", "IBFT "
    private val EDGE = Regex("""^[\s.,;:|\-–]+|[\s.,;:|\-–]+$""")
    private val SPACES = Regex("""\s+""")

    /** Nội dung có đúng dạng thông báo biến động số dư của MB ("GD: ±số tiền VND" và "SD: ... VND") không. */
    fun looksLikeTransaction(text: String): Boolean = GD.containsMatchIn(text) && SD.containsMatchIn(text)

    private fun digits(s: String): Long? = s.filter { it.isDigit() }.toLongOrNull()

    /** Đọc một thông báo; trả null nếu không phải biến động số dư hoặc không đọc được số tiền. [fallbackTime] dùng khi không thấy giờ. */
    fun parse(text: String, fallbackTime: Long): BankTx? {
        val gd = GD.find(text) ?: return null
        val amount = digits(gd.groupValues[2]) ?: return null
        if (amount <= 0L) return null
        val income = gd.groupValues[1] == "+"
        val tm = TIME.find(text, gd.range.last + 1)
        val time = if (tm == null) fallbackTime else try {
            val y = tm.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
            val c = Calendar.getInstance(); c.clear()
            c.set(y, tm.groupValues[2].toInt() - 1, tm.groupValues[1].toInt(), tm.groupValues[4].toInt(), tm.groupValues[5].toInt(), tm.groupValues[6].ifBlank { "0" }.toInt())
            c.timeInMillis
        } catch (e: Exception) { fallbackTime }
        val party = PARTY.find(text)?.groupValues?.get(1)?.trim() ?: ""
        val (name, number) = splitParty(party)
        val rawDesc = DESC.find(text)?.groupValues?.get(1)?.trim() ?: ""
        return BankTx(ACCOUNT.find(text)?.groupValues?.get(1) ?: "", income, amount, time, SD.find(text)?.let { digits(it.groupValues[1]) },
            name, number, cleanDesc(rawDesc), CODE.find(rawDesc)?.groupValues?.get(1) ?: "", rawDesc.replace(CODE_TAIL, "").trim())
    }

    /** Tách "TÊN - MÃ" thành (tên, mã): mã là chuỗi liền không có khoảng trắng, có số, dài từ 6 ký tự (số tài khoản, số điện thoại, mã ví che dạng "ZLP263631XXX2169"). Không có mã thì giữ nguyên tên. */
    fun splitParty(raw: String): Pair<String, String> {
        val s = raw.replace(SPACES, " ").trim()
        val i = s.lastIndexOf(" - ")
        if (i > 0) {
            val tail = s.substring(i + 3).trim()
            if (tail.length >= 6 && tail.none { it.isWhitespace() } && tail.any { it.isDigit() } && tail.all { it.isLetterOrDigit() || it in "._*/-" })
                return Pair(s.substring(0, i).trim(), tail)
        }
        return Pair(s, "")
    }

    /** Một chuỗi liền có dạng mã tham chiếu của ngân hàng ("S2Q3JNUX/880736", "ZLP263631XXX2169") chứ không phải chữ người gõ. */
    private fun isRefToken(tok: String): Boolean {
        val t = tok.trim('.', ',', ';', ':', '-', '–', '(', ')', '[', ']')
        if (t.length < 8) return false
        val digits = t.count { it.isDigit() }
        if (digits == 0 || t.none { it.isLetter() }) return false
        if (t.contains('/')) {
            // mã dạng "S2Q3JNUX/880736": nhiều chữ HOA lẫn số. "T12/2026" hay "thang12/2026" (do người gõ) thì giữ lại
            return t.count { it.isLetter() } >= 3 && digits >= 5 && (t.none { it.isLowerCase() } || t.count { it.isUpperCase() } >= 2)
        }
        return t.length >= 10 && digits >= 3 && t.none { it.isLowerCase() } && t.all { it.isLetterOrDigit() || it in "._-" }
    }

    /**
     * Lọc nội dung chuyển khoản: bỏ "Ma GD ...", câu "CT tu <stk> <tên> toi <stk> <tên> tai MB", tiền tố kênh ("MBVCB.17766506994.739314.", "MBCT")
     * và các mã tham chiếu ("S2Q3JNUX/880736"), chỉ giữ phần chữ người chuyển viết. Chạy lại trên kết quả đã lọc thì không đổi.
     */
    fun cleanDesc(raw: String): String {
        var s = raw.replace('\n', ' ').replace('\r', ' ').replace(MAGD_TAIL, "").replace(CT_CLAUSE, "").trim()
        s = s.replace(LEAD_DOTTED, "").trim().replace(LEAD_CHANNEL, "")
        s = s.split(SPACES).filter { it.isNotEmpty() && !isRefToken(it) }.joinToString(" ")
        return s.replace(EDGE, "").trim()
    }

    /** Chữ thường, bỏ dấu tiếng Việt (đ → d) để so khớp từ khóa không phân biệt hoa thường và dấu. */
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('đ', 'd').replace('Đ', 'D').lowercase()
}

/** Luật gán mục: nội dung hoặc tên người chuyển / nhận có chứa [keyword] (nguyên từ, không phân biệt dấu) thì ghi vào [category]; [category] trống = bỏ qua, không ghi. */
class BankRule(val keyword: String, val category: String, val type: Int) {
    companion object { const val ANY = 0; const val IN = 1; const val OUT = 2 }
    fun matches(tx: BankTx, haystack: String): Boolean {
        if (type == IN && !tx.income) return false
        if (type == OUT && tx.income) return false
        val kw = BankParser.normalize(keyword).trim()
        if (kw.isEmpty()) return false
        return Regex("(^|[^a-z0-9])" + Regex.escape(kw) + "([^a-z0-9]|$)").containsMatchIn(haystack)
    }
    fun typeLabel() = when (type) { IN -> "tiền vào"; OUT -> "tiền ra"; else -> "vào và ra" }
}

/** Kết quả chọn mục cho một giao dịch. */
class BankDecision(val category: String, val skip: Boolean, val rule: BankRule?)

/**
 * Tự ghi thu chi từ thông báo ngân hàng (hiện hỗ trợ MB Bank). [BankNotificationService] chuyển từng thông báo vào [onNotification];
 * mọi thứ xử lý trong máy, không gửi đi đâu. Chỉ thông báo của MB (hoặc đúng dạng biến động số dư của MB) mới được đọc, các thông báo khác bị bỏ qua ngay.
 */
object BankAuto {
    /** Gói ứng dụng được đọc: app MB Bank. Thông báo từ gói khác vẫn được nhận nếu đúng dạng biến động số dư của MB (ví dụ bản doanh nghiệp). */
    val PACKAGES = setOf("com.mbmobile")
    const val ACTION_UNDO = "vn.thuchipro.app.BANK_UNDO"
    const val EXTRA_ID = "bank_entry_id"
    const val EXTRA_NID = "bank_nid"
    const val DEFAULT_IN = "Nhận chuyển khoản"
    const val DEFAULT_OUT = "Chuyển khoản"
    private const val PREF = "thuchi_bank"
    private const val CHANNEL = "thu_chi_ngan_hang"
    private const val MAX_KEYS = 300
    private const val MAX_LOG = 20

    // kết quả xử lý một thông báo
    const val RECORDED = 0; const val IGNORED = 1; const val DISABLED = 2; const val OLD = 3; const val DUPLICATE = 4
    const val SKIPPED = 5; const val UNPARSED = 6; const val NOT_TX = 7; const val UNDONE = 8
    fun statusLabel(s: Int): String = when (s) {
        RECORDED -> "Đã ghi"; DUPLICATE -> "Trùng, đã ghi trước đó"; OLD -> "Cũ, đến trước khi bật"; SKIPPED -> "Bỏ qua theo luật"
        UNPARSED -> "Không đọc được"; NOT_TX -> "Không phải biến động số dư"; UNDONE -> "Đã hoàn tác"; DISABLED -> "Đang tắt"; else -> "Bỏ qua"
    }

    class Outcome(val status: Int, val entry: Entry? = null, val tx: BankTx? = null)
    class LogItem(val time: Long, val status: Int, val text: String)

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    // ================================================================ bật / tắt, quyền

    fun enabled(c: Context): Boolean = prefs(c).getBoolean("enabled", false)

    /** Bật: chỉ ghi các thông báo đến từ lúc này trở đi (không nhập các thông báo cũ còn trên thanh thông báo). */
    fun setEnabled(c: Context, on: Boolean, now: Long = System.currentTimeMillis()) {
        val e = prefs(c).edit().putBoolean("enabled", on)
        if (on && !enabled(c)) e.putLong("since", now)
        e.apply()
    }

    fun since(c: Context): Long = prefs(c).getLong("since", 0L)
    fun count(c: Context): Int = prefs(c).getInt("count", 0)

    /** Người dùng đã cấp quyền "Truy cập thông báo" cho app chưa. */
    fun granted(c: Context): Boolean = try {
        (Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: "").split(":").any { it.startsWith(c.packageName + "/") }
    } catch (e: Exception) { false }

    fun statusLine(c: Context): String = when {
        !enabled(c) -> "Đang tắt"
        !granted(c) -> "Chưa cấp quyền truy cập thông báo"
        else -> "Đang chạy · đã tự ghi ${count(c)} giao dịch"
    }

    // ================================================================ mục mặc định và luật

    fun catIn(c: Context): String = prefs(c).getString("catIn", null)?.ifBlank { null } ?: DEFAULT_IN
    fun catOut(c: Context): String = prefs(c).getString("catOut", null)?.ifBlank { null } ?: DEFAULT_OUT
    fun setCats(c: Context, inCat: String, outCat: String) { prefs(c).edit().putString("catIn", inCat.trim()).putString("catOut", outCat.trim()).apply() }

    fun rules(c: Context): MutableList<BankRule> = try { parseRules(JSONArray(prefs(c).getString("rules", "[]") ?: "[]")) } catch (e: Exception) { mutableListOf() }

    private fun parseRules(a: JSONArray): MutableList<BankRule> {
        val out = mutableListOf<BankRule>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(BankRule(o.optString("kw"), o.optString("cat"), o.optInt("type", BankRule.ANY).coerceIn(0, 2)))
        }
        return out
    }

    private fun rulesJson(l: List<BankRule>): JSONArray {
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("kw", it.keyword).put("cat", it.category).put("type", it.type)) }; return a
    }

    fun saveRules(c: Context, l: List<BankRule>) { prefs(c).edit().putString("rules", rulesJson(l).toString()).apply() }

    /** Chọn mục cho giao dịch: luật khớp đầu tiên thắng; không có luật thì dùng mục mặc định. */
    fun decide(c: Context, tx: BankTx): BankDecision {
        val hay = BankParser.normalize(tx.partyName + " " + tx.partyNumber + " " + tx.desc)
        val r = rules(c).firstOrNull { it.matches(tx, hay) }
        if (r != null) return BankDecision(r.category.trim(), r.category.isBlank(), r)
        return BankDecision(if (tx.income) catIn(c) else catOut(c), false, null)
    }

    // ================================================================ sao lưu (chỉ mục mặc định + luật; công tắc và quyền gắn với từng máy)

    fun hasData(c: Context): Boolean = rules(c).isNotEmpty() || prefs(c).getString("catIn", null) != null || prefs(c).getString("catOut", null) != null
    fun backup(c: Context): JSONObject = JSONObject().put("catIn", prefs(c).getString("catIn", "") ?: "").put("catOut", prefs(c).getString("catOut", "") ?: "").put("rules", rulesJson(rules(c)))
    fun parseBackup(o: JSONObject): Triple<String, String, List<BankRule>> =
        Triple(o.optString("catIn"), o.optString("catOut"), if (o.has("rules")) parseRules(o.getJSONArray("rules")) else emptyList())
    fun restore(c: Context, b: Triple<String, String, List<BankRule>>) { setCats(c, b.first, b.second); saveRules(c, b.third) }

    // ================================================================ nhật ký

    fun log(c: Context): List<LogItem> = try {
        val a = JSONArray(prefs(c).getString("log", "[]") ?: "[]")
        (0 until a.length()).map { val o = a.getJSONObject(it); LogItem(o.optLong("t"), o.optInt("s", IGNORED), o.optString("x")) }
    } catch (e: Exception) { emptyList() }

    fun clearLog(c: Context) { prefs(c).edit().putString("log", "[]").apply() }

    private fun addLog(c: Context, now: Long, status: Int, text: String) {
        val a = JSONArray()
        a.put(JSONObject().put("t", now).put("s", status).put("x", text.take(400)))
        val old = log(c)
        old.take(MAX_LOG - 1).forEach { a.put(JSONObject().put("t", it.time).put("s", it.status).put("x", it.text)) }
        prefs(c).edit().putString("log", a.toString()).apply()
    }

    // ================================================================ xử lý thông báo

    private fun keyOf(tx: BankTx): String =
        listOf(tx.account, if (tx.income) tx.amount else -tx.amount, tx.time / 60_000, tx.balance ?: -1L, tx.code, tx.keyDesc.hashCode()).joinToString("|")

    private fun seen(c: Context, key: String): Boolean = try {
        val a = JSONArray(prefs(c).getString("keys", "[]") ?: "[]"); (0 until a.length()).any { a.getString(it) == key }
    } catch (e: Exception) { false }

    private fun remember(c: Context, key: String) {
        val old = try { JSONArray(prefs(c).getString("keys", "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        val a = JSONArray(); a.put(key)
        for (i in 0 until minOf(old.length(), MAX_KEYS - 1)) a.put(old.getString(i))
        prefs(c).edit().putString("keys", a.toString()).apply()
    }

    private fun relevant(pkg: String, text: String): Boolean = pkg in PACKAGES || BankParser.looksLikeTransaction(text)

    /**
     * Xử lý một thông báo vừa đến. Chỉ thông báo của MB (hoặc đúng dạng biến động số dư) được xét; mọi thông báo khác trả [IGNORED] ngay,
     * không lưu gì. [title] và [text] là nội dung hiển thị của thông báo, [postTime] là lúc thông báo đến.
     */
    fun onNotification(c: Context, pkg: String, title: String, text: String, postTime: Long, isSummary: Boolean = false, now: Long = System.currentTimeMillis()): Outcome {
        if (isSummary || !relevant(pkg, text)) return Outcome(IGNORED)
        if (!enabled(c)) return Outcome(DISABLED)
        val body = text.ifBlank { title }
        if (!BankParser.looksLikeTransaction(body)) { addLog(c, now, NOT_TX, body); return Outcome(NOT_TX) }
        val tx = BankParser.parse(body, postTime)
        if (tx == null) { addLog(c, now, UNPARSED, body); return Outcome(UNPARSED) }
        val key = keyOf(tx)
        if (seen(c, key)) return Outcome(DUPLICATE, null, tx)      // cùng một thông báo đến lại (cập nhật / nối lại dịch vụ): không ghi, không nhật ký
        remember(c, key)
        val since = since(c)
        if (since > 0 && postTime < since - 30_000) { addLog(c, now, OLD, body); return Outcome(OLD, null, tx) }   // đã nhớ nên lần sau không ghi nhật ký lại
        val d = decide(c, tx)
        if (d.skip) { addLog(c, now, SKIPPED, body); return Outcome(SKIPPED, null, tx) }
        val e = Entry(UUID.randomUUID().toString(), if (tx.income) "THU" else "CHI", tx.amount, d.category, noteOf(tx), tx.time)
        Store.addMany(c, listOf(e))
        prefs(c).edit().putInt("count", count(c) + 1).apply()
        if (!tx.income && Dates.dayKey(tx.time) == Dates.dayKey(now)) Reminder.clearNotification(c)
        addLog(c, now, RECORDED, body)
        try { if (Reminder.allowed(c)) notifyRecorded(c, e) } catch (ex: Exception) { }
        try { BankVoice.announce(c, tx, postTime, now) } catch (ex: Throwable) { }      // "ting ting" + đọc số tiền (lỗi âm thanh không ảnh hưởng việc ghi)
        return Outcome(RECORDED, e, tx)
    }

    /** Ghi chú của giao dịch: "MB Bank · từ NGUYEN VAN A · nội dung". */
    fun noteOf(tx: BankTx): String =
        ("MB Bank · " + (if (tx.income) "từ " else "đến ") + tx.partyName.ifBlank { "?" } + (if (tx.desc.isBlank()) "" else " · " + tx.desc)).take(200)

    /** Lọc lại ghi chú do app tự ghi từ bản trước (còn mã ngân hàng): "MB Bank · đến TÊN - MÃ · nội dung có mã" -> "MB Bank · đến TÊN · nội dung". Ghi chú không phải của app thì giữ nguyên. */
    fun tidyNote(note: String): String {
        val head = "MB Bank · "
        if (!note.startsWith(head)) return note
        val rest = note.substring(head.length)
        val i = rest.indexOf(" · ")
        val partyPart = if (i < 0) rest else rest.substring(0, i)
        val descPart = if (i < 0) "" else rest.substring(i + 3)
        val dir = listOf("từ ", "đến ").firstOrNull { partyPart.startsWith(it) } ?: return note
        val name = BankParser.splitParty(partyPart.removePrefix(dir)).first.ifBlank { "?" }
        val d = BankParser.cleanDesc(descPart)
        return (head + dir + name + (if (d.isBlank()) "" else " · $d")).take(200)
    }

    /** Chạy một lần sau khi cập nhật: lọc lại ghi chú các khoản đã tự ghi trước đó. Trả về số khoản đã sửa. */
    fun tidyOldNotes(c: Context): Int {
        val p = prefs(c)
        if (p.getInt("tidied", 0) >= 1) return 0
        val all = Store.all(c)
        var n = 0
        val out = all.map { e -> val t = tidyNote(e.note); if (t != e.note) { n++; e.copy(note = t) } else e }
        if (n > 0) Store.save(c, out)
        p.edit().putInt("tidied", 1).apply()
        return n
    }

    /** Mô tả để xem thử (không ghi gì): đọc được gì và sẽ ghi vào mục nào. */
    fun preview(c: Context, text: String): String {
        if (!BankParser.looksLikeTransaction(text)) return "Không phải dạng thông báo biến động số dư của MB Bank (cần có \"GD: ±số tiền VND\" và \"SD: số dư VND\")."
        val tx = BankParser.parse(text, System.currentTimeMillis()) ?: return "Không đọc được số tiền."
        val d = decide(c, tx)
        return "• ${if (tx.income) "Tiền vào" else "Tiền ra"}: ${Store.money(tx.amount)}\n" +
            "• Giờ: ${Dates.dayLabel(tx.time)} ${Dates.timeLabel(tx.time)}\n" +
            (if (tx.balance != null) "• Số dư sau giao dịch: ${Store.money(tx.balance)}\n" else "") +
            "• ${if (tx.income) "Từ" else "Đến"}: ${tx.partyName.ifBlank { "(không rõ)" }}${if (tx.partyNumber.isBlank()) "" else " (${tx.partyNumber})"}\n" +
            "• Nội dung: ${tx.desc.ifBlank { "(trống)" }}\n" +
            "• Ghi chú sẽ lưu: ${noteOf(tx)}\n" +
            "\n" + if (d.skip) "→ Khớp luật \"${d.rule?.keyword}\": BỎ QUA, không ghi." else
                "→ Sẽ ghi " + (if (tx.income) "THU" else "CHI") + " vào mục \"${d.category}\"" + (if (d.rule != null) " (luật \"${d.rule.keyword}\")" else " (mục mặc định)") + "." +
                (if (d.skip) "" else "\n→ Sẽ kêu \"ting ting\" rồi đọc: \"" + VietSpeech.sentence(tx.income, tx.amount, VietSpeech.BRAND_SHOWN) + "\"" + (if (BankVoice.enabled(c)) "" else " (đang tắt đọc to)"))
    }

    // ================================================================ thông báo "Đã ghi" + Hoàn tác

    private fun nidOf(id: String) = 9100 + (id.hashCode() and 0x3FF)

    @Suppress("DEPRECATION")
    private fun notifyRecorded(c: Context, e: Entry) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Tự ghi từ ngân hàng", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Báo khi app tự ghi một khoản thu chi từ thông báo ngân hàng"
            nm.createNotificationChannel(ch)
        }
        val nid = nidOf(e.id)
        val thu = e.type == "THU"
        val undo = Intent(c, ReminderReceiver::class.java).setAction(ACTION_UNDO).putExtra(EXTRA_ID, e.id).putExtra(EXTRA_NID, nid)
        val undoPi = PendingIntent.getBroadcast(c, nid, undo, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(c, 7330, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_coin)
            .setContentTitle("Đã ghi " + (if (thu) "thu " else "chi ") + Store.money(e.amount))
            .setContentText(e.category + " · " + e.note.removePrefix("MB Bank · "))
            .setStyle(Notification.BigTextStyle().bigText(e.category + "\n" + e.note))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setColor(if (thu) 0xFF35CD80.toInt() else 0xFFFF6B6B.toInt())
            .addAction(0, "Hoàn tác", undoPi)
        nm.notify(nid, b.build())
    }

    /** Bấm "Hoàn tác": xóa giao dịch vừa tự ghi. Giao dịch này không bị ghi lại vì thông báo gốc đã được nhớ là đã xử lý. */
    fun undo(c: Context, id: String?, nid: Int, now: Long = System.currentTimeMillis()) {
        if (id.isNullOrBlank()) return
        val e = Store.all(c).firstOrNull { it.id == id }
        if (e != null) {
            Store.delete(c, id)
            prefs(c).edit().putInt("count", (count(c) - 1).coerceAtLeast(0)).apply()
            addLog(c, now, UNDONE, (if (e.type == "THU") "+" else "-") + e.amount + " · " + e.category + " · " + e.note)
        }
        try { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(nid) } catch (ex: Exception) { }
    }
}
