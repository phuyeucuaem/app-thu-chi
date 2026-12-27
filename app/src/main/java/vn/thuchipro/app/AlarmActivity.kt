package vn.thuchipro.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Màn hình báo kiểu đồng hồ báo thức: hiện toàn màn hình (cả khi đang khóa máy, tự bật sáng màn hình) khi sự kiện có bật "Phát chuông".
 * Giờ lớn, tên sự kiện, nút cam "Lặp lại" (báo lại sau EventAlarms.SNOOZE_MIN phút) và thanh "trượt để dừng".
 * Chuông và rung do chính thông báo đảm nhiệm (lặp lại đến khi dừng), màn hình này chỉ hiện giao diện và tắt thông báo khi bấm.
 */
class AlarmActivity : Activity() {
    private var alert: AlertInfo? = null
    private var root: LinearLayout? = null
    private val autoStop = Runnable { stopNow() }

    private var insL = 0
    private var insT = 0
    private var insR = 0
    private var insB = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val a = AlertInfo.from(intent)
        if (a == null) { finish(); return }
        build(a)
    }

    /** Có báo mới trong lúc màn hình này đang mở (hai sự kiện trùng giờ): hiện báo mới nhất. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent == null) return
        setIntent(intent)
        AlertInfo.from(intent)?.let { build(it) }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun build(a: AlertInfo) {
        alert = a
        root?.removeCallbacks(autoStop)
        val ui = Ui(this)
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(6, 8, 14)); gravity = Gravity.CENTER_HORIZONTAL }
        root = r
        r.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                insL = i.left; insT = i.top; insR = i.right; insB = i.bottom
            } else {
                @Suppress("DEPRECATION") run { insL = insets.systemWindowInsetLeft; insT = insets.systemWindowInsetTop; insR = insets.systemWindowInsetRight; insB = insets.systemWindowInsetBottom }
            }
            r.setPadding(ui.dp(24) + insL, ui.dp(40) + insT, ui.dp(24) + insR, ui.dp(28) + insB)
            insets
        }
        r.setPadding(ui.dp(24), ui.dp(40), ui.dp(24), ui.dp(28))

        // Dòng đầu: chuông + "Sự kiện"
        val head = ui.row().apply { gravity = Gravity.CENTER }
        head.addView(ImageView(this).apply { setImageResource(R.drawable.ic_bell) }, LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)))
        head.addView(ui.txt(if (a.test) "Thử báo" else "Sự kiện", 21f, Color.rgb(236, 238, 244), true), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.dp(10) })
        r.addView(head, LinearLayout.LayoutParams(-1, -2))

        // Giờ lớn
        r.addView(ui.txt(Dates.timeLabel(a.occ), 96f, Color.rgb(236, 238, 244), true).apply { gravity = Gravity.CENTER; maxLines = 1 },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(28) })

        // Tên sự kiện, mốc báo, ngày, ghi chú
        r.addView(ui.txt(a.title, 27f, Color.WHITE, true).apply { gravity = Gravity.CENTER; maxLines = 3 },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(20) })
        r.addView(ui.txt(a.head(), 17f, Pal.orange, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
        r.addView(ui.txt(a.dateText(), 14.5f, Pal.muted).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
        if (a.note.isNotBlank()) r.addView(ui.txt(a.note, 15f, Pal.muted).apply { gravity = Gravity.CENTER; maxLines = 4 },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })

        // Đẩy hai nút xuống đáy
        r.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))

        r.addView(ui.txt("Nhắc lại sau ${EventAlarms.SNOOZE_MIN} phút", 13f, Pal.dim).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
        val snooze = ui.txt("Lặp lại", 22f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = ui.round(Color.rgb(255, 159, 10), 40)
            setOnClickListener { snoozeNow() }
        }
        r.addView(snooze, LinearLayout.LayoutParams(-1, ui.dp(80)))
        r.addView(SlideToStopView(this, "trượt để dừng") { stopNow() }, LinearLayout.LayoutParams(-1, ui.dp(80)).apply { topMargin = ui.dp(14) })

        setContentView(r)
        r.requestApplyInsets()
        r.postDelayed(autoStop, EventAlarms.RING_TIMEOUT_MS)   // không ai bấm thì tự dừng sau 5 phút (cùng lúc thông báo tự tắt)
    }

    private fun snoozeNow() {
        val a = alert ?: return
        root?.removeCallbacks(autoStop)
        EventAlarms.snooze(this, a)
        finishAndRemoveTask()
    }

    private fun stopNow() {
        val a = alert ?: return
        root?.removeCallbacks(autoStop)
        EventAlarms.stop(this, a.nid)
        finishAndRemoveTask()
    }
}

/**
 * Thanh "trượt để dừng": núm tròn có ô vuông dừng ở bên trái, kéo sang phải gần hết thanh thì gọi [onStop],
 * thả sớm thì núm trượt về chỗ cũ.
 */
class SlideToStopView(ctx: Context, private val label: String, private val onStop: () -> Unit) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(44, 44, 48) }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(84, 84, 92) }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = Color.argb(80, 255, 255, 255) }
    private val squarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(236, 236, 242) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(228, 228, 234); textSize = 21f * d; typeface = Typeface.DEFAULT_BOLD }
    private val rect = RectF()

    private var dx = 0f            // quãng núm đã kéo (px)
    private var maxDx = 1f
    private var dragging = false
    private var downX = 0f
    private var startDx = 0f
    private var done = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val pad = 6f * d
        val r = h / 2f - pad
        maxDx = maxOf(1f, w - 2f * pad - 2f * r)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, trackPaint)

        // Chữ nằm giữa phần bên phải núm, mờ dần khi kéo
        val left = pad * 2f + 2f * r
        val fade = (1f - dx / maxDx).coerceIn(0f, 1f)
        textPaint.alpha = (255 * fade).toInt()
        val tw = textPaint.measureText(label)
        canvas.drawText(label, left + (w - pad - left - tw) / 2f, h / 2f + textPaint.textSize * 0.34f, textPaint)

        // Núm
        val kx = pad + r + dx
        canvas.drawCircle(kx, h / 2f, r, knobPaint)
        canvas.drawCircle(kx, h / 2f, r - d / 2f, ringPaint)
        val s = r * 0.40f
        rect.set(kx - s, h / 2f - s, kx + s, h / 2f + s)
        canvas.drawRoundRect(rect, s * 0.3f, s * 0.3f, squarePaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (done) return true
        val h = height.toFloat()
        val r = h / 2f - 6f * d
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val kx = 6f * d + r + dx
                // Chỉ nhận khi chạm vào núm (chừa rộng một chút cho dễ bấm)
                if (Math.abs(e.x - kx) <= r * 1.5f) {
                    dragging = true; downX = e.x; startDx = dx
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                dx = (startDx + e.x - downX).coerceIn(0f, maxDx)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false
                if (e.actionMasked == MotionEvent.ACTION_UP && dx >= maxDx * 0.85f) {
                    done = true; dx = maxDx; invalidate(); onStop()
                } else {
                    ValueAnimator.ofFloat(dx, 0f).apply {
                        duration = 180
                        addUpdateListener { dx = it.animatedValue as Float; invalidate() }
                        start()
                    }
                }
            }
        }
        return true
    }
}
