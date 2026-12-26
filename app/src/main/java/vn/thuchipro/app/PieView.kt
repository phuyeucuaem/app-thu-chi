package vn.thuchipro.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * Biểu đồ tròn rỗng giữa (donut). values là số tiền từng nhóm, colors là màu tương ứng (dùng lặp lại nếu thiếu).
 * Vẽ bằng các cung dày có khe hở giữa các miếng, nên giữa biểu đồ trong suốt và nền cực quang hiện xuyên qua.
 */
class PieView(ctx: Context, private val values: List<Long>, private val colors: IntArray) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val total = values.sum().toFloat()
        if (total <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 2f
        if (r <= 0f) return
        val thick = r * 0.44f                    // lỗ giữa có bán kính 0,56 r như trước
        val mid = r - thick / 2f
        rect.set(cx - mid, cy - mid, cx + mid, cy + mid)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = thick
        val gap = if (values.size > 1) 1.8f else 0f       // khe hở giữa các miếng (độ)
        var start = -90f
        values.forEachIndexed { i, v ->
            val sweep = 360f * v.toFloat() / total
            val s = if (sweep > gap * 2.5f) sweep - gap else sweep
            paint.color = colors[i % colors.size]
            canvas.drawArc(rect, start + (sweep - s) / 2f, s, false, paint)
            start += sweep
        }
    }
}
