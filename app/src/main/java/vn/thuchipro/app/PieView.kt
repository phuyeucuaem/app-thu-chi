package vn.thuchipro.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** Biểu đồ tròn rỗng giữa (donut). values là số tiền từng nhóm, colors là màu tương ứng (dùng lặp lại nếu thiếu). */
class PieView(ctx: Context, private val values: List<Long>, private val colors: IntArray, private val gapColor: Int) : View(ctx) {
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
        rect.set(cx - r, cy - r, cx + r, cy + r)

        paint.style = Paint.Style.FILL
        var start = -90f
        values.forEachIndexed { i, v ->
            val sweep = 360f * v.toFloat() / total
            paint.color = colors[i % colors.size]
            canvas.drawArc(rect, start, sweep, true, paint)
            start += sweep
        }
        // Đường viền mảnh cùng màu nền giữa các miếng (bỏ qua khi chỉ có một miếng)
        if (values.size > 1) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = gapColor
            start = -90f
            values.forEach { v ->
                val sweep = 360f * v.toFloat() / total
                canvas.drawArc(rect, start, sweep, true, paint)
                start += sweep
            }
        }
        paint.style = Paint.Style.FILL
        paint.color = gapColor
        canvas.drawCircle(cx, cy, r * 0.56f, paint)
    }
}
