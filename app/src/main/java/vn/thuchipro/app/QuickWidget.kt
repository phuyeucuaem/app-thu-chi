package vn.thuchipro.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Widget "nhập nhanh" cho MỘT mục (ví dụ: Đi chợ). Mỗi widget được gắn với một mục nhập nhanh;
 * chạm vào widget mở thẳng hộp nhập tiền của mục đó. Tạo từ nút "Widget" ở thẻ mục trong app.
 */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { val list = Store.all(context); ids.forEach { update(context, manager, it, list) } }
    override fun onDeleted(context: Context, ids: IntArray) { ids.forEach { ShortcutStore.unbindWidget(context, it) } }

    companion object {
        private val GREEN = 0xFF35CD80.toInt()
        private val RED = 0xFFF55B5B.toInt()
        private val MUTED = 0xFFA0AABA.toInt()

        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, QuickWidget::class.java))
            if (ids.isEmpty()) return
            val list = Store.all(c)
            ids.forEach { update(c, m, it, list) }
        }

        private fun update(c: Context, m: AppWidgetManager, id: Int, entries: List<Entry>) {
            // Widget mới ghim xong chưa có mục: nhận mục đang chờ (đặt khi bấm nút "Widget" trong app)
            var sid = ShortcutStore.widgetShortcut(c, id)
            if (sid == null) {
                val p = ShortcutStore.takePending(c)
                if (p != null) { ShortcutStore.bindWidget(c, id, p); sid = p }
            }
            val s = if (sid != null) ShortcutStore.find(c, sid) else null
            val v = RemoteViews(c.packageName, R.layout.widget_quick)
            if (s == null) {
                v.setTextViewText(R.id.quick_name, if (sid == null) "Chưa chọn mục" else "Mục đã bị xóa")
                v.setTextColor(R.id.quick_name, MUTED)
                v.setTextViewText(R.id.quick_info, "Mở app > Nhập vào > Widget")
                v.setTextViewText(R.id.quick_plus, "")
                v.setOnClickPendingIntent(R.id.quick_root, open(c, null, id))
            } else {
                val color = if (s.type == "THU") GREEN else RED
                v.setTextViewText(R.id.quick_name, s.name)
                v.setTextColor(R.id.quick_name, 0xFFFFFFFF.toInt())
                val spent = ShortcutStore.spent(entries, s)
                v.setTextViewText(R.id.quick_info, ShortcutStore.shortText(s, spent))
                v.setTextColor(R.id.quick_info, ShortcutStore.progressColor(s, spent))
                v.setTextViewText(R.id.quick_plus, if (s.type == "THU") "＋" else "－")
                v.setTextColor(R.id.quick_plus, color)
                v.setOnClickPendingIntent(R.id.quick_root, open(c, s, id))
            }
            m.updateAppWidget(id, v)
        }

        // Mỗi widget dùng một requestCode riêng (cộng 100000 để không trùng 101/102 của widget chính),
        // nếu không các widget sẽ dùng chung một PendingIntent và mở nhầm mục.
        private fun open(c: Context, s: Shortcut?, widgetId: Int): PendingIntent {
            val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (s != null) { i.putExtra("quick_type", s.type); i.putExtra("quick_category", s.name) }
            return PendingIntent.getActivity(c, 100000 + widgetId, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
