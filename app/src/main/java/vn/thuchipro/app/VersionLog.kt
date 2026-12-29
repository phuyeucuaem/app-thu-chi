package vn.thuchipro.app

/**
 * Lịch sử phiên bản hiển thị trong app (tab Khác -> Lịch sử phiên bản, bấm dòng hoặc dấu "!").
 * Mỗi bản giao mới được script phat-hanh.py thêm một mục Ở ĐẦU danh sách (mới nhất trước); mục đầu tiên luôn trùng [AppInfo.VERSION].
 */
class VersionNote(val version: String, val title: String, val date: String, val changes: List<String>)

object VersionLog {
    val items: List<VersionNote> = listOf(
        // PHAT-HANH-THEM-O-DAY (script tự chèn bản mới ngay dưới dòng này, đừng xóa dòng này)
        VersionNote("1.8", "Lịch sử phiên bản", "29/12/2026", listOf(
            "Tab Khác có mục Lịch sử phiên bản kèm dấu !, bấm để xem từng bản đã cập nhật gì",
            "Dòng phụ vẫn hiện bản đang dùng, ví dụ Thu Chi v1.8 - Lịch sử phiên bản",
            "Từ nay mỗi bản mới tự được ghi thêm vào lịch sử này",
        )),
        VersionNote("1.7", "Lọc mã ngân hàng", "29/12/2026", listOf(
            "Tự ghi MB Bank chỉ giữ tên người chuyển / nhận, nội dung chuyển khoản và giờ giao dịch",
            "Lọc bỏ mã tài khoản, Ma GD, mã tham chiếu, MBCT, MBVCB và câu \"CT tu ... toi ... tai MB\"",
            "Ghi chú các khoản đã tự ghi trước đó được lọc lại một lần",
        )),
        VersionNote("1.6", "Chuyển mục sang Khác", "29/12/2026", listOf(
            "Thu chi lặp lại và Tự ghi từ MB Bank chuyển sang tab Khác (nhóm Tự động ghi)",
            "Tab Tiện ích còn Tính lương, Sự kiện & Nhắc nhở, Sổ nợ",
        )),
        VersionNote("1.5", "Tự ghi MB Bank", "29/12/2026", listOf(
            "Tự ghi thu / chi từ thông báo biến động số dư của MB Bank, đúng số tiền và giờ giao dịch",
            "Thông báo \"Đã ghi\" có nút Hoàn tác; một giao dịch không bị ghi hai lần",
            "Luật gán mục theo từ khóa, Thử đọc và nhật ký gần đây",
            "Hướng dẫn cấp quyền truy cập thông báo ngay trong app",
        )),
        VersionNote("1.4", "Lặp lại Sổ nợ Xuất Excel", "", listOf(
            "Thu chi lặp lại: tự ghi đúng hạn theo ngày / tuần / tháng / năm",
            "Sổ nợ: cho vay và đi vay, trả dần, nhắc hạn trả bằng chuông",
            "Xuất Excel (.xlsx): giao dịch, theo tháng, theo mục, sổ nợ",
            "Sao lưu dữ liệu gồm cả khoản lặp lại và sổ nợ",
        )),
        VersionNote("1.3", "Widget sự kiện sắp tới", "", listOf(
            "Widget thứ hai hiện các sự kiện sắp tới kèm giờ, âm lịch và đếm ngược",
            "Bấm mở mục Sự kiện, dấu + để thêm nhanh",
        )),
        VersionNote("1.2", "Màn hình báo thức", "", listOf(
            "Sự kiện báo toàn màn hình kiểu đồng hồ báo thức, cả khi khóa máy",
            "Nút Lặp lại 5 phút và thanh trượt để dừng; chuông lặp lại đến khi dừng",
        )),
        VersionNote("1.1", "Hiện tên phiên bản", "", listOf(
            "Hiện số phiên bản và tên bản trong tab Khác",
        )),
        VersionNote("1.0", "Nhạc chuông dài", "", listOf(
            "Nhạc chuông dài khoảng 32 giây cho thông báo sự kiện, đổi được nhạc chuông",
            "Bảng lịch tháng và sự kiện sắp tới ở trang Sự kiện",
            "Icon mới, nút sửa khoản thu chi, Tính lương, sao lưu Telegram",
        )),
    )
}
