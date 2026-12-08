# ThuChi Pro – Android

Ứng dụng quản lý thu chi tiếng Việt, giao diện tối, lưu dữ liệu cục bộ và có xuất/nhập bản sao JSON.

## Tính năng
- Ghi nhanh THU / CHI, số tiền, nguồn thu hoặc mục đích chi, ghi chú.
- Tự tính số dư, tổng thu và tổng chi.
- Danh sách giao dịch gần đây; nhấn giữ một giao dịch để xóa.
- Sao lưu ra tệp JSON và khôi phục từ tệp JSON qua bộ chọn tệp Android.
- Widget màn hình chính tối giản chỉ hiển thị Tổng thu, Tổng chi và hai nút THU / CHI; đã bỏ tiêu đề và số dư hiện tại khỏi widget. Nhấn THU mở biểu mẫu nhập số tiền + nguồn thu; nhấn CHI mở biểu mẫu nhập số tiền + mục đích chi + ghi chú. Widget tự cập nhật sau khi lưu giao dịch.
- Dữ liệu lưu trong SharedPreferences riêng của ứng dụng; không cần Internet hoặc tài khoản.

## Tạo APK KHÔNG cần Android Studio

**Cách 1 – GitHub Actions (không cần cài gì trên máy):**
1. Giải nén zip, tạo một repository mới trên GitHub rồi tải **nội dung bên trong** thư mục `ThuChiPro` lên (để `gradlew` nằm ngay ngoài cùng repo, không nằm trong thư mục con). Nhớ giữ thư mục `.github`; nếu máy ẩn thư mục này, dùng **Add file → Create new file**, gõ tên `.github/workflows/build-apk.yml` rồi dán nội dung file đó vào.
2. Vào tab **Actions** (thanh menu phía trên repository) → **Build APK** ở cột trái → chờ chạy xong (khoảng 3–5 phút). Có thể bấm **Run workflow** để chạy lại.
3. Mở lần chạy vừa xong → mục **Artifacts** → tải `ThuChiPro-apk` (giải nén ra `app-debug.apk`).

**Cách 2 – Chạy trên máy tính (cần JDK 17+ và Internet, tự tải Android SDK lần đầu):**
- Windows: bấm đúp `build.bat`.
- Linux / macOS: `./build-apk.sh`.
- Kết quả: file `ThuChiPro.apk` ngay trong thư mục dự án.

Chép APK sang điện thoại và cài; nếu máy hỏi, hãy cho phép "Cài ứng dụng từ nguồn không xác định".

## Nhập liệu
- Ô **Số tiền**: hiện bàn phím số, chỉ nhận chữ số.
- Ô **Nguồn thu / Mục đích chi** và **Ghi chú**: hiện bàn phím chữ. Phím Next/Xong trên bàn phím chuyển ô và lưu.
- Bàn phím tự bật khi mở biểu mẫu (kể cả khi nhấn THU / CHI từ widget).

## Tạo APK bằng Android Studio (tùy chọn)

1. Cài Android Studio bản ổn định và Android SDK Platform 35.
2. Giải nén thư mục `ThuChiPro`.
3. Android Studio → **Open** → chọn thư mục `ThuChiPro`.
4. Chờ Gradle Sync hoàn tất.
5. Chọn **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
6. APK debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`.

Có thể dùng Android Studio để cài trực tiếp lên điện thoại qua USB. Để tạo bản phát hành có chữ ký riêng: **Build → Generate Signed Bundle / APK**.

## Thêm widget
Sau khi cài ứng dụng, nhấn giữ vùng trống trên màn hình chính Android → **Tiện ích/Widgets** → tìm **ThuChi Pro** → kéo widget ra màn hình chính.

## Sao lưu và khôi phục
Trong ứng dụng, kéo xuống phần **SAO LƯU DỮ LIỆU**. Chọn **Xuất bản sao** để lưu tệp JSON vào vị trí bạn chọn. Khi cần phục hồi, chọn **Khôi phục** và chọn tệp JSON trước đó. Khôi phục sẽ thay thế danh sách giao dịch hiện tại.

## Yêu cầu
- Android 6.0 (API 23) trở lên.
- Build với JDK 17 trở lên và Android Gradle Plugin 8.7.3.
