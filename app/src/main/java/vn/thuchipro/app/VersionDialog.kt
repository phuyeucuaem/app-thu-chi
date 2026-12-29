package vn.thuchipro.app

import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.widget.ScrollView

/** Hộp thoại "Lịch sử phiên bản": từng bản (mới nhất trước) đã cập nhật gì. Dữ liệu ở [VersionLog]. */
class VersionDialog(private val a: MainActivity, private val ui: Ui) {
    fun view(): View {
        val scroll = ScrollView(a)
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(4)) }
        for ((i, v) in VersionLog.items.withIndex()) {
            val head = "v${v.version} - ${v.title}"
            box.addView(ui.txt(head, 16f, Color.WHITE, true).apply { setPadding(0, ui.dp(if (i == 0) 4 else 16), 0, 0) })
            val meta = listOf(if (v.version == AppInfo.VERSION) "Bản đang dùng" else "", v.date).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotEmpty()) box.addView(ui.txt(meta, 12f, if (v.version == AppInfo.VERSION) Pal.blue else Pal.dim).apply { setPadding(0, ui.dp(2), 0, 0) })
            for (c in v.changes) box.addView(ui.txt("• $c", 13.5f, Pal.muted).apply { setPadding(0, ui.dp(4), 0, 0) })
        }
        scroll.addView(box)
        return scroll
    }

    fun show() { AlertDialog.Builder(a).setTitle("Lịch sử phiên bản").setView(view()).setPositiveButton("Đóng", null).show() }
}
