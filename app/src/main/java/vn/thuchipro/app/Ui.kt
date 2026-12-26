package vn.thuchipro.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Bảng màu dùng chung cho toàn app (tông xanh đen như widget; nền thật là AuroraDrawable, xem Glass.kt). */
object Pal {
    val bg = Color.rgb(16, 19, 27)
    val bar = Color.rgb(27, 33, 46)        // thanh tiêu đề và thanh điều hướng dưới cùng
    val panel = Color.rgb(31, 38, 51)
    val cell = Color.rgb(22, 27, 38)
    val line = Color.rgb(46, 54, 70)
    val select = Color.rgb(52, 62, 82)
    val muted = Color.rgb(160, 170, 186)
    val dim = Color.rgb(92, 101, 118)
    val green = Color.rgb(35, 205, 128)
    val red = Color.rgb(245, 91, 91)
    val orange = Color.rgb(255, 170, 60)
    val blue = Color.rgb(77, 166, 232)
    val slices = intArrayOf(
        Color.rgb(245, 91, 91), Color.rgb(255, 170, 60), Color.rgb(255, 214, 76), Color.rgb(35, 205, 128),
        Color.rgb(77, 166, 232), Color.rgb(140, 120, 240), Color.rgb(230, 110, 190), Color.rgb(120, 200, 200),
        Color.rgb(170, 140, 100), Color.rgb(150, 160, 175)
    )
}

/** Các hàm dựng giao diện nhỏ dùng chung cho mọi màn hình. */
class Ui(private val ctx: Context) {
    fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun txt(s: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(ctx).apply { text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD }

    // ---- Liquid Glass: mọi thẻ / nút / ô dùng hai hàm này nên tự thành mặt kính (xem Glass.kt)
    private val density: Float = ctx.resources.displayMetrics.density

    /** Mặt kính bo tròn. Màu tối trung tính (Pal.panel, Pal.cell...) = kính mờ; màu rực (xanh, đỏ, cam...) = kính màu bóng. */
    fun round(color: Int, r: Int): Drawable = GlassDrawable.of(color, dp(r).toFloat(), 0, 0f, density)

    /** Mặt kính có viền: viền màu rực thì vẽ đúng màu đó, viền tối trung tính thì thay bằng viền sáng của kính. */
    fun outline(fill: Int, stroke: Int, r: Int, widthDp: Int = 1): Drawable =
        GlassDrawable.of(fill, dp(r).toFloat(), stroke, dp(widthDp).toFloat(), density)

    /** Thanh điều hướng viên thuốc nổi. */
    fun pill(r: Int): Drawable = GlassDrawable.pill(Pal.panel, dp(r).toFloat(), density)

    /** Viên kính sáng sau mục đang chọn của thanh điều hướng. */
    fun lens(r: Int): Drawable = GlassDrawable.lens(dp(r).toFloat(), density)

    /** Thanh tiêu đề bằng kính phẳng. */
    fun glassBar(): Drawable = GlassDrawable.bar(Pal.bar, density)

    fun dot(color: Int): GradientDrawable =
        GradientDrawable().apply { setShape(GradientDrawable.OVAL); setColor(color) }

    fun col(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    fun row(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    fun lp(w: Int, h: Int, weight: Float = 0f): LinearLayout.LayoutParams = LinearLayout.LayoutParams(w, h, weight)

    fun lpM(w: Int, h: Int, weight: Float, l: Int, t: Int, r: Int, b: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(l), dp(t), dp(r), dp(b)) }

    /** Khoảng trống cố định, thêm vào bằng addView(gap(), lp(dp(w), dp(h))). */
    fun gap(): View = View(ctx)

    /** Đường kẻ mảnh ngăn cách. */
    fun divider(): View = View(ctx).apply { setBackgroundColor(Pal.line) }

    /** Nút bấm to, bo góc (giống nút THU / CHI cũ). */
    fun action(label: String, color: Int, click: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label; textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD; background = round(color, 14); setOnClickListener { click() }
        }

    /** Huy hiệu tròn có viền (ví dụ dấu "!") bấm được. */
    fun badge(label: String, color: Int, sizeDp: Int, click: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label; textSize = 15f; gravity = Gravity.CENTER; setTextColor(color); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setShape(GradientDrawable.OVAL); setColor(Color.TRANSPARENT); setStroke(dp(2), color) }
            setOnClickListener { click() }
        }

    /** Dòng tiêu đề nhỏ của từng nhóm. */
    fun section(label: String): TextView = txt(label, 15f, Color.WHITE, true).apply { setPadding(0, dp(18), 0, dp(10)) }

    /**
     * Thanh chọn kỳ: [‹]  [ 12/2026 (01/12 - 31/12)  lịch ]  [›]. Bấm giữa để chọn ngày nhanh, mũi tên để chuyển kỳ.
     */
    fun periodBar(main: String, sub: String, prev: () -> Unit, next: () -> Unit, pick: () -> Unit): LinearLayout {
        val bar = row()
        bar.addView(arrow("‹", prev), lp(dp(40), dp(44)))
        val mid = row().apply { gravity = Gravity.CENTER; background = round(Pal.panel, 12); setPadding(dp(10), 0, dp(10), 0); setOnClickListener { pick() } }
        mid.addView(txt(main, 18f, Color.WHITE, true))
        mid.addView(txt("  $sub", 13f, Pal.muted))
        mid.addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_nav_calendar); setColorFilter(Pal.muted) }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { leftMargin = dp(10) })
        bar.addView(mid, lp(0, dp(44), 1f))
        bar.addView(arrow("›", next), lp(dp(40), dp(44)))
        return bar
    }

    private fun arrow(s: String, click: () -> Unit): TextView =
        txt(s, 28f, Color.WHITE).apply { gravity = Gravity.CENTER; setOnClickListener { click() } }

    /** Hai hoặc nhiều tab chữ có gạch chân ở tab đang chọn (Hàng tháng / Hàng năm, Chi tiêu / Thu nhập). */
    fun tabs(labels: List<String>, selected: Int, colors: List<Int>, onPick: (Int) -> Unit): LinearLayout {
        val bar = row()
        labels.forEachIndexed { i, l ->
            val on = i == selected
            val item = col().apply { setOnClickListener { onPick(i) } }
            item.addView(txt(l, 16f, if (on) colors[i] else Pal.muted, on).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(10)) }, lp(-1, -2))
            item.addView(View(ctx).apply { setBackgroundColor(if (on) colors[i] else Pal.line) }, lp(-1, dp(if (on) 3 else 1)))
            bar.addView(item, lp(0, -2, 1f))
        }
        return bar
    }
}
