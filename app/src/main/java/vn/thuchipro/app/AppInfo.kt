package vn.thuchipro.app

/**
 * Số phiên bản và tên của bản đang giao. Đây là NƠI DUY NHẤT ghi số phiên bản:
 *  - build.gradle.kts đọc VERSION ở đây làm versionName (hiện trong Cài đặt > Ứng dụng của Android),
 *  - màn hình tab Khác hiển thị "Thu Chi vVERSION - TITLE",
 *  - tên file zip và tin nhắn giao bản cũng dùng đúng "Thu Chi vVERSION - TITLE".
 * Mỗi bản mới: tăng VERSION và đổi TITLE ở đây (đừng sửa số ở chỗ khác).
 */
object AppInfo {
    const val VERSION = "2.1"
    const val TITLE = "Ting ting thanh toán"
    const val LABEL = "Thu Chi v$VERSION - $TITLE"
}
