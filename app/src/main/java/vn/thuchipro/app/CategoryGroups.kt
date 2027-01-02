package vn.thuchipro.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Một mục con trong nhóm: các cách viết khác nhau của cùng một mục ("Cơm", "Com", "Ăn cơm ngày 12"...) đã cộng chung. */
class CatMember(val name: String, val total: Long, val count: Int, val key: String)

/** Một dòng của bảng phân tích: tên nhóm, tổng tiền và các mục con bên trong (xếp từ nhiều đến ít). */
class CatGroup(val id: String, val name: String, val total: Long, val count: Int, val members: List<CatMember>) {
    /** Có gì để mở ra xem: gộp từ nhiều mục, hoặc tên nhóm khác tên mục gốc. */
    val merged: Boolean get() = members.size > 1 || (members.size == 1 && members[0].name.trim().lowercase() != name.trim().lowercase())
}

/**
 * Gộp các mục thu chi giống nhau trong bảng phân tích (Báo cáo). Chỉ gộp khi HIỂN THỊ, không sửa giao dịch đã lưu.
 *  1. Chuẩn hóa: không phân biệt hoa thường và dấu ("Cơm" = "Com"), bỏ số và ngày đi kèm ("Ăn cơm ngày 12" -> "ăn cơm").
 *  2. Nhóm có sẵn theo từ khóa (Ăn uống, Xăng xe, Đi lại, Đặt cọc, Lưu trú...): chỉ áp dụng cho tên mục ngắn (tối đa [MAX_WORDS] từ),
 *     tên dài thường là mô tả công việc nên giữ nguyên để khỏi gộp nhầm; riêng chữ "xe" thì mục nào có cũng vào Đi lại (theo yêu cầu người dùng).
 *  3. Người dùng tự đổi nhóm cho một mục (ghi đè), lưu trong máy và trong sao lưu.
 */
object CategoryGroups {
    private const val PREF = "thuchi_report"
    const val MAX_WORDS = 5

    private class GRule(val name: String, val type: String, val phrases: List<String>, val words: List<String> = emptyList(), val except: List<String> = emptyList(),
                        val anyLength: List<String> = emptyList())   // từ khóa áp dụng cả cho tên mục dài (các từ khác chỉ áp dụng cho tên ngắn)

    // Thứ tự có ý nghĩa: nhóm đứng trước thắng ("tiền điện thoại" phải vào Điện thoại trước khi "tiền điện" kịp vào Nhà cửa).
    // phrases: dãy từ KHÔNG DẤU, khớp nguyên từ; words: từ CÓ DẤU, dùng khi bỏ dấu sẽ gộp nhầm ("thuốc" khác "thước", "nhậu" khác "nhau").
    private val RULES = listOf(
        GRule("Ăn uống", "CHI",
            listOf("an uong", "an sang", "an trua", "an toi", "an chieu", "an khuya", "an vat", "an com", "an pho", "an bun", "an ngoai", "an lau", "bua an", "bua sang", "bua trua", "bua toi",
                "com", "pho", "bun", "banh mi", "banh", "ca phe", "cafe", "cf", "tra sua", "tra da", "nuoc ngot", "nuoc mia", "nuoc suoi", "do uong", "quan an", "buffet", "di cho", "thuc pham",
                "do an", "food", "bia", "ruou", "sinh to"),
            listOf("ăn", "nhậu")),
        // Xăng, nhớt, phí đường: nhóm Xăng xe. Mọi mục còn lại CÓ CHỮ "xe" (cọc xe, gửi xe, sửa xe, mua xe, xe phương trang...) vào Đi lại, kể cả tên dài.
        GRule("Xăng xe", "CHI",
            listOf("xang", "do xang", "nhot", "thay nhot", "bao duong", "dang kiem", "phi cau duong", "phi duong bo"),
            listOf("bot", "etc")),
        GRule("Đi lại", "CHI",
            listOf("xe", "grab", "taxi", "gojek", "xanh sm", "ve tau", "ve may bay", "di lai", "tau hoa", "may bay", "futa", "limousine"),
            anyLength = listOf("xe")),
        GRule("Điện thoại", "CHI",
            listOf("nap dt", "nap the", "nap data", "nap tien dt", "nap tien dien thoai", "tien dien thoai", "cuoc dien thoai", "cuoc dt", "goi data", "data 4g", "4g", "sim")),
        GRule("Lưu trú", "CHI", listOf("nha nghi", "khach san", "hotel", "homestay", "resort", "phong nghi", "motel")),
        GRule("Nhà cửa", "CHI",
            listOf("tien nha", "thue nha", "tien dien", "tien nuoc", "tien net", "internet", "wifi", "gas", "tien gas", "phi chung cu", "phi quan ly", "tien rac", "dien nuoc", "phong tro", "tien phong", "thue phong")),
        GRule("Sức khỏe", "CHI",
            listOf("mua thuoc", "tien thuoc", "uong thuoc", "kham benh", "benh vien", "vien phi", "bao hiem y te", "nha khoa", "suc khoe", "gym", "phong kham", "xet nghiem", "tiem phong", "vac xin"),
            listOf("thuốc"), listOf("thuoc la")),
        GRule("Mua sắm", "CHI", listOf("mua sam", "quan ao", "giay dep", "shopee", "lazada", "tiktok shop", "tiki", "my pham", "do dung", "phu kien", "tui xach")),
        GRule("Giải trí", "CHI", listOf("xem phim", "ve phim", "phim", "game", "nap game", "karaoke", "du lich", "di choi", "giai tri", "netflix", "spotify", "youtube")),
        GRule("Học tập", "CHI", listOf("hoc phi", "khoa hoc", "tien hoc", "di hoc", "mua sach", "van phong pham")),
        GRule("Đặt cọc", "CHI", listOf("coc", "dat coc", "tien coc")),
        GRule("Lương", "THU", listOf("luong", "tien luong", "tra luong", "ung luong")),
        GRule("Thưởng", "THU", listOf("tien thuong", "bonus", "thuong tet"), listOf("thưởng")),
        GRule("Bán hàng", "THU", listOf("ban hang", "doanh thu", "ban do"), listOf("bán")),
        GRule("Lãi", "THU", listOf("tien lai", "lai suat", "co tuc", "loi nhuan"), listOf("lãi")),
    )

    /** Tên các nhóm có sẵn của một loại ("CHI" / "THU"), để gợi ý khi đổi nhóm. */
    fun builtinNames(type: String): List<String> = RULES.filter { it.type == type }.map { it.name }

    // ------------------------------------------------------------------ chuẩn hóa
    private class Tok(val raw: String, val norm: String)
    private val NUMBER = Regex("^\\d+(k|tr|d|h|vnd|nghin|ngan|trieu|ty)?$")
    private val TIME_WORDS = setOf("ngay", "thang", "tuan", "dem", "lan", "gio")

    private fun tokenize(text: String): List<Tok> {
        val out = ArrayList<Tok>(); val sb = StringBuilder()
        fun flush() { if (sb.isNotEmpty()) { val r = sb.toString(); out.add(Tok(r, BankParser.normalize(r))); sb.setLength(0) } }
        for (ch in Normalizer.normalize(text, Normalizer.Form.NFC)) if (ch.isLetterOrDigit()) sb.append(ch) else flush()
        flush()
        return out
    }

    /** Bỏ các số ("12", "50k") và chữ chỉ thời gian đứng cạnh số ("ngày 12", "3 ngày"); tên mục toàn số thì giữ nguyên. */
    private fun clean(toks: List<Tok>): List<Tok> {
        val num = toks.map { NUMBER.matches(it.norm) }
        val keep = toks.filterIndexed { i, t -> !num[i] && !(t.norm in TIME_WORDS && ((i > 0 && num[i - 1]) || (i < toks.size - 1 && num[i + 1]))) }
        return if (keep.isEmpty()) toks else keep
    }

    /** Khóa chuẩn hóa của một tên mục: "Ăn cơm ngày 12" -> "an com", "Nhà nghỉ 3 ngày" -> "nha nghi". */
    fun keyOf(raw: String): String = clean(tokenize(raw)).joinToString(" ") { it.norm }.ifBlank { raw.trim().lowercase() }

    private fun contains(hay: List<String>, phrase: String): Boolean {
        val p = phrase.split(" ")
        if (p.size > hay.size) return false
        for (i in 0..hay.size - p.size) { var ok = true; for (j in p.indices) if (hay[i + j] != p[j]) { ok = false; break }; if (ok) return true }
        return false
    }

    private fun builtinGroup(toks: List<Tok>, type: String): String? {
        if (toks.isEmpty()) return null
        val norms = toks.map { it.norm }; val lower = toks.map { it.raw.lowercase() }
        if (toks.size > MAX_WORDS) return RULES.firstOrNull { it.type == type && it.anyLength.any { w -> contains(norms, w) } }?.name   // tên dài: chỉ các từ khóa "mọi độ dài"
        for (r in RULES) {
            if (r.type != type) continue
            if (r.except.any { contains(norms, it) }) continue
            if (r.phrases.any { contains(norms, it) } || r.words.any { it in lower }) return r.name
        }
        return null
    }

    /** Nhóm mà một tên mục được xếp vào (tên nhóm), hoặc null nếu không thuộc nhóm nào (mục đứng riêng). Dùng để xem trước / kiểm tra. */
    fun groupOf(category: String, type: String, overrides: Map<String, String> = emptyMap()): String? {
        val toks = clean(tokenize(category))
        val key = toks.joinToString(" ") { it.norm }
        return overrides[key]?.trim()?.takeIf { it.isNotEmpty() } ?: builtinGroup(toks, type)
    }

    private fun capitalize(s: String) = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)
    private fun accents(s: String) = s.count { it.code > 127 }

    /** Tên hiển thị cho một mục có nhiều cách viết: một cách viết thì giữ nguyên; nhiều cách thì lấy bản đã bỏ số / ngày, ưu tiên bản nhiều tiền nhất rồi bản có dấu. */
    private fun display(spellings: Map<String, Long>): String {
        if (spellings.keys.map { it.trim().lowercase() }.toSet().size == 1) return spellings.entries.maxByOrNull { it.value }!!.key.trim()
        val cleaned = HashMap<String, Long>()
        for ((s, t) in spellings) { val c = capitalize(clean(tokenize(s)).joinToString(" ") { it.raw }.trim().ifEmpty { s.trim() }); cleaned[c] = (cleaned[c] ?: 0L) + t }
        return cleaned.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenByDescending { accents(it.key) }.thenBy { it.key.length }).first().key
    }

    // ------------------------------------------------------------------ gộp
    /**
     * Gộp các giao dịch loại [type] thành các nhóm, xếp từ nhiều đến ít tiền. [merge] = false: mỗi mục một dòng như cũ (chỉ gộp hoa/thường).
     * [overrides]: khóa chuẩn hóa của mục -> tên nhóm do người dùng chọn.
     */
    fun build(entries: List<Entry>, type: String, merge: Boolean, overrides: Map<String, String> = emptyMap()): List<CatGroup> {
        val rows = entries.filter { it.type == type }
        if (!merge) {
            val by = LinkedHashMap<String, MutableList<Entry>>()
            rows.forEach { by.getOrPut(it.category.trim().lowercase()) { mutableListOf() }.add(it) }
            return by.map { (k, l) ->
                val name = l.first().category.trim()
                CatGroup("k:$k", name, l.sumOf { it.amount }, l.size, listOf(CatMember(name, l.sumOf { it.amount }, l.size, keyOf(name))))
            }.sortedByDescending { it.total }
        }
        val canon = HashMap<String, String>()              // khóa tên nhóm -> tên hiển thị (nhóm có sẵn trước, rồi tên người dùng tự gõ)
        RULES.forEach { canon.putIfAbsent(keyOf(it.name), it.name) }
        class Acc { val spell = LinkedHashMap<String, Long>(); var total = 0L; var count = 0 }
        class GAcc(val id: String, var name: String?) { val members = LinkedHashMap<String, Acc>(); }
        val groups = LinkedHashMap<String, GAcc>()
        for (e in rows) {
            val raw = e.category.trim()
            val toks = clean(tokenize(raw))
            val key = toks.joinToString(" ") { it.norm }.ifBlank { raw.lowercase() }
            val gname = overrides[key]?.trim()?.takeIf { it.isNotEmpty() } ?: builtinGroup(toks, type)
            val gid: String; var gdisplay: String? = null
            if (gname != null) { val gk = keyOf(gname); canon.putIfAbsent(gk, gname); gid = "g:$gk"; gdisplay = canon[gk] } else gid = "k:$key"
            val g = groups.getOrPut(gid) { GAcc(gid, gdisplay) }
            val m = g.members.getOrPut(key) { Acc() }
            m.spell[raw] = (m.spell[raw] ?: 0L) + e.amount; m.total += e.amount; m.count++
        }
        return groups.values.map { g ->
            val members = g.members.map { (k, a) -> CatMember(display(a.spell), a.total, a.count, k) }.sortedByDescending { it.total }
            CatGroup(g.id, g.name ?: members.first().name, members.sumOf { it.total }, members.sumOf { it.count }, members)
        }.sortedWith(compareByDescending<CatGroup> { it.total }.thenBy { it.name })
    }

    // ------------------------------------------------------------------ cài đặt (công tắc gộp + nhóm do người dùng chọn)
    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)
    fun enabled(c: Context): Boolean = prefs(c).getInt("merge", 1) != 0
    fun setEnabled(c: Context, on: Boolean) { prefs(c).edit().putInt("merge", if (on) 1 else 0).apply() }

    fun overrides(c: Context): Map<String, String> = try {
        val a = JSONArray(prefs(c).getString("overrides", "[]") ?: "[]"); val m = LinkedHashMap<String, String>()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); val k = o.optString("k"); val g = o.optString("g"); if (k.isNotBlank() && g.isNotBlank()) m[k] = g }
        m
    } catch (e: Exception) { emptyMap() }

    private fun saveOverrides(c: Context, m: Map<String, String>) {
        val a = JSONArray(); m.forEach { (k, g) -> a.put(JSONObject().put("k", k).put("g", g)) }
        prefs(c).edit().putString("overrides", a.toString()).apply()
    }

    /** Đưa mục có khóa [key] vào nhóm [group]; [group] trống = trả về cách gộp tự động. */
    fun setOverride(c: Context, key: String, group: String) {
        val m = LinkedHashMap(overrides(c)); val g = group.trim()
        if (g.isEmpty()) m.remove(key) else m[key] = g
        saveOverrides(c, m)
    }

    fun hasData(c: Context): Boolean = !enabled(c) || overrides(c).isNotEmpty()
    fun backup(c: Context): JSONObject {
        val a = JSONArray(); overrides(c).forEach { (k, g) -> a.put(JSONObject().put("k", k).put("g", g)) }
        return JSONObject().put("merge", if (enabled(c)) 1 else 0).put("overrides", a)
    }
    fun parseBackup(o: JSONObject): Pair<Boolean, Map<String, String>> {
        val m = LinkedHashMap<String, String>(); val a = o.optJSONArray("overrides")
        if (a != null) for (i in 0 until a.length()) { val x = a.getJSONObject(i); val k = x.optString("k"); val g = x.optString("g"); if (k.isNotBlank() && g.isNotBlank()) m[k] = g }
        return Pair(o.optInt("merge", 1) != 0, m)
    }
    fun restore(c: Context, p: Pair<Boolean, Map<String, String>>) { setEnabled(c, p.first); saveOverrides(c, p.second) }
}
