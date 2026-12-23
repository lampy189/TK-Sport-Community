# Thông báo đẩy cho TK Sport Android

1. Dùng ứng dụng Android có package `com.tksport.app` trong cùng dự án Firebase với máy chủ TK Sport. Tải cấu hình Android từ Firebase Console và đặt vào `app/google-services.json`. Git bỏ qua file này. Không đưa khóa service account vào Android.
2. Đồng bộ Gradle và build lại. Khi chưa có file, app vẫn dùng API thông báo trực tiếp. Bản build có cấu hình Firebase cần tải plugin Google Services ở lần đầu.
3. Kiểm tra phía máy chủ đã bật `Firebase:Enabled`, đúng `Firebase:ProjectId` và có thông tin xác thực máy chủ. Người quản trị cấu hình phần này trên máy chủ.
4. Trên thiết bị có Google Play services, đăng nhập Player, vào **Cá nhân → Bật thông báo đẩy** và cấp quyền nếu được hỏi. Ứng dụng gửi token qua `POST /api/community/fcm-token`. Khi tắt hoặc đăng xuất, app dừng nhận trên thiết bị và yêu cầu Firebase xóa token. App cũng gửi DELETE /api/notifications/device với token đã đăng ký khi phiên đăng nhập còn hiệu lực. Nếu mất kết nối, việc xóa trên máy chủ có thể chưa hoàn tất.
5. Để kiểm tra, dùng tài khoản thử nghiệm và đưa app xuống nền. Tạo một sự kiện được máy chủ hỗ trợ, chẳng hạn gửi tin nhắn từ tài khoản thử nghiệm thứ hai. Payload dữ liệu dùng `title` và `body`. Chạm thông báo để mở mục Thông báo. Khi phiên hết hạn, đăng nhập lại. Kiểm tra cả trường hợp từ chối quyền và tắt nhận thông báo.

Tài liệu [Firebase Cloud Messaging cho Android](https://firebase.google.com/docs/cloud-messaging/android/client).
