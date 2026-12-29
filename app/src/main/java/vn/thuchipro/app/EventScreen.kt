package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/**
 * Mục "Sự kiện & Nhắc nhở" trong tab Tiện ích: danh sách sự kiện (lọc theo dương / âm lịch) và trang thêm / sửa sự kiện
 * với giờ, lặp lại, các mốc nhắc trước giờ tùy chọn, chuông và rung.
 */
class EventScreen(private val a: MainActivity, private val ui: Ui) {

    /** Bản nháp đang soạn trong trang thêm / sửa. Giữ ở đây nên vẽ lại màn hình (reload) không làm mất chữ đã gõ. */
    private class Draft(
        val id: String, var title: String, var note: String, var lunar: Boolean,
        var sy: Int, var sm: Int, var sd: Int,           // ngày dương (tháng 1..12)
        var ld: Int, var lm: Int,                        // ngày, tháng âm lịch
        var hour: Int, var minute: Int, var repeat: Int,
        var offsets: MutableList<Int>, var sound: Boolean, var vibrate: Boolean, var enabled: Boolean
    )

    private var draft: Draft? = null
    private var isNew = true
    private var filter = 0            // 0 tất cả, 1 dương lịch, 2 âm lịch
    private var calYear = Calendar.getInstance().get(Calendar.YEAR)          // tháng đang xem trên bảng lịch
    private var calMonth0 = Calendar.getInstance().get(Calendar.MONTH)
    private var selDay = 0            // ngày đang chọn trên bảng lịch, dạng 20261230; 0 = chưa chọn

    private val PRESETS = listOf(0, 5, 10, 15, 30, 60, 120, 1440)
    private val REPEATS = listOf(Events.NONE to "Một lần", Events.DAILY to "Hằng ngày", Events.WEEKLY to "Hằng tuần", Events.MONTHLY to "Hằng tháng", Events.YEARLY to "Hằng năm")

    /** Mở thẳng trang thêm sự kiện mới (từ dấu + trên widget). */
    fun startNew() { draft = newDraft(); isNew = true }

    /** Tiêu đề thanh trên cùng. */
    fun title(): String = if (draft == null) "Sự kiện & Nhắc nhở" else if (isNew) "Thêm sự kiện" else "Sửa sự kiện"

    /** Nút Quay lại: đang soạn thì đóng trang soạn (bỏ phần chưa lưu). Trả về true nếu đã xử lý. */
    fun back(): Boolean { if (draft == null) return false; draft = null; return true }

    fun build(): View { val d = draft; return if (d != null) editor(d) else list() }

    // ================================================================ chung

    private fun toast(s: String) { Toast.makeText(a, s, Toast.LENGTH_LONG).show() }

    private fun chip(label: String, color: Int): TextView =
        ui.txt(label, 11f, color, true).apply { background = ui.outline(Color.TRANSPARENT, color, 10, 1); setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2)) }

    private fun icon(res: Int, desc: String, click: () -> Unit): ImageView = ImageView(a).apply {
        setImageResource(res); setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8)); contentDescription = desc; setOnClickListener { click() }
    }

    private fun watch(et: EditText, onChange: (String) -> Unit) {
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(e: Editable?) { onChange(e?.toString() ?: "") }
        })
    }

    // ================================================================ danh sách

    private fun list(): View {
        val now = System.currentTimeMillis()
        val all = Events.all(a)
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(24)) }

        // Thông báo của app đang bị tắt thì sự kiện sẽ không kêu: nhắc ngay ở đầu trang
        if (all.any { it.enabled } && !Reminder.allowed(a)) {
            val warn = ui.col().apply { setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); background = ui.outline(Pal.panel, Pal.orange, 12, 1) }
            warn.addView(ui.txt("Thông báo của Thu Chi đang bị tắt nên sự kiện sẽ không kêu. Bấm để bật.", 13f, Pal.orange, true))
            warn.setOnClickListener { Reminder.ensurePermission(a, true); a.openNotificationSettings() }
            body.addView(warn, ui.lpM(-1, -2, 0f, 0, 0, 0, 10))
        }

        // Android 14+ có thể đã tắt quyền hiện toàn màn hình khi báo: sự kiện bật chuông chỉ hiện thông báo nhỏ ở đầu màn hình
        if (all.any { it.enabled && it.sound } && Reminder.allowed(a) && !EventAlarms.canFullScreen(a)) {
            val warn = ui.col().apply { setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); background = ui.outline(Pal.panel, Pal.orange, 12, 1) }
            warn.addView(ui.txt("Máy đang chặn màn hình báo toàn màn hình (kiểu đồng hồ báo thức). Bấm để cho phép.", 13f, Pal.orange, true))
            warn.setOnClickListener { a.openFullScreenSettings() }
            body.addView(warn, ui.lpM(-1, -2, 0f, 0, 0, 0, 10))
        }

        // Bảng lịch tháng, rồi sự kiện của ngày đang chọn (hoặc các sự kiện sắp tới)
        val map = occurrencesInMonth(all)
        body.addView(calendarView(map, now))
        body.addView(legend(), ui.lpM(-1, -2, 0f, 4, 8, 0, 0))
        body.addView(agenda(all, map, now))

        // Phần quản lý: thêm sự kiện, bộ lọc và toàn bộ danh sách
        body.addView(ui.action("＋  Thêm sự kiện", Pal.blue) { draft = newDraft(); isNew = true; a.reload() }, ui.lpM(-1, ui.dp(50), 0f, 0, 20, 0, 0))

        // Bộ lọc
        val nSolar = all.count { !it.lunar }; val nLunar = all.count { it.lunar }
        val bar = ui.row()
        val tabs = listOf("Tất cả (${all.size})", "Dương lịch ($nSolar)", "Âm lịch ($nLunar)")
        tabs.forEachIndexed { i, t ->
            val on = i == filter
            bar.addView(ui.txt(t, 13.5f, if (on) Color.WHITE else Pal.muted, on).apply {
                gravity = Gravity.CENTER; setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10))
                background = if (on) ui.round(Pal.blue, 18) else ui.outline(Pal.cell, Pal.line, 18, 1)
                setOnClickListener { filter = i; a.reload() }
            }, ui.lpM(0, -2, 1f, if (i == 0) 0 else 4, 0, if (i == 2) 0 else 4, 0))
        }
        body.addView(bar, ui.lpM(-1, -2, 0f, 0, 14, 0, 4))

        val shown = all.filter { filter == 0 || (filter == 1 && !it.lunar) || (filter == 2 && it.lunar) }
        val items = shown.map { Pair(it, Events.nextOccurrence(it, now)) }.sortedBy { it.second ?: Long.MAX_VALUE }
        if (items.isEmpty()) {
            body.addView(ui.txt(
                if (all.isEmpty()) "Chưa có sự kiện nào. Bấm \"Thêm sự kiện\" để đặt lịch họp, hạn đóng tiền, ngày giỗ, sinh nhật... và chọn báo trước bao nhiêu phút."
                else "Không có sự kiện nào trong mục này.", 14f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(16), ui.dp(4), ui.dp(8)) })
        }
        items.forEach { (e, occ) -> body.addView(card(e, occ, now), ui.lpM(-1, -2, 0f, 0, 10, 0, 0)) }

        // Nhạc chuông chung cho mọi sự kiện
        body.addView(ui.section("NHẠC CHUÔNG BÁO SỰ KIỆN"))
        body.addView(soundRow())
        body.addView(ui.action("Gửi thử thông báo", Pal.select) { sendTest(toEvent(newDraft()).copy(title = "Sự kiện thử")) }, ui.lpM(-1, ui.dp(46), 0f, 0, 10, 0, 0))
        body.addView(ui.action("Gửi thử sau 10 giây (khóa máy để xem)", Pal.select) { sendTest(toEvent(newDraft()).copy(title = "Sự kiện thử"), 10) }, ui.lpM(-1, ui.dp(46), 0f, 0, 8, 0, 0))
        body.addView(ui.txt("Âm lượng và kiểu rung: mở cài đặt thông báo của app.", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0) })
        body.addView(ui.txt("Mở cài đặt thông báo", 14f, Pal.blue, true).apply { setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8)); setOnClickListener { a.openNotificationSettings() } })
        scroll.addView(body)
        return scroll
    }

    // ================================================================ bảng lịch tháng

    private fun shiftMonth(delta: Int) {
        calMonth0 += delta
        if (calMonth0 < 0) { calMonth0 = 11; calYear-- } else if (calMonth0 > 11) { calMonth0 = 0; calYear++ }
        selDay = 0
        a.reload()
    }

    /** Các lần diễn ra của mọi sự kiện trong tháng đang xem: ngày trong tháng -> danh sách (sự kiện, thời điểm), sắp theo giờ. */
    private fun occurrencesInMonth(all: List<EventItem>): Map<Int, List<Pair<EventItem, Long>>> {
        val from = Dates.monthStart(calYear, calMonth0); val to = Dates.monthStart(calYear, calMonth0 + 1)
        val out = HashMap<Int, MutableList<Pair<EventItem, Long>>>()
        val cal = Calendar.getInstance()
        for (e in all) {
            var t = from; var guard = 0
            while (guard++ < 40) {
                val occ = Events.nextOccurrence(e, t) ?: break
                if (occ >= to) break
                cal.timeInMillis = occ
                out.getOrPut(cal.get(Calendar.DAY_OF_MONTH)) { mutableListOf() }.add(Pair(e, occ))
                t = occ + 1
            }
        }
        out.values.forEach { l -> l.sortBy { it.second } }
        return out
    }

    private fun calendarView(map: Map<Int, List<Pair<EventItem, Long>>>, now: Long): View {
        val box = ui.col()
        box.addView(ui.periodBar(Dates.two(calMonth0 + 1) + "/" + calYear, "", { shiftMonth(-1) }, { shiftMonth(1) }) {
            a.pickDate(Dates.monthStart(calYear, calMonth0)) { y, mo, _ -> calYear = y; calMonth0 = mo; selDay = 0; a.reload() }
        }, ui.lp(-1, ui.dp(44)))
        val wk = ui.row()
        listOf("T.2", "T.3", "T.4", "T.5", "T.6", "T.7", "CN").forEachIndexed { i, n ->
            val color = when (i) { 5 -> Pal.blue; 6 -> Pal.orange; else -> Color.WHITE }
            wk.addView(ui.txt(n, 13f, color, true).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(6), 0, ui.dp(6)); setBackgroundColor(Pal.panel) }, ui.lpM(0, -2, 1f, 2, 0, 2, 0))
        }
        box.addView(wk, ui.lpM(-1, -2, 0f, 0, 10, 0, 4))
        val first = Calendar.getInstance(); first.timeInMillis = Dates.monthStart(calYear, calMonth0)
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7                // thứ Hai = 0 ... Chủ nhật = 6
        val days = Dates.daysIn(calYear, calMonth0)
        val today = Dates.dayKey(now)
        val rows = (offset + days + 6) / 7
        var day = 1
        for (r in 0 until rows) {
            val line = ui.row()
            for (c in 0 until 7) {
                if (r * 7 + c < offset || day > days) line.addView(View(a), ui.lpM(0, ui.dp(54), 1f, 2, 2, 2, 2))
                else { line.addView(dayCell(day, c, map[day], today), ui.lpM(0, ui.dp(54), 1f, 2, 2, 2, 2)); day++ }
            }
            box.addView(line)
        }
        return box
    }

    /** Một ô ngày: số dương lịch, ngày âm nhỏ bên dưới (mùng 1 âm ghi "1/tháng") và chấm màu nếu có sự kiện. */
    private fun dayCell(d: Int, col: Int, evs: List<Pair<EventItem, Long>>?, today: Int): View {
        val key = calYear * 10000 + (calMonth0 + 1) * 100 + d
        val isToday = key == today; val sel = key == selDay
        val box = ui.col().apply {
            gravity = Gravity.CENTER
            background = when { sel -> ui.outline(Pal.select, Color.WHITE, 9, 2); isToday -> ui.outline(Pal.cell, Pal.blue, 9, 2); else -> ui.round(Pal.cell, 9) }
            setOnClickListener { selDay = if (sel) 0 else key; a.reload() }
        }
        val centered = { LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL } }
        val numColor = when (col) { 5 -> Pal.blue; 6 -> Pal.orange; else -> Color.WHITE }
        box.addView(ui.txt(d.toString(), 15f, numColor, true), centered())
        val l = LunarCalendar.toLunar(d, calMonth0 + 1, calYear)
        box.addView(ui.txt(if (l.day == 1) "1/${l.month}" else l.day.toString(), 9.5f, if (l.day == 1) Pal.orange else Pal.muted), centered())
        val dots = ui.row().apply { gravity = Gravity.CENTER }
        evs?.map { it.first.lunar }?.distinct()?.forEach { lunar ->
            dots.addView(View(a).apply { background = ui.dot(if (lunar) Pal.orange else Pal.blue) }, LinearLayout.LayoutParams(ui.dp(6), ui.dp(6)).apply { leftMargin = ui.dp(1); rightMargin = ui.dp(1) })
        }
        box.addView(dots, LinearLayout.LayoutParams(-2, ui.dp(8)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        return box
    }

    private fun legend(): View {
        val row = ui.row()
        fun item(color: Int, text: String) {
            row.addView(View(a).apply { background = ui.dot(color) }, LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)).apply { rightMargin = ui.dp(6) })
            row.addView(ui.txt(text, 12f, Pal.muted), LinearLayout.LayoutParams(-2, -2).apply { rightMargin = ui.dp(14) })
        }
        item(Pal.blue, "Dương lịch"); item(Pal.orange, "Âm lịch")
        row.addView(ui.txt("Số nhỏ dưới ngày là ngày âm", 12f, Pal.dim))
        return row
    }

    /** Dưới bảng lịch: sự kiện của ngày đang chọn, hoặc (chưa chọn ngày) vài sự kiện sắp tới. */
    private fun agenda(all: List<EventItem>, map: Map<Int, List<Pair<EventItem, Long>>>, now: Long): View {
        val box = ui.col()
        if (selDay != 0) {
            val dd = selDay % 100
            val ts = Dates.dayStart(calYear, calMonth0, dd)
            box.addView(ui.section("NGÀY " + Events.dateWithLunar(ts)))
            val list = map[dd] ?: emptyList()
            if (list.isEmpty()) box.addView(ui.txt("Không có sự kiện nào trong ngày này.", 14f, Pal.muted).apply { setPadding(ui.dp(4), 0, 0, ui.dp(6)) })
            list.forEach { (e, occ) -> box.addView(miniRow(e, occ, now), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }
            box.addView(ui.txt("＋ Thêm sự kiện vào ngày này", 14f, Pal.blue, true).apply {
                setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6)); setOnClickListener { draft = newDraft(ts); isNew = true; a.reload() }
            })
        } else {
            box.addView(ui.section("SỰ KIỆN SẮP TỚI"))
            val up = all.mapNotNull { e -> Events.nextOccurrence(e, now)?.let { Pair(e, it) } }.sortedBy { it.second }.take(4)
            if (up.isEmpty()) box.addView(ui.txt("Chưa có sự kiện sắp tới.", 14f, Pal.muted).apply { setPadding(ui.dp(4), 0, 0, ui.dp(6)) })
            up.forEach { (e, occ) -> box.addView(miniRow(e, occ, now), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }
        }
        return box
    }

    /** Chip đếm ngược "Còn N ngày nữa": cam khi còn chưa tới một ngày, xanh khi còn xa, xám khi đã tắt hoặc đã qua. */
    private fun countdownChip(e: EventItem, occ: Long?, now: Long): TextView {
        val text: String; val color: Int
        if (!e.enabled) { text = "Đã tắt"; color = Pal.muted }
        else if (occ == null || occ < now) { text = "Đã qua"; color = Pal.muted }
        else {
            text = Events.countdown(now, occ)
            color = if (occ - now < 2L * 24 * 60 * 60 * 1000) Pal.orange else Pal.blue
        }
        return chip(text, color)
    }

    /** Một dòng gọn trong phần "sự kiện sắp tới" / "sự kiện của ngày": ô ngày, tên + giờ, đếm ngược. Bấm để sửa. */
    private fun miniRow(e: EventItem, occ: Long, now: Long): View {
        val cal = Calendar.getInstance(); cal.timeInMillis = occ
        val d = cal.get(Calendar.DAY_OF_MONTH); val m = cal.get(Calendar.MONTH) + 1
        val accent = if (e.lunar) Pal.orange else Pal.blue
        val row = ui.row().apply {
            setPadding(ui.dp(10), ui.dp(8), ui.dp(12), ui.dp(8)); background = ui.round(Pal.panel, 14)
            alpha = if (e.enabled) 1f else 0.62f
            setOnClickListener { draft = fromEvent(e); isNew = false; a.reload() }
        }
        val dateBox = ui.col().apply { gravity = Gravity.CENTER; background = ui.outline(Pal.cell, accent, 10, 1) }
        dateBox.addView(ui.txt(d.toString(), 17f, accent, true), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        dateBox.addView(ui.txt("Th$m", 10.5f, Pal.muted), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        row.addView(dateBox, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
        val mid = ui.col()
        mid.addView(ui.txt(e.title, 15f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2))
        val sub = Dates.timeLabel(occ) + " · " + LunarCalendar.toLunar(d, m, cal.get(Calendar.YEAR)).label() +
            (if (e.lunar || e.repeat != Events.NONE) " · " + Events.repeatLabel(e) else "")
        mid.addView(ui.txt(sub, 12.5f, Pal.muted), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(2) })
        row.addView(mid, ui.lpM(0, -2, 1f, 12, 0, 8, 0))
        row.addView(countdownChip(e, occ, now), LinearLayout.LayoutParams(-2, -2))
        return row
    }

    /** Thẻ đầy đủ của một sự kiện trong danh sách quản lý. */
    private fun card(e: EventItem, occ: Long?, now: Long): View {
        val past = occ == null
        val card = ui.col().apply {
            setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(8)); background = ui.round(Pal.panel, 16)
            alpha = if (!e.enabled || past) 0.62f else 1f
            setOnClickListener { draft = fromEvent(e); isNew = false; a.reload() }
        }
        // Dòng 1: tên và đếm ngược
        val top = ui.row()
        top.addView(ui.txt(e.title, 16f, Color.WHITE, true), ui.lp(0, -2, 1f))
        top.addView(countdownChip(e, occ, now), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.dp(8) })
        card.addView(top)
        // Dòng 2: loại lịch và kiểu lặp
        val tags = ui.row().apply { setPadding(0, ui.dp(7), 0, 0) }
        tags.addView(chip(if (e.lunar) "Âm lịch ${e.day}/${e.month}" else "Dương lịch", if (e.lunar) Pal.orange else Pal.blue))
        tags.addView(chip(Events.repeatLabel(e), Pal.muted), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.dp(6) })
        card.addView(tags)
        // Dòng 3: lần tới
        val whenText = if (occ != null) "Lần tới: " + Events.dateWithLunar(occ) + " lúc " + Dates.timeLabel(occ)
            else "Đã qua: " + Events.dateWithLunar(Events.firstOccurrence(e)) + " lúc " + Dates.timeLabel(Events.firstOccurrence(e))
        card.addView(ui.txt(whenText, 13.5f, Color.WHITE).apply { setPadding(0, ui.dp(8), 0, 0) })
        if (e.note.isNotBlank()) card.addView(ui.txt(e.note, 13f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, 0) })
        // Dòng cuối: các mốc nhắc + nút chuông / sửa / xóa
        val foot = ui.row().apply { setPadding(0, ui.dp(6), 0, 0) }
        val sv = (if (e.sound) "chuông" else "") + (if (e.sound && e.vibrate) " + " else "") + (if (e.vibrate) "rung" else "")
        foot.addView(ui.txt("Nhắc: " + Events.offsetsSummary(e.offsets) + "  ·  " + (if (sv.isEmpty()) "im lặng" else sv), 12.5f, Pal.muted), ui.lp(0, -2, 1f))
        foot.addView(icon(if (e.enabled) R.drawable.ic_bell else R.drawable.ic_bell_off, if (e.enabled) "Tắt thông báo" else "Bật thông báo") { toggle(e) }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
        foot.addView(icon(R.drawable.ic_edit, "Sửa sự kiện") { draft = fromEvent(e); isNew = false; a.reload() }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
        foot.addView(icon(R.drawable.ic_trash, "Xóa sự kiện") { confirmDelete(e) }, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
        card.addView(foot)
        return card
    }

    private fun toggle(e: EventItem) {
        val n = e.copy(enabled = !e.enabled)
        Events.upsert(a, n); EventAlarms.schedule(a, n)
        if (n.enabled && !Reminder.allowed(a)) Reminder.ensurePermission(a, true)
        a.reload()
    }

    private fun confirmDelete(e: EventItem) {
        AlertDialog.Builder(a).setTitle("Xóa sự kiện?").setMessage("Bạn có chắc muốn xóa \"${e.title}\"?")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> EventAlarms.cancel(a, e.id); Events.delete(a, e.id); a.reload() }.show()
    }

    // ================================================================ nhạc chuông

    /** Hàng "Nhạc chuông: <tên> ›", bấm để chọn. */
    private fun soundRow(): View {
        val row = ui.row().apply {
            setPadding(ui.dp(14), ui.dp(13), ui.dp(14), ui.dp(13)); background = ui.round(Pal.panel, 14)
            setOnClickListener { chooseSound() }
        }
        row.addView(ui.txt("Nhạc chuông", 15f, Color.WHITE, true), ui.lp(0, -2, 1f))
        row.addView(ui.txt(EventSound.label(a) + "  ›", 14f, Pal.blue, true))
        return row
    }

    private fun chooseSound() {
        val items = arrayOf("Chuông dài của app (khoảng 30 giây)", "Chuông điện thoại mặc định", "Chuông báo thức mặc định", "Chọn bài khác trong máy…")
        AlertDialog.Builder(a).setTitle("Nhạc chuông báo sự kiện").setItems(items) { _, which ->
            if (which == EventSound.CUSTOM) a.pickRingtone()
            else { EventSound.set(a, which); toast("Đã đổi nhạc chuông. Bấm \"Gửi thử thông báo\" để nghe."); a.reload() }
        }.setNegativeButton("Hủy", null).show()
    }

    /**
     * Gửi thử một lần báo với đúng nhạc chuông / rung đang chọn. delaySec = 0: báo ngay (sự kiện bật chuông sẽ hiện màn hình báo toàn màn hình);
     * delaySec > 0: hẹn giờ để khóa máy rồi xem đúng cách báo thật.
     */
    private fun sendTest(e: EventItem, delaySec: Int = 0) {
        if (!Reminder.allowed(a)) { Reminder.ensurePermission(a, true); toast("Hãy cho phép thông báo cho Thu Chi (mở cài đặt thông báo bên dưới) rồi thử lại.") }
        else {
            try {
                if (delaySec > 0) { EventAlarms.scheduleTest(a, e, delaySec); toast("Đã hẹn sau $delaySec giây. Bấm nút nguồn khóa máy để xem màn hình báo.") }
                else { EventAlarms.showTest(a, e); toast(if (e.sound) "Đã báo thử." else "Đã gửi! Kéo thanh thông báo từ trên xuống để xem.") }
            } catch (ex: Exception) { toast("Không gửi được thông báo thử") }
        }
    }

    // ================================================================ bản nháp

    private fun newDraft(forDay: Long? = null): Draft {
        val c = Calendar.getInstance()
        // Mặc định: đầu giờ kế tiếp; thêm từ một ngày khác hôm nay trên bảng lịch thì lấy ngày đó lúc 08:00
        if (forDay != null && Dates.dayKey(forDay) != Dates.dayKey(c.timeInMillis)) { c.timeInMillis = forDay; c.set(Calendar.HOUR_OF_DAY, 8) }
        else c.add(Calendar.HOUR_OF_DAY, 1)
        val sy = c.get(Calendar.YEAR); val sm = c.get(Calendar.MONTH) + 1; val sd = c.get(Calendar.DAY_OF_MONTH)
        val l = LunarCalendar.toLunar(sd, sm, sy)
        return Draft(Events.newId(), "", "", false, sy, sm, sd, l.day, l.month, c.get(Calendar.HOUR_OF_DAY), 0, Events.NONE, mutableListOf(0, 15), true, true, true)
    }

    private fun fromEvent(e: EventItem): Draft {
        val c = Calendar.getInstance()
        var sy = c.get(Calendar.YEAR); var sm = c.get(Calendar.MONTH) + 1; var sd = c.get(Calendar.DAY_OF_MONTH)
        var ld: Int; var lm: Int
        if (e.lunar) { ld = e.day; lm = e.month }
        else { sy = e.year; sm = e.month; sd = e.day; val l = LunarCalendar.toLunar(sd, sm, sy); ld = l.day; lm = l.month }
        return Draft(e.id, e.title, e.note, e.lunar, sy, sm, sd, ld, lm, e.hour, e.minute, e.repeat, e.offsets.toMutableList(), e.sound, e.vibrate, e.enabled)
    }

    private fun toEvent(d: Draft): EventItem {
        val year = if (d.lunar) Calendar.getInstance().get(Calendar.YEAR) else d.sy
        return EventItem(d.id, d.title.trim(), d.note.trim(), d.lunar, year, if (d.lunar) d.lm else d.sm, if (d.lunar) d.ld else d.sd,
            d.hour, d.minute, if (d.lunar) Events.YEARLY else d.repeat, d.offsets.sorted(), d.sound, d.vibrate, d.enabled)
    }

    // ================================================================ trang thêm / sửa

    private fun label(s: String): TextView = ui.txt(s, 12.5f, Pal.muted, true).apply { setPadding(ui.dp(2), ui.dp(18), 0, ui.dp(6)) }

    private fun input(hint: String, init: String, multi: Boolean): EditText = EditText(a).apply {
        this.hint = hint; setText(init); setTextColor(Color.WHITE); setHintTextColor(Pal.muted)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or (if (multi) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
        if (multi) maxLines = 4
        background = ui.round(Pal.panel, 12); setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
    }

    private fun button(text: String): TextView = ui.txt(text, 16f, Color.WHITE, true).apply {
        background = ui.round(Pal.panel, 12); setPadding(ui.dp(14), ui.dp(13), ui.dp(14), ui.dp(13))
    }

    /** Hàng nút chọn (3 nút mỗi hàng), nút đang chọn tô xanh. */
    private fun chipGrid(items: List<Pair<String, Boolean>>, onTap: (Int) -> Unit): LinearLayout {
        val grid = ui.col()
        items.chunked(3).forEachIndexed { r, rowItems ->
            val row = ui.row()
            rowItems.forEachIndexed { c, (text, on) ->
                val i = r * 3 + c
                row.addView(ui.txt(text, 13.5f, if (on) Color.WHITE else Pal.muted, on).apply {
                    gravity = Gravity.CENTER; setPadding(ui.dp(4), ui.dp(11), ui.dp(4), ui.dp(11))
                    background = if (on) ui.round(Pal.blue, 10) else ui.outline(Pal.cell, Pal.line, 10, 1)
                    setOnClickListener { onTap(i) }
                }, ui.lpM(0, -2, 1f, 3, 3, 3, 3))
            }
            repeat(3 - rowItems.size) { row.addView(ui.gap(), ui.lpM(0, 1, 1f, 3, 0, 3, 0)) }   // giữ các nút thẳng cột ở hàng cuối
            grid.addView(row)
        }
        return grid
    }

    private fun editor(d: Draft): View {
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(4), ui.dp(18), ui.dp(28)) }

        // Tên và ghi chú
        body.addView(label("TÊN SỰ KIỆN"))
        val titleEt = input("Ví dụ: Họp nhóm, Đóng tiền điện, Giỗ ông", d.title, false)
        watch(titleEt) { d.title = it }
        body.addView(titleEt)
        body.addView(label("GHI CHÚ (KHÔNG BẮT BUỘC)"))
        val noteEt = input("Địa điểm, nội dung cần nhớ...", d.note, true)
        watch(noteEt) { d.note = it }
        body.addView(noteEt)

        // Loại lịch
        body.addView(label("LOẠI LỊCH"))
        val kindBox = ui.col()
        val dateBox = ui.col()
        val repeatBox = ui.col()
        val timeBtn = button("")
        fun renderTime() { timeBtn.text = Dates.two(d.hour) + ":" + Dates.two(d.minute) }

        fun draftEvent(): EventItem = toEvent(d)

        fun renderDate() {
            dateBox.removeAllViews()
            if (!d.lunar) {
                val ts = Dates.dayStart(d.sy, d.sm - 1, d.sd)
                dateBox.addView(button(Dates.dayLabel(ts)).apply { setOnClickListener { a.pickDate(ts) { y, mo, dd -> d.sy = y; d.sm = mo + 1; d.sd = dd; renderDate() } } })
                dateBox.addView(ui.txt("Âm lịch: " + LunarCalendar.toLunar(d.sd, d.sm, d.sy).label(), 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(6), 0, 0) })
            } else {
                val row = ui.row()
                row.addView(button("Ngày ${d.ld}").apply { gravity = Gravity.CENTER; setOnClickListener {
                    AlertDialog.Builder(a).setTitle("Ngày âm lịch").setItems(Array(30) { "Ngày ${it + 1}" }) { _, w -> d.ld = w + 1; renderDate() }.show()
                } }, ui.lp(0, -2, 1f))
                row.addView(ui.gap(), ui.lp(ui.dp(10), 1))
                row.addView(button("Tháng ${d.lm}").apply { gravity = Gravity.CENTER; setOnClickListener {
                    AlertDialog.Builder(a).setTitle("Tháng âm lịch").setItems(Array(12) { "Tháng ${it + 1}" }) { _, w -> d.lm = w + 1; renderDate() }.show()
                } }, ui.lp(0, -2, 1f))
                dateBox.addView(row)
                val next = Events.nextOccurrence(draftEvent(), System.currentTimeMillis())
                dateBox.addView(ui.txt((if (next != null) "Lần tới rơi vào ngày dương " + Dates.dayLabel(next) + ". " else "") +
                    "Tự lặp lại mỗi năm theo âm lịch." + (if (d.ld == 30) " Tháng nào chỉ có 29 ngày thì nhắc vào ngày 29." else ""), 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(6), 0, 0) })
            }
        }

        fun renderRepeat() {
            repeatBox.removeAllViews()
            if (d.lunar) return
            repeatBox.addView(label("LẶP LẠI"))
            repeatBox.addView(chipGrid(REPEATS.map { it.second to (it.first == d.repeat) }) { i -> d.repeat = REPEATS[i].first; renderRepeat() })
        }

        fun renderKind() {
            kindBox.removeAllViews()
            kindBox.addView(ui.tabs(listOf("Dương lịch", "Âm lịch"), if (d.lunar) 1 else 0, listOf(Pal.blue, Pal.orange)) { i ->
                val toLunar = i == 1
                if (toLunar != d.lunar) {
                    // Đổi sang âm lịch: lấy ngày âm của ngày dương đang chọn, để người dùng không phải chọn lại từ đầu
                    if (toLunar) { val l = LunarCalendar.toLunar(d.sd, d.sm, d.sy); d.ld = l.day; d.lm = l.month }
                    d.lunar = toLunar
                    renderKind(); renderDate(); renderRepeat()
                }
            })
        }
        renderKind(); renderDate(); renderRepeat(); renderTime()
        body.addView(kindBox)
        body.addView(label("NGÀY"))
        body.addView(dateBox)
        body.addView(label("GIỜ"))
        timeBtn.setOnClickListener { a.pickTime(d.hour, d.minute) { h, m -> d.hour = h; d.minute = m; renderTime(); renderDate() } }
        body.addView(timeBtn)
        body.addView(repeatBox)

        // Các mốc nhắc trước giờ
        body.addView(label("NHẮC TRƯỚC GIỜ DIỄN RA (CHỌN NHIỀU MỐC)"))
        val offBox = ui.col()
        val offSummary = ui.txt("", 12.5f, Pal.muted).apply { setPadding(ui.dp(4), ui.dp(6), 0, 0) }
        fun renderOffsets() {
            offBox.removeAllViews()
            val values = (PRESETS + d.offsets.filter { it !in PRESETS }).distinct().sortedWith(compareBy<Int>({ it !in PRESETS }, { it }))
            val labels = values.map { Events.offsetLabel(it) to (it in d.offsets) } + ("＋ Tùy chọn" to false)
            offBox.addView(chipGrid(labels) { i ->
                if (i == values.size) {
                    askCustomOffset { m ->
                        if (m in d.offsets) toast("Mốc này đã có rồi")
                        else if (d.offsets.size >= Events.MAX_OFFSETS) toast("Tối đa ${Events.MAX_OFFSETS} mốc nhắc cho một sự kiện")
                        else { d.offsets.add(m); renderOffsets() }
                    }
                } else {
                    val v = values[i]
                    if (v in d.offsets) { if (d.offsets.size <= 1) toast("Cần giữ ít nhất một mốc nhắc") else { d.offsets.remove(v); renderOffsets() } }
                    else if (d.offsets.size >= Events.MAX_OFFSETS) toast("Tối đa ${Events.MAX_OFFSETS} mốc nhắc cho một sự kiện")
                    else { d.offsets.add(v); renderOffsets() }
                }
            })
            offSummary.text = "Sẽ nhắc: " + Events.offsetsSummary(d.offsets)
        }
        renderOffsets()
        body.addView(offBox)
        body.addView(offSummary)

        // Chuông và rung
        body.addView(label("ÂM THANH"))
        val sound = Switch(a).apply { text = "Phát chuông"; setTextColor(Color.WHITE); isChecked = d.sound; setPadding(0, ui.dp(8), 0, ui.dp(8)); setOnCheckedChangeListener { _, v -> d.sound = v } }
        val vib = Switch(a).apply { text = "Rung"; setTextColor(Color.WHITE); isChecked = d.vibrate; setPadding(0, ui.dp(8), 0, ui.dp(8)); setOnCheckedChangeListener { _, v -> d.vibrate = v } }
        body.addView(sound); body.addView(vib)
        body.addView(soundRow(), ui.lpM(-1, -2, 0f, 0, 6, 0, 0))
        body.addView(ui.action("Gửi thử thông báo", Pal.select) {
            sendTest(toEvent(d).copy(title = if (d.title.isBlank()) "Sự kiện thử" else d.title.trim()))
        }, ui.lpM(-1, ui.dp(46), 0f, 0, 10, 0, 0))
        body.addView(ui.action("Gửi thử sau 10 giây (khóa máy để xem)", Pal.select) {
            sendTest(toEvent(d).copy(title = if (d.title.isBlank()) "Sự kiện thử" else d.title.trim()), 10)
        }, ui.lpM(-1, ui.dp(46), 0f, 0, 8, 0, 0))
        body.addView(ui.txt("Mở cài đặt thông báo (âm lượng, kiểu rung)", 13.5f, Pal.blue, true).apply {
            setPadding(ui.dp(4), ui.dp(12), ui.dp(4), ui.dp(4)); setOnClickListener { a.openNotificationSettings() }
        })

        // Lưu / Hủy
        val buttons = ui.row()
        buttons.addView(ui.action("Hủy", Pal.select) { draft = null; a.reload() }, ui.lp(0, ui.dp(50), 1f))
        buttons.addView(ui.gap(), ui.lp(ui.dp(10), 1))
        buttons.addView(ui.action(if (isNew) "Lưu sự kiện" else "Lưu thay đổi", Pal.green) { save(d, titleEt) }, ui.lp(0, ui.dp(50), 1.6f))
        body.addView(buttons, ui.lpM(-1, -2, 0f, 0, 22, 0, 0))

        scroll.addView(body)
        return scroll
    }

    private fun save(d: Draft, titleEt: EditText) {
        if (d.title.isBlank()) { titleEt.error = "Hãy nhập tên sự kiện"; titleEt.requestFocus(); return }
        val e = toEvent(d)
        val now = System.currentTimeMillis()
        val fires = Events.nextFires(e, now)
        Events.upsert(a, e)
        EventAlarms.schedule(a, e)
        draft = null
        Events.nextOccurrence(e, now)?.let { occ ->          // bảng lịch nhảy tới ngày của sự kiện vừa lưu
            val c = Calendar.getInstance(); c.timeInMillis = occ
            calYear = c.get(Calendar.YEAR); calMonth0 = c.get(Calendar.MONTH); selDay = Dates.dayKey(occ)
        }
        if (e.enabled && !Reminder.allowed(a)) Reminder.ensurePermission(a, true)
        toast(when {
            !e.enabled -> "Đã lưu. Sự kiện đang tắt thông báo."
            fires.isEmpty() -> "Đã lưu, nhưng sự kiện đã qua (hoặc các mốc nhắc đã qua giờ) nên sẽ không có thông báo nào."
            else -> "Đã lưu. Thông báo đầu tiên lúc " + Dates.stamp(fires[0].second) + "."
        })
        a.reload()
    }

    /** Hộp chọn mốc nhắc tùy ý: một số và đơn vị phút / giờ / ngày. */
    private fun askCustomOffset(onAdd: (Int) -> Unit) {
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        val num = EditText(a).apply { hint = "Số"; setText("45"); inputType = InputType.TYPE_CLASS_NUMBER; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        box.addView(num)
        val mult = intArrayOf(1, 60, 1440)
        val names = listOf("phút", "giờ", "ngày")
        var unit = 0
        val unitBox = ui.col()
        fun renderUnit() {
            unitBox.removeAllViews()
            unitBox.addView(chipGrid(names.mapIndexed { i, n -> n to (i == unit) }) { i -> unit = i; renderUnit() })
        }
        renderUnit()
        box.addView(unitBox, ui.lpM(-1, -2, 0f, 0, 8, 0, 0))
        box.addView(ui.txt("Nhắc trước giờ diễn ra khoảng thời gian này.", 12.5f, Pal.muted).apply { setPadding(0, ui.dp(8), 0, 0) })
        val dialog = AlertDialog.Builder(a).setTitle("Nhắc trước bao lâu?").setView(box).setNeutralButton("Hủy", null).setPositiveButton("Thêm", null).create()
        dialog.setOnShowListener {
            num.requestFocus(); num.setSelection(num.text.length)
            dialog.getButton(-1).setOnClickListener {
                val n = num.text.toString().trim().toIntOrNull()
                val minutes = if (n == null) 0L else n.toLong() * mult[unit]
                if (n == null || n <= 0) { num.error = "Nhập số lớn hơn 0"; num.requestFocus() }
                else if (minutes > Events.MAX_OFFSET) { num.error = "Tối đa 365 ngày" ; num.requestFocus() }
                else { dialog.dismiss(); onAdd(minutes.toInt()) }
            }
        }
        dialog.show()
    }
}
