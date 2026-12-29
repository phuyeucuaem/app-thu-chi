package vn.thuchipro.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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

class MainActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var root: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var content: FrameLayout
    private lateinit var bottomHolder: LinearLayout   // vùng nền chứa thanh điều hướng nổi
    private lateinit var bottomBar: LinearLayout      // chính thanh điều hướng (hình viên thuốc)
    private lateinit var entryScreen: EntryScreen
    private lateinit var calendarScreen: CalendarScreen
    private lateinit var reportScreen: ReportScreen
    private lateinit var utilityScreen: UtilityScreen
    private lateinit var moreScreen: MoreScreen

    private var tab = 0
    private var insL = 0; private var insT = 0; private var insR = 0; private var insB = 0
    private val CREATE_BACKUP = 71; private val RESTORE_BACKUP = 72; private val PICK_RINGTONE = 73; private val EXPORT_XLSX = 74
    private var exportRange = Export.ALL
    /** Bật khi người dùng sang màn hình cài đặt hệ thống (cấp quyền thông báo...): quay lại thì vẽ lại để hiện trạng thái mới. */
    var reloadOnResume = false

    private val LABELS = arrayOf("Nhập vào", "Lịch", "Báo cáo", "Tiện ích", "Khác")
    private val ICONS = intArrayOf(R.drawable.ic_nav_edit, R.drawable.ic_nav_calendar, R.drawable.ic_nav_report, R.drawable.ic_nav_apps, R.drawable.ic_nav_more)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Pal.bar; window.navigationBarColor = Pal.bg
        ui = Ui(this)
        entryScreen = EntryScreen(this, ui); calendarScreen = CalendarScreen(this, ui); reportScreen = ReportScreen(this, ui)
        utilityScreen = UtilityScreen(this, ui); moreScreen = MoreScreen(this, ui)
        tab = savedInstanceState?.getInt("tab", 0) ?: 0
        buildFrame()
        showTab(tab)
        ThuChiWidget.refresh(this)
        EventWidget.refresh(this)       // đếm ngược của widget sự kiện luôn mới khi mở app
        TelegramBackup.schedule(this)   // bảo đảm báo thức sao lưu 00:00 luôn còn hiệu lực
        try { if (BankAuto.tidyOldNotes(this) > 0) reload() } catch (e: Exception) { }   // một lần: lọc mã ngân hàng khỏi ghi chú đã tự ghi
        Reminder.schedule(this)         // bảo đảm báo thức nhắc ghi chi tiêu luôn còn hiệu lực
        try { EventAlarms.scheduleAll(this) } catch (e: Exception) { }   // bảo đảm báo thức các sự kiện luôn còn hiệu lực
        Reminder.ensurePermission(this) // Android 13+: hỏi quyền hiện thông báo (chỉ hỏi một lần tự động)
        handleQuick()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("tab", tab) }
    /** Mỗi lần mở / quay lại app: ghi các khoản thu chi lặp lại đã đến hạn (nếu báo thức chưa kịp ghi) và hẹn lần kế tiếp. */
    override fun onResume() {
        super.onResume()
        if (reloadOnResume) { reloadOnResume = false; reload() }
        try {
            val made = Recurring.run(this)
            Recurring.schedule(this)
            if (made.isNotEmpty()) { reload(); Toast.makeText(this, "Đã tự ghi ${made.size} khoản thu chi lặp lại", Toast.LENGTH_LONG).show() }
        } catch (e: Exception) { }
    }

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); setIntent(intent); handleQuick() }

    // Nút Quay lại: đang ở tab khác thì về tab Nhập vào trước, bấm lần nữa mới thoát app
    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onBackPressed() {
        if ((tab == 3 && utilityScreen.back()) || (tab == 4 && moreScreen.back())) reload()   // đang ở trang con của Tiện ích / Khác: về danh sách
        else if (tab != 0) showTab(0) else super.onBackPressed()
    }

    /** Mở từ nút THU / CHI của widget (hộp nhập tiền hiện ngay) hoặc từ thông báo sự kiện (mở mục Sự kiện & Nhắc nhở). */
    private fun handleQuick() {
        val t = intent.getStringExtra("quick_type")
        if (t == "THU" || t == "CHI") { intent.removeExtra("quick_type"); showEntry(t) }
        val open = intent.getStringExtra(EventAlarms.EXTRA_OPEN)
        if (open != null) {
            intent.removeExtra(EventAlarms.EXTRA_OPEN)
            utilityScreen.openEvents(open == "new"); showTab(3)      // "new" = bấm dấu + trên widget: mở thẳng trang thêm sự kiện
        }
    }

    // ---------------------------------------------------------------- khung: thanh tiêu đề / nội dung / thanh điều hướng dưới

    private fun buildFrame() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Pal.bg) }
        topBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Pal.bar) }
        titleView = ui.txt("", 21f, Color.WHITE, true).apply { gravity = Gravity.CENTER_VERTICAL }
        topBar.addView(titleView, LinearLayout.LayoutParams(0, ui.dp(56), 1f))
        content = FrameLayout(this)
        // Thanh điều hướng bo tròn kiểu viên thuốc, nổi trên nền: viền sáng mảnh, mục đang chọn có viên sáng bên trong
        bottomBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = ui.outline(Pal.panel, Color.rgb(74, 83, 102), 36, 1) }
        bottomHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Pal.bg) }
        bottomHolder.addView(bottomBar, LinearLayout.LayoutParams(-1, ui.dp(72)))
        root.addView(topBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottomHolder, LinearLayout.LayoutParams(-1, -2))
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
        bottomHolder.setPadding(ui.dp(14) + insL, ui.dp(6), ui.dp(14) + insR, ui.dp(10) + insB)
    }

    private fun showTab(i: Int, scrollY: Int = 0) {
        tab = i
        titleView.text = when (i) { 3 -> utilityScreen.title(); 4 -> moreScreen.title(); else -> LABELS[i] }
        content.removeAllViews()
        val v: View = when (i) {
            0 -> entryScreen.build()
            1 -> calendarScreen.build()
            2 -> reportScreen.build()
            3 -> utilityScreen.build()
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
            val color = if (sel) Color.WHITE else Color.rgb(205, 210, 220)
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                if (sel) background = ui.round(Pal.select, 30)     // viên sáng bo tròn sau mục đang chọn
                setOnClickListener { if (i != tab) showTab(i) else if ((i == 3 && utilityScreen.back()) || (i == 4 && moreScreen.back())) reload() }
            }
            item.addView(ImageView(this).apply { setImageResource(ICONS[i]); setColorFilter(color) }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            // Chữ rộng vừa đủ và căn giữa ngay dưới biểu tượng (trước đây chữ bị căn trái nên lệch so với biểu tượng)
            item.addView(ui.txt(LABELS[i], 11f, color, true).apply { gravity = Gravity.CENTER; maxLines = 1 },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(3) })
            bottomBar.addView(item, ui.lpM(0, -1, 1f, 4, 6, 4, 6))
        }
    }

    // ---------------------------------------------------------------- hộp thoại dùng chung cho các tab

    fun pickDate(initial: Long, onPick: (Int, Int, Int) -> Unit) {
        val c = Calendar.getInstance(); c.timeInMillis = initial
        DatePickerDialog(this, DatePickerDialog.OnDateSetListener { _, y, m, d -> onPick(y, m, d) },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    fun pickTime(hour: Int, minute: Int, onPick: (Int, Int) -> Unit) {
        TimePickerDialog(this, TimePickerDialog.OnTimeSetListener { _, h, m -> onPick(h, m) }, hour, minute, true).show()
    }

    /** Mở màn hình cài đặt thông báo của app (bật lại thông báo nếu lỡ tắt). */
    /** Android 14+: mở trang cho phép hiện toàn màn hình khi báo; máy cũ hơn không có trang này nên mở cài đặt thông báo. */
    fun openFullScreenSettings() {
        try {
            if (Build.VERSION.SDK_INT >= 34) startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            else openNotificationSettings()
        } catch (e: Exception) { openNotificationSettings() }
    }

    fun openNotificationSettings() {
        try {
            val i = if (Build.VERSION.SDK_INT >= 26)
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            else
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            startActivity(i)
        } catch (e: Exception) { Toast.makeText(this, "Không mở được cài đặt thông báo", Toast.LENGTH_LONG).show() }
    }

    /** Sau khi người dùng chọn Cho phép / Từ chối thông báo: vẽ lại để dòng trạng thái đúng. */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 81) reload()
    }

    fun openLink(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) { Toast.makeText(this, "Không mở được liên kết", Toast.LENGTH_LONG).show() }
    }

    fun confirmDelete(e: Entry) {
        AlertDialog.Builder(this).setTitle("Xóa giao dịch?").setMessage("Bạn có chắc muốn xóa khoản ${e.category}?")
            .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ -> Store.delete(this, e.id); reload() }.show()
    }

    /** Hộp nhập một khoản thu / chi. Truyền [editing] để mở ở chế độ SỬA một khoản đã ghi (điền sẵn dữ liệu cũ). */
    fun showEntry(type: String, editing: Entry? = null) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0) }
        // Số tiền: chỉ hiện bàn phím SỐ (chỉ nhận chữ số 0-9)
        val amount = EditText(this).apply { hint = "Số tiền (VNĐ)"; inputType = InputType.TYPE_CLASS_NUMBER; imeOptions = EditorInfo.IME_ACTION_NEXT; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        // Nguồn thu / mục đích chi và ghi chú: hiện bàn phím CHỮ (một dòng, tự viết hoa đầu câu)
        val textType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val cat = EditText(this).apply { hint = if (type == "THU") "Nguồn tiền (ví dụ: Lương, bán hàng)" else "Mục đích chi (ví dụ: Ăn uống, xăng xe)"; inputType = textType; imeOptions = EditorInfo.IME_ACTION_NEXT; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        val note = EditText(this).apply { hint = "Ghi chú (không bắt buộc)"; inputType = textType; imeOptions = EditorInfo.IME_ACTION_DONE; setTextColor(Color.WHITE); setHintTextColor(Pal.muted) }
        if (editing != null) { amount.setText(dottedMoney(editing.amount)); cat.setText(editing.category); note.setText(editing.note) }
        attachMoneyFormatter(amount)
        if (editing != null) amount.setSelection(amount.text.length)
        box.addView(amount); box.addView(cat); box.addView(note)
        // "Hủy" dùng nút trung lập nên nằm sát mép TRÁI hộp thoại, "Lưu" vẫn ở mép phải: xa nhau để không bấm nhầm
        val dialog = AlertDialog.Builder(this).setTitle(if (editing != null) (if (type == "THU") "Sửa khoản thu" else "Sửa khoản chi") else (if (type == "THU") "Ghi khoản thu" else "Ghi khoản chi")).setView(box).setNeutralButton("Hủy", null).setPositiveButton("Lưu", null).create()
        // Mở hộp thoại là bật bàn phím ngay (kể cả khi mở từ widget), ô đầu tiên là Số tiền nên hiện bàn phím số
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit() {
            val n = parseMoney(amount.text.toString()); val c = cat.text.toString().trim()
            // Báo lỗi ở ô nào thì đưa con trỏ về ô đó: bàn phím tự đổi đúng loại (số / chữ)
            if (n == null || n <= 0) { amount.error = "Nhập số tiền hợp lệ"; amount.requestFocus(); return }
            if (c.isBlank()) { cat.error = "Hãy nhập nguồn thu hoặc mục đích chi"; cat.requestFocus(); return }
            if (editing != null) Store.update(this, editing.id, n, c, note.text.toString().trim())
            else Store.add(this, type, n, c, note.text.toString().trim())
            dialog.dismiss(); reload()
        }
        note.setOnEditorActionListener { _, actionId, _ -> if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }
        dialog.setOnShowListener { amount.requestFocus(); dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }

    // ---------------------------------------------------------------- ô số tiền có dấu chấm ngăn cách hàng nghìn

    // Ô số tiền: tự chèn dấu chấm ngăn cách hàng nghìn khi gõ (1000000 -> 1.000.000), bàn phím vẫn là bàn phím SỐ.
    fun attachMoneyFormatter(et: EditText) {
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

    /** Xuất giao dịch (và sổ nợ) ra tệp Excel .xlsx: chọn khoảng thời gian rồi chọn nơi lưu. */
    fun exportExcel() {
        AlertDialog.Builder(this).setTitle("Xuất Excel: chọn khoảng thời gian")
            .setItems(Export.RANGE_LABELS.toTypedArray()) { _, which ->
                exportRange = which
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .putExtra(Intent.EXTRA_TITLE, "ThuChi_${Export.fileLabel(which, System.currentTimeMillis())}_$stamp.xlsx")
                try { startActivityForResult(i, EXPORT_XLSX) } catch (e: Exception) { Toast.makeText(this, "Máy không có trình chọn tệp", Toast.LENGTH_LONG).show() }
            }.setNegativeButton("Hủy", null).show()
    }

    /** Mở trình chọn nhạc chuông của hệ thống để chọn bài báo sự kiện; kết quả về onActivityResult. */
    fun pickRingtone() {
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Nhạc chuông báo sự kiện")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
        if (EventSound.mode(this) == EventSound.CUSTOM) i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(EventSound.customUri(this)))
        try { startActivityForResult(i, PICK_RINGTONE) } catch (e: Exception) { Toast.makeText(this, "Máy không có trình chọn nhạc chuông", Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == PICK_RINGTONE) {
            @Suppress("DEPRECATION")
            val picked = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) ?: return
            EventSound.set(this, EventSound.CUSTOM, picked.toString())
            reload()
            Toast.makeText(this, "Đã đổi nhạc chuông. Bấm \"Gửi thử thông báo\" để nghe.", Toast.LENGTH_LONG).show()
            return
        }
        val uri = data?.data ?: return
        try {
            if (requestCode == EXPORT_XLSX) {
                val bytes = Export.build(Store.all(this), Debts.all(this), exportRange)
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                Toast.makeText(this, "Đã xuất tệp Excel", Toast.LENGTH_LONG).show()
            } else if (requestCode == CREATE_BACKUP) {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(Store.export(this)) }
                Toast.makeText(this, "Đã xuất bản sao dữ liệu", Toast.LENGTH_LONG).show()
            } else if (requestCode == RESTORE_BACKUP) {
                val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return
                AlertDialog.Builder(this).setTitle("Khôi phục dữ liệu?").setMessage("Dữ liệu hiện tại sẽ được thay thế bằng bản sao đã chọn.")
                    .setNegativeButton("Hủy", null).setPositiveButton("Khôi phục") { _, _ ->
                        try { Store.replace(this, json); try { EventAlarms.scheduleAll(this); Recurring.run(this); Recurring.schedule(this) } catch (e: Exception) { }; reload(); Toast.makeText(this, "Khôi phục thành công", Toast.LENGTH_LONG).show() }
                        catch (e: Exception) { Toast.makeText(this, "Tệp sao lưu không hợp lệ", Toast.LENGTH_LONG).show() }
                    }.show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Không thể xử lý tệp: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
