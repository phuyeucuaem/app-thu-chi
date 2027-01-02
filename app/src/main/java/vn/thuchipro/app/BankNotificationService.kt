package vn.thuchipro.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Đọc thông báo của MB Bank để tự ghi thu chi ([BankAuto]). Android chỉ chạy dịch vụ này sau khi người dùng cấp quyền "Truy cập thông báo".
 * Dịch vụ không bao giờ để lỗi làm sập: thông báo nào xử lý lỗi thì bỏ qua.
 */
class BankNotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) { handle(sbn) }

    override fun onDestroy() {
        try { BankVoice.shutdown() } catch (e: Exception) { }
        super.onDestroy()
    }

    /** Dịch vụ vừa được nối (bật quyền, khởi động máy...): xét cả các thông báo đang nằm trên thanh thông báo; thông báo đã xử lý sẽ bị nhận ra là trùng. */
    override fun onListenerConnected() {
        try { activeNotifications?.forEach { handle(it) } } catch (e: Exception) { }
    }

    private fun handle(sbn: StatusBarNotification?) {
        try {
            if (sbn == null || sbn.packageName == packageName) return
            val n = sbn.notification ?: return
            val ex = n.extras ?: return
            val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
            BankAuto.onNotification(applicationContext, sbn.packageName, title, text, sbn.postTime, (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0)
        } catch (e: Exception) { }
    }
}
