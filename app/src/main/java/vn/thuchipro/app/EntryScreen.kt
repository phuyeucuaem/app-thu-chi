package vn.thuchipro.app

import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** Tab "Nhập vào": số dư, nút THU / CHI, các mục nhập nhanh (kèm mục tiêu và widget) và giao dịch gần đây. */
class EntryScreen(private val a: MainActivity, private val ui: Ui) {

    fun build(): View {
        val entries = Store.all(a)   // đọc dữ liệu một lần cho cả màn hình
        val scroll = ScrollView(a)
        val body = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(24)) }

        // Thẻ số dư
        val totalIn = entries.filter { it.type == "THU" }.sumOf { it.amount }
        val totalOut = entries.filter { it.type == "CHI" }.sumOf { it.amount }
        val balance = totalIn - totalOut
        val card = ui.col().apply { setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16)); background = ui.round(Pal.panel, 18) }
        card.addView(ui.txt("SỐ DƯ HIỆN TẠI", 12f, Pal.muted))
        card.addView(ui.txt(Store.money(balance), 29f, if (balance >= 0) Pal.green else Pal.red, true).apply { setPadding(0, ui.dp(6), 0, ui.dp(12)) })
        val sums = ui.row()
        sums.addView(ui.txt("↑ Thu\n${Store.money(totalIn)}", 14f, Pal.green), ui.lp(0, -2, 1f))
        sums.addView(ui.txt("↓ Chi\n${Store.money(totalOut)}", 14f, Pal.red), ui.lp(0, -2, 1f))
        card.addView(sums)
        body.addView(card)

        // Hai nút THU / CHI
        val actions = ui.row().apply { setPadding(0, ui.dp(14), 0, 0) }
        actions.addView(ui.action("＋  THU", Pal.green) { a.showEntry("THU") }, ui.lp(0, ui.dp(56), 1f))
        actions.addView(ui.gap(), ui.lp(ui.dp(10), 1))
        actions.addView(ui.action("－  CHI", Pal.red) { a.showEntry("CHI") }, ui.lp(0, ui.dp(56), 1f))
        body.addView(actions)

        // Mục nhập nhanh
        val head = ui.row().apply { setPadding(0, ui.dp(18), 0, ui.dp(4)) }
        head.addView(ui.txt("MỤC NHẬP NHANH", 15f, Color.WHITE, true), ui.lp(0, -2, 1f))
        head.addView(ui.pill("＋ Thêm mục", Pal.blue) { a.editShortcut(null) })
        body.addView(head)
        body.addView(ui.note("Chạm vào một mục để nhập nhanh. Nút Widget đặt mục đó ra màn hình chính."))
        val shortcuts = ShortcutStore.all(a)
        if (shortcuts.isEmpty()) {
            body.addView(ui.txt("Chưa có mục nào. Bấm \"＋ Thêm mục\" để tạo, ví dụ: Đi chợ, Xăng xe, Tiền điện, Lương...", 13.5f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(8)) })
        }
        shortcuts.forEach { s -> body.addView(shortcutCard(s, ShortcutStore.spent(entries, s)), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }

        // Giao dịch gần đây
        body.addView(ui.section("GIAO DỊCH GẦN ĐÂY"))
        if (entries.isEmpty()) body.addView(ui.txt("Chưa có giao dịch. Nhấn THU hoặc CHI để bắt đầu.", 14f, Pal.muted).apply { setPadding(0, ui.dp(8), 0, ui.dp(8)) })
        entries.take(30).forEach { e -> body.addView(Rows.entry(a, ui, e, true), ui.lpM(-1, -2, 0f, 0, 0, 0, 8)) }
        if (entries.size > 30) body.addView(ui.txt("Xem đầy đủ theo ngày ở mục Lịch.", 12f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, 0) })

        scroll.addView(body)
        return scroll
    }

    private fun shortcutCard(s: Shortcut, spent: Long): LinearLayout {
        val box = ui.col().apply { setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); background = ui.round(Pal.panel, 14) }
        val top = ui.row()
        val tag = if (s.type == "THU") "THU" else "CHI"
        val tagColor = if (s.type == "THU") Pal.green else Pal.red
        top.addView(ui.txt(s.name, 16f, Color.WHITE, true), ui.lp(0, -2, 1f))
        top.addView(ui.txt(tag, 11f, tagColor, true).apply { setPadding(0, 0, ui.dp(10), 0) })
        top.addView(ui.pill("Widget", Pal.line) { a.pinWidget(s) })
        top.addView(ui.gap(), ui.lp(ui.dp(6), 1))
        top.addView(ui.pill("Sửa", Pal.line) { a.editShortcut(s) })
        box.addView(top)
        box.addView(ui.txt(ShortcutStore.progressText(s, spent), 12.5f, ShortcutStore.progressColor(s, spent)).apply { setPadding(0, ui.dp(8), 0, 0) })
        if (s.goal > 0) {
            val pct = (spent * 100 / s.goal).coerceAtMost(100L).toInt()
            box.addView(ui.progress(pct, ShortcutStore.progressColor(s, spent)), ui.lpM(-1, -2, 0f, 0, 6, 0, 0))
            if (s.type == "CHI" && spent > s.goal) box.addView(ui.txt("Vượt mục tiêu ${Store.money(spent - s.goal)}", 12f, Pal.red, true).apply { setPadding(0, ui.dp(4), 0, 0) })
        }
        box.setOnClickListener { a.showEntry(s.type, s.name) }
        return box
    }
}
