package vn.thuchipro.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var root: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var content: FrameLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var entryScreen: EntryScreen
    private lateinit var calendarScreen: CalendarScreen
    private lateinit var reportScreen: ReportScreen
    private lateinit var utilityScreen: UtilityScreen
    private lateinit var moreScreen: MoreScreen

    private var tab = 0
    private var insL = 0; private var insT = 0; private var insR = 0; private var insB = 0
    private val CREATE_BACKUP = 71; private val RESTORE_BACKUP = 72

    private val LABELS = arrayOf("Nhập vào", "Lịch", "Báo cáo", "Tiện ích", "Khác")
    private val ICONS = intArrayOf(R.drawable.ic_nav_edit, R.drawable.ic_nav_calendar, R.drawable.ic_nav_report, R.drawable.ic_nav_apps, R.drawable.ic_nav_more)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Pal.bar; window.navigationBarColor = Pal.bar
        ui = Ui(this)
        entryScreen = EntryScreen(this, ui); calendarScreen = CalendarScreen(this, ui); reportScreen = ReportScreen(this, ui)
        utilityScreen = UtilityScreen(ui); moreScreen = MoreScreen(this, ui)
        tab = savedInstanceState?.getInt("tab", 0) ?: 0
        buildFrame()
        showTab(tab)
        ThuChiWidget.refresh(this); QuickWidget.refresh(this)
        handleQuick()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("tab", tab) }
    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); setIntent(intent); handleQuick() }

    // Nút Quay lại: đang ở tab khác thì về tab Nhập vào trước, bấm lần nữa mới thoát app
    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onBackPressed() { if (tab != 0) showTab(0) else super.onBackPressed() }

    /** Mở từ widget: hộp nhập tiền hiện ngay; widget của một mục sẽ điền sẵn tên mục. */
    private fun handleQuick() {
        val t = intent.getStringExtra("quick_type")
        if (t == "THU" || t == "CHI") {
            val cat = intent.getStringExtra("quick_category") ?: ""
            intent.removeExtra("quick_type"); intent.removeExtra("quick_category")
            showEntry(t, cat)
        }
    }

    // ---------------------------------------------------------------- khung: thanh tiêu đề / nội dung / thanh điều hướng dưới

    private fun buildFrame() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Pal.bg) }
        topBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Pal.bar) }
        titleView = ui.txt("", 21f, Color.WHITE, true).apply { gravity = Gravity.CENTER_VERTICAL }
        topBar.addView(titleView, LinearLayout.LayoutParams(0, ui.dp(56), 1f))
        content = FrameLayout(this)
        bottomBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Pal.bar) }
        root.addView(topBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottomBar, LinearLayout.LayoutParams(-1, -2))
        fitSystemBars(root)   // chừa chỗ cho giọt nước / tai thỏ / thanh trạng thái / thanh điều hướng
        setContentView(root)
        root.requestApplyInsets()
    }

    // Android 15 vẽ app tràn sát mép màn hình. Thanh tiêu đề được đệm thêm đúng bằng vùng giọt nước / thanh trạng thái,
    // thanh dưới được đệm thêm đúng bằng thanh điều hướng của máy, nên chữ và biểu tượng không bị che.
    @Suppress("DEPRECATION")
    private fun fitSystemBars(v: View) {
        v.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                insL = i.left; insT = i.top; insR = i.right; insB = i.bottom
            } else {
                insL = insets.systemWindowInsetLeft; insT = insets.systemWindowInsetTop; insR = insets.systemWindowInsetRight; insB = insets.systemWindowInsetBottom
            }
            applyInsets()
            insets
        }
    }

    private fun applyInsets() {
        topBar.setPadding(ui.dp(18) + insL, insT, ui.dp(18) + insR, 0)
        content.setPadding(insL, 0, insR, 0)
        bottomBar.setPadding(insL, 0, insR, insB)
    }

    private fun showTab(i: Int, scrollY: Int = 0) {
        tab = i
        titleView.text = LABELS[i]
        content.removeAllViews()
        val v: View = when (i) {
            0 -> entryScreen.build()
            1 -> calendarScreen.build()
            2 -> reportScreen.build()
            3 -> utilityScreen.build(this)
            else -> moreScreen.build()
        }
        content.addView(v, FrameLayout.LayoutParams(-1, -1))
        if (scrollY > 0 && v is ScrollView) v.post { v.scrollTo(0, scrollY) }
        renderBar()
    }

    /** Vẽ lại màn hình hiện tại (sau khi thêm / xóa / đổi dữ liệu), giữ nguyên vị trí cuộn. */
    fun reload() {
        val first = content.getChildAt(0)
        showTab(tab, if (first is ScrollView) first.scrollY else 0)
    }

    private fun renderBar() {
        bottomBar.removeAllViews()
        for (i in 0 until LABELS.size) {
            val sel = i == tab
            val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setOnClickListener { if (i != tab) showTab(i) } }
            item.addView(ImageView(this).apply { setImageResource(ICONS[i]); setColorFilter(if (sel) Color.WHITE else Pal.muted) }, LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)))
            if (sel) item.addView(ui.txt(LABELS[i], 12f, Color.WHITE, true).apply { setPadding(0, ui.dp(2), 0, 0) })
            bottomBar.addView(item, LinearLayout.LayoutParams(0, ui.dp(64), 1f))
        }
    }

    // ---------------------------------------------------------------- hộp thoại dùng chung cho các tab

    fun pickDate(initial: Long, onPick: (Int, Int, Int) -> Unit) {
        val c = Calendar.getInstance(); c.timeInMillis = initial
        DatePickerDialog(this, DatePickerDialog.OnDateSetListener { _, y, m, d -> onPick(y, m, d) },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    fun confirmDelete(e: Entry) {
        AlertDialog.Builder(this).setTitle("Xóa giao dịch?").setMessage("Bạn có chắc muốn xóa khoản ${e.category}?")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> Store.delete(this, e.id); reload() }.show()
    }

    /** Hộp nhập một khoản thu / chi. category điền sẵn khi mở từ mục nhập nhanh hoặc widget của mục. */
    fun showEntry(type: String, category: String = "") {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        // Số tiền: chỉ hiện bàn phím SỐ (chỉ nhận chữ số 0-9)
        val amount = EditText(this).apply { hint = "Số tiền (VNĐ)"; inputType = InputType.TYPE_CLASS_NUMBER; imeOptions = EditorInfo.IME_ACTION_NEXT; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        // Nguồn thu / mục đích chi và ghi chú: hiện bàn phím CHỮ (một dòng, tự viết hoa đầu câu)
        val textType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val cat = EditText(this).apply { hint = if (type == "THU") "Nguồn tiền (ví dụ: Lương, bán hàng)" else "Mục đích chi (ví dụ: Ăn uống, xăng xe)"; inputType = textType; imeOptions = EditorInfo.IME_ACTION_NEXT; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        val note = EditText(this).apply { hint = "Ghi chú (không bắt buộc)"; inputType = textType; imeOptions = EditorInfo.IME_ACTION_DONE; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        attachMoneyFormatter(amount)
        if (category.isNotBlank()) cat.setText(category)
        box.addView(amount); box.addView(cat); box.addView(note)
        // "Hủy" dùng nút trung lập nên nằm sát mép TRÁI hộp thoại, "Lưu" vẫn ở mép phải: xa nhau để không bấm nhầm
        val dialog = AlertDialog.Builder(this).setTitle(if (type == "THU") "Ghi khoản thu" else "Ghi khoản chi").setView(box).setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        // Mở hộp thoại là bật bàn phím ngay (kể cả khi mở từ widget), ô đầu tiên là Số tiền nên hiện bàn phím số
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit() {
            val n = parseMoney(amount.text.toString()); val c = cat.text.toString().trim()
            // Báo lỗi ở ô nào thì đưa con trỏ về ô đó: bàn phím tự đổi đúng loại (số / chữ)
            if (n == null || n <= 0) { amount.error = "Nhập số tiền hợp lệ"; amount.requestFocus(); return }
            if (c.isBlank()) { cat.error = "Hãy nhập nguồn thu hoặc mục đích chi"; cat.requestFocus(); return }
            Store.add(this, type, n, c, note.text.toString().trim()); dialog.dismiss(); reload()
        }
        note.setOnEditorActionListener { _, actionId, _ -> if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }
        dialog.setOnShowListener { amount.requestFocus(); dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }

    /** Thêm (s = null) hoặc sửa một mục nhập nhanh: tên, loại THU/CHI và mục tiêu mỗi tháng (không bắt buộc). */
    fun editShortcut(s: Shortcut?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        val textType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val name = EditText(this).apply { hint = "Tên mục (ví dụ: Đi chợ)"; inputType = textType; imeOptions = EditorInfo.IME_ACTION_NEXT; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        if (s != null) name.setText(s.name)

        var type = s?.type ?: "CHI"
        val chi = ui.txt("CHI", 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        val thu = ui.txt("THU", 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        fun paint() {
            chi.background = ui.round(if (type == "CHI") Pal.red else Pal.line, 12)
            thu.background = ui.round(if (type == "THU") Pal.green else Pal.line, 12)
        }
        chi.setOnClickListener { type = "CHI"; paint() }
        thu.setOnClickListener { type = "THU"; paint() }
        paint()
        val typeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, ui.dp(10), 0, ui.dp(6)) }
        typeRow.addView(chi, LinearLayout.LayoutParams(0, ui.dp(40), 1f))
        typeRow.addView(View(this), LinearLayout.LayoutParams(ui.dp(10), 1))
        typeRow.addView(thu, LinearLayout.LayoutParams(0, ui.dp(40), 1f))

        val goal = EditText(this).apply { hint = "Mục tiêu mỗi tháng, VNĐ (không bắt buộc)"; inputType = InputType.TYPE_CLASS_NUMBER; imeOptions = EditorInfo.IME_ACTION_DONE; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        attachMoneyFormatter(goal)
        if (s != null && s.goal > 0) goal.setText(s.goal.toString())

        box.addView(name); box.addView(typeRow); box.addView(goal)
        box.addView(ui.txt("Mục tiêu dùng để theo dõi: đã chi / thu bao nhiêu so với mục tiêu trong tháng này.", 12f, Pal.muted).apply { setPadding(0, ui.dp(8), 0, ui.dp(4)) })

        val dialog = AlertDialog.Builder(this).setTitle(if (s == null) "Thêm mục nhập nhanh" else "Sửa mục nhập nhanh").setView(box)
            .setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        if (s != null) {
            // Xóa nằm trong thân hộp thoại, tách xa nút Lưu để không bấm nhầm
            box.addView(ui.txt("Xóa mục này", 14f, Pal.red, true).apply {
                setPadding(0, ui.dp(12), 0, ui.dp(12))
                setOnClickListener { dialog.dismiss(); confirmDeleteShortcut(s) }
            })
        }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit() {
            val n = name.text.toString().trim()
            if (n.isBlank()) { name.error = "Hãy nhập tên mục"; name.requestFocus(); return }
            val g = if (goal.text.toString().isBlank()) 0L else parseMoney(goal.text.toString())
            if (g == null || g < 0) { goal.error = "Số tiền không hợp lệ"; goal.requestFocus(); return }
            ShortcutStore.upsert(this, Shortcut(s?.id ?: UUID.randomUUID().toString(), n, type, g))
            dialog.dismiss(); reload()
        }
        goal.setOnEditorActionListener { _, actionId, _ -> if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }
        dialog.setOnShowListener { name.requestFocus(); dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }

    private fun confirmDeleteShortcut(s: Shortcut) {
        AlertDialog.Builder(this).setTitle("Xóa mục \"${s.name}\"?")
            .setMessage("Các giao dịch đã ghi vẫn được giữ nguyên. Widget của mục này (nếu có) sẽ hiện \"Mục đã bị xóa\" và bạn có thể gỡ khỏi màn hình chính.")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> ShortcutStore.remove(this, s.id); reload() }.show()
    }

    /** Đặt widget nhập nhanh của mục này ra màn hình chính. */
    fun pinWidget(s: Shortcut) {
        ShortcutStore.setPending(this, s.id)   // widget sắp được tạo sẽ tự gắn với mục này
        if (Build.VERSION.SDK_INT >= 26) {
            val m = AppWidgetManager.getInstance(this)
            if (m.isRequestPinAppWidgetSupported()) {
                m.requestPinAppWidget(ComponentName(this, QuickWidget::class.java), null, null)
                return
            }
        }
        AlertDialog.Builder(this).setTitle("Thêm widget thủ công")
            .setMessage("Máy chưa cho thêm widget trực tiếp từ app. Hãy nhấn giữ vào chỗ trống trên màn hình chính, chọn Widget, tìm Thu Chi và kéo \"Nhập nhanh\" ra. Widget đó sẽ gắn với mục \"${s.name}\".")
            .setPositiveButton("Đã hiểu", null).show()
    }

    // ---------------------------------------------------------------- ô số tiền có dấu chấm ngăn cách hàng nghìn

    // Ô số tiền: tự chèn dấu chấm ngăn cách hàng nghìn khi gõ (1000000 -> 1.000.000), bàn phím vẫn là bàn phím SỐ.
    private fun attachMoneyFormatter(et: EditText) {
        // Bộ lọc số mặc định của TYPE_CLASS_NUMBER sẽ xóa mất dấu chấm do app chèn, nên cho phép thêm ký tự "."
        et.keyListener = DigitsKeyListener.getInstance("0123456789.")
        et.setRawInputType(InputType.TYPE_CLASS_NUMBER)   // đặt lại sau khi đổi bộ lọc để bàn phím vẫn hiện bàn phím số
        et.addTextChangedListener(object : TextWatcher {
            private var busy = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(e: Editable?) {
                if (busy || e == null) return
                val raw = e.toString()
                val (formatted, pos) = formatMoney(raw, et.selectionStart)
                if (formatted == raw) return
                busy = true; e.replace(0, e.length, formatted); busy = false
                et.setSelection(pos.coerceAtMost(e.length))
            }
        })
    }

    // ---------------------------------------------------------------- sao lưu / khôi phục (nút nằm ở tab Khác)

    fun backupExport() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "ThuChi_saoluu_$stamp.json")
        startActivityForResult(i, CREATE_BACKUP)
    }

    fun backupImport() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
        startActivityForResult(i, RESTORE_BACKUP)
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            if (requestCode == CREATE_BACKUP) {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(Store.export(this)) }
                Toast.makeText(this, "Đã xuất bản sao dữ liệu", Toast.LENGTH_LONG).show()
            } else if (requestCode == RESTORE_BACKUP) {
                val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return
                AlertDialog.Builder(this).setTitle("Khôi phục dữ liệu?").setMessage("Dữ liệu hiện tại sẽ được thay thế bằng bản sao đã chọn.")
                    .setNegativeButton("Hủy", null).setPositiveButton("Khôi phục") { _, _ ->
                        try { Store.replace(this, json); reload(); Toast.makeText(this, "Khôi phục thành công", Toast.LENGTH_LONG).show() }
                        catch (e: Exception) { Toast.makeText(this, "Tệp sao lưu không hợp lệ", Toast.LENGTH_LONG).show() }
                    }.show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Không thể xử lý tệp: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
