package vn.thuchipro.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Widget "Sự kiện sắp tới": các sự kiện gần nhất (đang bật nhắc) kèm giờ, ngày âm lịch và đếm ngược.
 * Số dòng hiện ra tự theo chiều cao widget. Bấm vào widget mở mục Sự kiện, bấm dấu + mở thẳng trang thêm sự kiện.
 *
 * Nội dung phụ thuộc thời gian nên ngoài việc làm mới khi dữ liệu đổi ([refresh] được gọi từ [Events.save] và các chỗ liên quan),
 * widget tự hẹn một lần làm mới kế tiếp ([nextTick]): đúng lúc sự kiện đầu tiên qua, lúc sang ngày mới, và dày hơn khi sắp tới giờ.
 */
class EventWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { refresh(context) }

    /** Người dùng kéo to / nhỏ widget: tính lại số dòng. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) { refresh(context) }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TICK) refresh(context)
    }

    /** Xóa widget cuối cùng khỏi màn hình: bỏ hẹn giờ làm mới. */
    override fun onDisabled(context: Context) { cancelTick(context) }

    /** Một dòng hiển thị (đã dựng sẵn chữ) để dễ kiểm thử. */
    class Row(val day: String, val month: String, val title: String, val sub: String, val left: String, val today: Boolean, val soon: Boolean)

    companion object {
        const val ACTION_TICK = "vn.thuchipro.app.EVENT_WIDGET_TICK"
        const val MAX_ROWS = 5
        private const val DEFAULT_ROWS = 2
        private const val HOUR = 3_600_000L
        private const val DAY = 24 * HOUR
        private val ORANGE = 0xFFFFAA3C.toInt()
        private val BLUE = 0xFF4DA6E8.toInt()
        private val WHITE = 0xFFFFFFFF.toInt()
        private val MUTED = 0xFFA0AABA.toInt()
        private val DARK = 0xFF1B212E.toInt()

        private val ROW = intArrayOf(R.id.ew_row_1, R.id.ew_row_2, R.id.ew_row_3, R.id.ew_row_4, R.id.ew_row_5)
        private val BOX = intArrayOf(R.id.ew_box_1, R.id.ew_box_2, R.id.ew_box_3, R.id.ew_box_4, R.id.ew_box_5)
        private val DAY_ID = intArrayOf(R.id.ew_day_1, R.id.ew_day_2, R.id.ew_day_3, R.id.ew_day_4, R.id.ew_day_5)
        private val MON_ID = intArrayOf(R.id.ew_mon_1, R.id.ew_mon_2, R.id.ew_mon_3, R.id.ew_mon_4, R.id.ew_mon_5)
        private val TITLE = intArrayOf(R.id.ew_title_1, R.id.ew_title_2, R.id.ew_title_3, R.id.ew_title_4, R.id.ew_title_5)
        private val SUB = intArrayOf(R.id.ew_sub_1, R.id.ew_sub_2, R.id.ew_sub_3, R.id.ew_sub_4, R.id.ew_sub_5)
        private val LEFT = intArrayOf(R.id.ew_left_1, R.id.ew_left_2, R.id.ew_left_3, R.id.ew_left_4, R.id.ew_left_5)

        // ------------------------------------------------------------ chọn và dựng dữ liệu (thuần, không đụng tới Android)

        /** Các sự kiện đang bật nhắc, theo thứ tự diễn ra kế tiếp (kể cả sự kiện đang tới đúng lúc [now]). */
        fun upcoming(list: List<EventItem>, now: Long, max: Int = MAX_ROWS): List<Pair<EventItem, Long>> =
            list.filter { it.enabled }.mapNotNull { e -> Events.nextOccurrence(e, now)?.let { Pair(e, it) } }.sortedBy { it.second }.take(max)

        /** Số dòng vừa với chiều cao widget (dp): đệm 16 + tiêu đề 24, mỗi dòng 35. Chưa biết chiều cao thì hiện 2 dòng. */
        fun rowsFor(heightDp: Int): Int = if (heightDp <= 0) DEFAULT_ROWS else ((heightDp - 40 + 3) / 35).coerceIn(1, MAX_ROWS)

        fun rowOf(e: EventItem, occ: Long, now: Long): Row {
            val cal = Calendar.getInstance(); cal.timeInMillis = occ
            val d = cal.get(Calendar.DAY_OF_MONTH); val m = cal.get(Calendar.MONTH) + 1; val y = cal.get(Calendar.YEAR)
            val sub = Dates.timeLabel(occ) + " · " + LunarCalendar.toLunar(d, m, y).label() + (if (e.lunar) " · hằng năm" else "")
            return Row(d.toString(), "Th$m", e.title, sub, Events.countdown(now, occ).removePrefix("Còn "),
                Dates.dayKey(occ) == Dates.dayKey(now), occ - now < 2 * DAY)
        }

        /** "T7 27/12 · 18/11 ÂL" cho góc phải tiêu đề. */
        fun todayLabel(now: Long): String {
            val c = Calendar.getInstance(); c.timeInMillis = now
            val dow = c.get(Calendar.DAY_OF_WEEK)
            val d = c.get(Calendar.DAY_OF_MONTH); val m = c.get(Calendar.MONTH) + 1
            return (if (dow == Calendar.SUNDAY) "CN" else "T$dow") + " " + Dates.two(d) + "/" + Dates.two(m) +
                " · " + LunarCalendar.toLunar(d, m, c.get(Calendar.YEAR)).label()
        }

        /**
         * Lúc làm mới kế tiếp: sớm nhất trong (sang ngày mới, ngay sau khi sự kiện đầu tiên diễn ra, và một nhịp đếm ngược —
         * 5 phút khi còn dưới 1 giờ, 30 phút khi còn dưới 1 ngày). Luôn cách [now] ít nhất 1 giây.
         */
        fun nextTick(now: Long, first: Long?): Long {
            var t = Dates.startOfDay(now) + DAY + 1000
            if (first != null) {
                t = minOf(t, first + 1000)
                val left = first - now
                if (left in 0 until HOUR) t = minOf(t, now + 5 * 60_000L)
                else if (left in 0 until DAY) t = minOf(t, now + 30 * 60_000L)
            }
            return maxOf(t, now + 1000)
        }

        // ------------------------------------------------------------ vẽ lên màn hình chính

        /** Vẽ lại mọi widget đang có trên màn hình chính, rồi hẹn lần làm mới kế tiếp. Không làm hỏng luồng gọi nếu có lỗi. */
        fun refresh(c: Context, now: Long = System.currentTimeMillis()) {
            try {
                val m = AppWidgetManager.getInstance(c)
                val ids = m.getAppWidgetIds(ComponentName(c, EventWidget::class.java))
                if (ids.isEmpty()) return
                val ups = upcoming(Events.all(c), now)
                ids.forEach { update(c, m, it, ups, now) }
                scheduleTick(c, nextTick(now, ups.firstOrNull()?.second))
            } catch (e: Exception) { }
        }

        private fun update(c: Context, m: AppWidgetManager, id: Int, ups: List<Pair<EventItem, Long>>, now: Long) {
            val v = RemoteViews(c.packageName, R.layout.widget_events)
            val h = try { m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) } catch (e: Exception) { 0 }
            val shown = ups.take(rowsFor(h))

            v.setTextViewText(R.id.ew_today, todayLabel(now))
            v.setViewVisibility(R.id.ew_empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
            for (i in 0 until MAX_ROWS) {
                val p = shown.getOrNull(i)
                if (p == null) { v.setViewVisibility(ROW[i], View.GONE); continue }
                val r = rowOf(p.first, p.second, now)
                v.setViewVisibility(ROW[i], View.VISIBLE)
                v.setTextViewText(DAY_ID[i], r.day); v.setTextViewText(MON_ID[i], r.month)
                v.setInt(BOX[i], "setBackgroundResource", if (r.today) R.drawable.widget_date_box_today else R.drawable.widget_date_box)
                v.setTextColor(DAY_ID[i], if (r.today) DARK else WHITE)
                v.setTextColor(MON_ID[i], if (r.today) DARK else MUTED)
                v.setTextViewText(TITLE[i], r.title); v.setTextViewText(SUB[i], r.sub)
                v.setTextViewText(LEFT[i], r.left); v.setTextColor(LEFT[i], if (r.soon) ORANGE else BLUE)
                v.setOnClickPendingIntent(ROW[i], open(c, "1", 201))
            }
            val openAll = open(c, "1", 201)
            v.setOnClickPendingIntent(R.id.ew_root, openAll)
            v.setOnClickPendingIntent(R.id.ew_head, openAll)
            v.setOnClickPendingIntent(R.id.ew_empty, openAll)
            v.setOnClickPendingIntent(R.id.ew_add, open(c, "new", 202))
            m.updateAppWidget(id, v)
        }

        /** Mở app vào mục Sự kiện ([what] = "1") hoặc thẳng trang thêm sự kiện ([what] = "new"). */
        private fun open(c: Context, what: String, code: Int): PendingIntent {
            val i = Intent(c, MainActivity::class.java).putExtra(EventAlarms.EXTRA_OPEN, what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun tickIntent(c: Context, flag: Int): PendingIntent? =
            PendingIntent.getBroadcast(c, 7310, Intent(c, EventWidget::class.java).setAction(ACTION_TICK), flag or PendingIntent.FLAG_IMMUTABLE)

        /** Hẹn giờ thường (không cần quyền báo thức chính xác, trễ vài phút cũng không sao). */
        private fun scheduleTick(c: Context, t: Long) {
            try {
                val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.set(AlarmManager.RTC, t, tickIntent(c, PendingIntent.FLAG_UPDATE_CURRENT)!!)
            } catch (e: Exception) { }
        }

        private fun cancelTick(c: Context) {
            try {
                val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val pi = tickIntent(c, PendingIntent.FLAG_NO_CREATE) ?: return
                am.cancel(pi); pi.cancel()
            } catch (e: Exception) { }
        }
    }
}
