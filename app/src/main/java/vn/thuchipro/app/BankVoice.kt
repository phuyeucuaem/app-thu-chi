package vn.thuchipro.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import org.json.JSONObject
import java.util.Locale

/**
 * Báo bằng âm thanh mỗi khi tự ghi một giao dịch từ MB Bank, giống loa báo tiền:
 * tiếng "ting ting" rồi giọng đọc tiếng Việt.
 *   tiền ra  : ting ting, "Thanh toán thành công ba mươi lăm nghìn đồng"
 *   tiền vào : ting ting, "MB Bank đã nhận thành công ba mươi lăm nghìn đồng"
 * Tiếng "ting ting" là tệp res/raw/ting_ting.wav; giọng đọc là Text-to-speech có sẵn của máy (tiếng Việt).
 * Chỉ báo giao dịch MỚI (vừa xảy ra, không báo thông báo cũ nằm sẵn trên thanh thông báo) và mặc định im lặng khi máy ở chế độ im lặng / rung.
 * Máy chưa có giọng tiếng Việt thì vẫn kêu "ting ting" nhưng không đọc, cài đặt báo rõ.
 */
object BankVoice {
    private const val PREF = "thuchi_bank"
    const val RECENT_MS = 10 * 60_000L           // giao dịch cũ hơn mức này (ví dụ nối lại dịch vụ sau vài giờ) thì ghi nhưng không báo
    private const val CHIME_TIMEOUT_MS = 4_000L  // phòng khi tiếng "ting ting" không báo kết thúc: vẫn đọc tiếp
    private const val MAX_WAITING = 5

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)

    // ------------------------------------------------------------------ cài đặt
    fun enabled(c: Context): Boolean = prefs(c).getInt("voice", 1) != 0
    fun setEnabled(c: Context, on: Boolean) { prefs(c).edit().putInt("voice", if (on) 1 else 0).apply() }
    /** true: không báo khi máy ở chế độ im lặng hoặc rung (mặc định). */
    fun quiet(c: Context): Boolean = prefs(c).getInt("voiceQuiet", 1) != 0
    fun setQuiet(c: Context, on: Boolean) { prefs(c).edit().putInt("voiceQuiet", if (on) 1 else 0).apply() }

    fun hasData(c: Context): Boolean = !enabled(c) || !quiet(c)
    fun backup(c: Context): JSONObject = JSONObject().put("on", if (enabled(c)) 1 else 0).put("quiet", if (quiet(c)) 1 else 0)
    class Saved(val on: Boolean, val quiet: Boolean)
    /** Tệp sao lưu v2.0 còn khóa "names" (cách đọc tên, đã bỏ): bỏ qua. */
    fun parseBackup(o: JSONObject): Saved = Saved(o.optInt("on", 1) != 0, o.optInt("quiet", 1) != 0)
    fun restore(c: Context, s: Saved) { setEnabled(c, s.on); setQuiet(c, s.quiet) }

    // ------------------------------------------------------------------ giọng đọc
    private var tts: TextToSpeech? = null
    private var state = 0                     // 0 chưa khởi tạo, 1 đang khởi tạo, 2 sẵn sàng
    private var seq = 0
    private val waiting = ArrayList<Pair<String, ((Boolean) -> Unit)?>>()

    /** Bắt đầu khởi tạo giọng đọc nếu chưa (mất chừng một giây) để câu đọc sẵn sàng ngay khi "ting ting" dứt. */
    private fun start(c: Context) {
        if (state != 0) return
        state = 1
        try {
            tts = TextToSpeech(c.applicationContext ?: c) { status -> onInit(status) }
        } catch (e: Exception) { fail() }
    }

    /**
     * Đọc [text]. [done] được gọi với true nếu đã đưa vào hàng đọc, false nếu máy chưa có giọng tiếng Việt hoặc giọng đọc lỗi.
     * Giọng đọc khởi tạo lần đầu mất chừng một giây nên các câu đến lúc đó được xếp hàng (tối đa 5).
     */
    fun speak(c: Context, text: String, done: ((Boolean) -> Unit)? = null) {
        if (state == 2) { val ok = say(text); done?.invoke(ok); return }
        if (waiting.size >= MAX_WAITING) { done?.invoke(false); return }
        waiting.add(Pair(text, done))
        start(c)
    }

    private fun onInit(status: Int) {
        val t = tts
        if (status != TextToSpeech.SUCCESS || t == null) { fail(); return }
        val r = try { t.setLanguage(Locale("vi", "VN")) } catch (e: Exception) { TextToSpeech.ERROR }
        if (r < TextToSpeech.LANG_AVAILABLE) { fail(); return }          // thiếu dữ liệu giọng tiếng Việt
        try { t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()) } catch (e: Exception) { }
        state = 2
        val q = ArrayList(waiting); waiting.clear()
        q.forEach { (text, cb) -> val ok = say(text); cb?.invoke(ok) }   // không viết cb?.invoke(say(..)): khi cb = null thì say() sẽ không chạy
    }

    private fun fail() {
        try { tts?.shutdown() } catch (e: Exception) { }
        tts = null; state = 0                                            // lần sau thử khởi tạo lại (có thể người dùng vừa cài giọng)
        val q = ArrayList(waiting); waiting.clear()
        q.forEach { it.second?.invoke(false) }
    }

    private fun say(text: String): Boolean =
        try { tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "thuchi-" + (++seq)) == TextToSpeech.SUCCESS } catch (e: Exception) { false }

    // ------------------------------------------------------------------ "ting ting" rồi đọc
    private var chiming = false
    private var player: MediaPlayer? = null
    private val held = ArrayList<Pair<String, ((Boolean) -> Unit)?>>()

    /**
     * Kêu "ting ting" rồi đọc [text]. Trong lúc "ting ting" đang kêu, các câu đến thêm được gom lại và đọc nối tiếp sau cùng một tiếng "ting ting"
     * (tối đa 5). [done] như ở [speak]. Tiếng "ting ting" lỗi thì bỏ qua, vẫn đọc.
     */
    fun play(c: Context, text: String, done: ((Boolean) -> Unit)? = null) {
        if (chiming) { if (held.size < MAX_WAITING) held.add(Pair(text, done)) else done?.invoke(false); return }
        chiming = true; held.add(Pair(text, done))
        start(c)                                                         // khởi tạo giọng đọc song song với tiếng "ting ting"
        chime(c) {
            chiming = false
            val all = ArrayList(held); held.clear()
            all.forEach { (t, cb) -> speak(c, t, cb) }
        }
    }

    /** Phát tiếng "ting ting"; [then] được gọi đúng một lần khi kêu xong, lỗi, hoặc quá thời gian chờ. */
    private fun chime(c: Context, then: () -> Unit) {
        var fired = false
        var mp: MediaPlayer? = null
        fun finish() {
            if (fired) return
            fired = true
            try { mp?.release() } catch (e: Exception) { }
            if (player === mp) player = null
            then()
        }
        try {
            val p = MediaPlayer.create(c.applicationContext ?: c, R.raw.ting_ting)
            if (p == null) { finish(); return }
            mp = p; player = p
            p.setOnCompletionListener { finish() }
            p.setOnErrorListener { _, _, _ -> finish(); true }
            p.start()
            Handler(Looper.getMainLooper()).postDelayed({ finish() }, CHIME_TIMEOUT_MS)
        } catch (e: Exception) { finish() }
    }

    /** Giải phóng giọng đọc và tiếng "ting ting" (khi dịch vụ đọc thông báo dừng). */
    fun shutdown() {
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) { }
        try { player?.release() } catch (e: Exception) { }
        tts = null; state = 0; waiting.clear(); player = null; chiming = false; held.clear()
    }

    private fun silent(c: Context): Boolean = try {
        val m = (c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.ringerMode
        m != null && m != AudioManager.RINGER_MODE_NORMAL
    } catch (e: Exception) { false }

    /**
     * Gọi sau khi vừa tự ghi [tx]: báo nếu đang bật, thông báo còn mới và máy không ở chế độ im lặng (khi đã chọn tôn trọng).
     * [postTime] là lúc thông báo đến theo đồng hồ máy (không dùng giờ in trong nội dung vì có thể lệch múi giờ).
     */
    fun announce(c: Context, tx: BankTx, postTime: Long = tx.time, now: Long = System.currentTimeMillis()) {
        if (!enabled(c)) return
        if (now - postTime > RECENT_MS) return
        if (quiet(c) && silent(c)) return
        play(c, VietSpeech.sentence(tx.income, tx.amount))
    }
}
