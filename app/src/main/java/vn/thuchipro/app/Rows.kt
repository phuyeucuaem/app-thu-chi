package vn.thuchipro.app

import android.graphics.Color
import android.widget.ImageView
import android.widget.LinearLayout

/** Một dòng giao dịch có nút sửa (bút chì) và thùng rác đỏ để sửa / xóa khoản ghi nhầm. Dùng ở tab Nhập vào và tab Lịch. */
object Rows {
    fun entry(a: MainActivity, ui: Ui, e: Entry, fullDate: Boolean): LinearLayout {
        val row = ui.col().apply { setPadding(ui.dp(13), ui.dp(10), ui.dp(13), ui.dp(10)); background = ui.round(Pal.panel, 12) }
        val line = ui.row()
        val left = ui.col()
        left.addView(ui.txt(e.category, 15f, Color.WHITE, true))
        val when_ = if (fullDate) "${Dates.dayLabel(e.time)} ${Dates.timeLabel(e.time)}" else Dates.timeLabel(e.time)
        left.addView(ui.txt((if (e.note.isBlank()) "" else e.note + " · ") + when_, 12f, Pal.muted))
        line.addView(left, ui.lp(0, -2, 1f))
        val thu = e.type == "THU"
        line.addView(ui.txt((if (thu) "+ " else "− ") + Store.money(e.amount), 15f, if (thu) Pal.green else Pal.red, true))
        // Nút sửa (bút chì xanh) nằm cạnh thùng rác đỏ
        val edit = ImageView(a).apply {
            setImageResource(R.drawable.ic_edit); setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8))
            contentDescription = "Sửa khoản này"; setOnClickListener { a.showEntry(e.type, e) }
        }
        line.addView(edit, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)).apply { leftMargin = ui.dp(4) })
        val trash = ImageView(a).apply {
            setImageResource(R.drawable.ic_trash); setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8))
            contentDescription = "Xóa khoản này"; setOnClickListener { a.confirmDelete(e) }
        }
        line.addView(trash, LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)).apply { leftMargin = ui.dp(2) })
        row.addView(line)
        row.setOnLongClickListener { a.confirmDelete(e); true }
        return row
    }
}
