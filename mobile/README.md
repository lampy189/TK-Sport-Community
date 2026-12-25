# TK Sport Mobile

Ứng dụng Android native dùng Java và XML.

Đọc [tài liệu kiến trúc](docs/ARCHITECTURE.md) để xem cấu trúc package, sơ đồ phụ thuộc và quy trình thêm chức năng.

Mở thư mục này bằng Android Studio và chạy Gradle Sync. Launcher hiện nằm tại `com.tksport.app.presentation.auth.LoginActivity`.


Kết nối backend và emulator: [API-INTEGRATION.md](docs/API-INTEGRATION.md).
Bản debug kết nối trực tiếp tới backend HTTPS trên máy tính qua Android Emulator. Trên Android 17 trở lên, hãy cấp quyền mạng cục bộ. Nếu backend đã chạy ở cổng 7207, mở app trực tiếp. Để khởi động backend và thiết lập chuyển tiếp cổng dự phòng, mở emulator rồi chạy `.\tools\start-mobile.ps1` trong PowerShell để nối lại cổng 7207 và dùng lại hoặc khởi động backend HTTPS. Nếu script khởi động backend, giữ Terminal mở và nhấn Ctrl+C trước khi chạy F5 trong Visual Studio.
