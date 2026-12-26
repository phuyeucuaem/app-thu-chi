package vn.thuchipro.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Hiệu ứng "Liquid Glass" vẽ bằng code (không dùng thư viện): nền cực quang mờ phía sau, các mặt kính bán trong suốt nổi lên
 * trên đó với lớp bóng phản chiếu, viền sáng chéo và vệt sáng mảnh ở mép trên.
 * Android không cho view làm nhòe phần nằm sau nó, nên "kính" ở đây là lớp mờ đục có độ trong suốt cho ánh sáng của nền xuyên qua.
 */

/** Nền: xanh đen đậm có vài đốm sáng màu (xanh dương, tím, xanh lá, hồng) tỏa mờ. Các mặt kính bên trên lấy màu từ đây. */
class AuroraDrawable : Drawable() {
    private class Blob(val fx: Float, val fy: Float, val fr: Float, val color: Int)

    private val blobs = listOf(
        Blob(0.08f, 0.05f, 0.85f, Color.argb(105, 77, 166, 232)),
        Blob(1.00f, 0.30f, 0.80f, Color.argb(88, 140, 120, 240)),
        Blob(0.02f, 0.75f, 0.90f, Color.argb(66, 35, 205, 128)),
        Blob(0.95f, 0.98f, 0.75f, Color.argb(56, 245, 110, 150))
    )
    private val basePaint = Paint()
    private var blobPaints: List<Paint> = emptyList()

    override fun onBoundsChange(b: Rect) {
        val w = b.width().toFloat(); val h = b.height().toFloat()
        basePaint.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
            intArrayOf(Color.rgb(15, 21, 38), Color.rgb(11, 15, 28), Color.rgb(9, 12, 22)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        blobPaints = blobs.map { bl ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(b.left + bl.fx * w, b.top + bl.fy * h, bl.fr * w, bl.color, bl.color and 0x00FFFFFF, Shader.TileMode.CLAMP)
            }
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        canvas.drawRect(b, basePaint)
        for (p in blobPaints) canvas.drawRect(b, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/**
 * Một mặt kính bo tròn.
 *  - FROSTED: tấm kính mờ (màu tối trung tính như Pal.panel / Pal.cell): nền xanh đen trong suốt một phần + bóng + viền sáng.
 *  - TINTED:  kính màu (nút xanh / đỏ / cam...): màu đặc hơn, bóng sáng hơn ở nửa trên như giọt nước.
 *  - LENS:    viên kính sáng (mục đang chọn của thanh điều hướng).
 *  - CLEAR:   chỉ có viền (hoặc không có gì): ô ngoài tháng, chip viền màu.
 *  - BAR:     thanh phẳng (thanh tiêu đề): kính mờ không bo, có vệt sáng ở mép dưới.
 */
class GlassDrawable private constructor(
    private val fill: Int,
    private val radius: Float,
    private val stroke: Int,
    private val strokePx: Float,
    private val density: Float,
    private val kind: Int,
    private val frostAlpha: Int
) : Drawable() {

    companion object {
        const val FROSTED = 0
        const val TINTED = 1
        const val LENS = 2
        const val CLEAR = 3
        const val BAR = 4

        private fun maxChannel(c: Int): Int = maxOf(Color.red(c), maxOf(Color.green(c), Color.blue(c)))
        private fun isDark(c: Int): Boolean = maxChannel(c) < 125
        private fun blend(a: Int, b: Int, t: Float): Int {
            fun m(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
            return Color.rgb(m(Color.red(a), Color.red(b)), m(Color.green(a), Color.green(b)), m(Color.blue(a), Color.blue(b)))
        }
        private fun alpha(c: Int, a: Int): Int = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
        private fun white(a: Int): Int = Color.argb(a, 255, 255, 255)

        /** Chọn kiểu kính theo màu nền: tối và trung tính = kính mờ, màu rực = kính màu, trong suốt / màu nền app = chỉ viền. */
        fun of(fill: Int, radius: Float, stroke: Int, strokePx: Float, density: Float): GlassDrawable {
            val kind = when {
                fill == Pal.bg || Color.alpha(fill) == 0 -> CLEAR
                isDark(fill) -> FROSTED
                else -> TINTED
            }
            return GlassDrawable(fill, radius, stroke, strokePx, density, kind, 150)
        }

        /** Thanh điều hướng nổi (viên thuốc): kính mờ đậm hơn một chút để chữ dễ đọc. */
        fun pill(color: Int, radius: Float, density: Float) = GlassDrawable(color, radius, 0, 0f, density, FROSTED, 178)

        /** Viên kính sáng sau mục đang chọn. */
        fun lens(radius: Float, density: Float) = GlassDrawable(Color.argb(58, 255, 255, 255), radius, 0, 0f, density, LENS, 0)

        /** Thanh tiêu đề: kính phẳng. */
        fun bar(color: Int, density: Float) = GlassDrawable(color, 0f, 0, 0f, density, BAR, 128)
    }

    private val rect = RectF()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val hasRing = strokePx > 0f && !isDark(stroke) && Color.alpha(stroke) > 0   // viền màu rõ (hôm nay, ngày đang chọn, chip)
    private val hasEdge = kind != CLEAR || (strokePx > 0f && !hasRing)                  // viền sáng của kính
    private val hairline = maxOf(1f, density)

    override fun onBoundsChange(b: Rect) {
        val top = b.top.toFloat(); val bottom = b.bottom.toFloat(); val h = b.height().toFloat()
        val none = white(0)
        when (kind) {
            FROSTED -> {
                fillPaint.color = alpha(fill, frostAlpha)
                glossPaint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(white(40), white(12), none), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            }
            TINTED -> {
                fillPaint.shader = LinearGradient(0f, top, 0f, bottom, alpha(blend(fill, Color.WHITE, 0.16f), 238), alpha(fill, 214), Shader.TileMode.CLAMP)
                glossPaint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(white(96), white(26), none), floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP)
            }
            LENS -> {
                fillPaint.color = fill
                glossPaint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(white(70), white(14), white(30)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            }
            BAR -> {
                fillPaint.color = alpha(fill, frostAlpha)
                glossPaint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(white(26), white(8)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            }
            else -> {   // CLEAR: chip viền màu được phủ một lớp màu rất nhạt
                fillPaint.color = if (hasRing) alpha(stroke, 30) else none
            }
        }
        // Viền sáng chéo: sáng ở góc trên trái và góc dưới phải, tối dần ở giữa (mép kính hứng ánh sáng)
        edgePaint.strokeWidth = hairline
        edgePaint.shader = LinearGradient(b.left.toFloat(), top, b.right.toFloat(), bottom,
            intArrayOf(white(if (kind == LENS) 190 else 140), white(30), white(14), white(if (kind == LENS) 120 else 80)), floatArrayOf(0f, 0.36f, 0.7f, 1f), Shader.TileMode.CLAMP)
        // Vệt sáng mảnh sát mép trên, nằm trong viền
        rimPaint.strokeWidth = hairline
        rimPaint.shader = LinearGradient(0f, top, 0f, top + maxOf(1f, h * 0.42f), white(if (kind == LENS) 130 else 84), none, Shader.TileMode.CLAMP)
        ringPaint.strokeWidth = strokePx; ringPaint.color = stroke
        linePaint.color = white(52)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val rr = minOf(radius, minOf(b.width(), b.height()) / 2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        if (kind != CLEAR || hasRing) canvas.drawRoundRect(rect, rr, rr, fillPaint)
        if (kind != CLEAR) canvas.drawRoundRect(rect, rr, rr, glossPaint)
        if (kind == BAR) {
            canvas.drawRect(b.left.toFloat(), b.bottom - hairline, b.right.toFloat(), b.bottom.toFloat(), linePaint)
            return
        }
        if (hasEdge) {
            val e = hairline / 2f
            rect.set(b.left + e, b.top + e, b.right - e, b.bottom - e)
            canvas.drawRoundRect(rect, maxOf(0f, rr - e), maxOf(0f, rr - e), edgePaint)
            if (kind != CLEAR) {
                val i = hairline * 1.5f
                rect.set(b.left + i, b.top + i, b.right - i, b.bottom - i)
                canvas.drawRoundRect(rect, maxOf(0f, rr - i), maxOf(0f, rr - i), rimPaint)
            }
        }
        if (hasRing) {
            val e = strokePx / 2f
            rect.set(b.left + e, b.top + e, b.right - e, b.bottom - e)
            canvas.drawRoundRect(rect, maxOf(0f, rr - e), maxOf(0f, rr - e), ringPaint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
