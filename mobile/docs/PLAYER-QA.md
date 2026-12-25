# Kiểm tra Android Player trước khi phát hành

Ngày kiểm tra 17/12/2026. Dùng emulator Small_Phone và backend HTTPS của máy phát triển.

## Kết quả

- 4 kiểm thử JVM đạt. Trên emulator, 55 bài đạt, 1 bài bỏ qua, 0 lỗi. Bài playerHomeReadsExistingAccountWhenProvided cần tài khoản Player thử nghiệm.
- Lint debug và release đều có 0 lỗi, 5 cảnh báo liên quan đến công cụ lint, phiên bản thư viện và khai báo phụ thuộc Gradle.
- Đã biên dịch Java release. Chưa ký hay tạo APK phát hành.
- Kiểm tra HTTPS thật gồm danh sách cơ sở, dữ liệu buổi chơi, xác minh chứng chỉ, quyền truy cập khi chưa đăng nhập. Kiểm thử giao diện đăng nhập dùng phiên giả lập khi đi vào trang chủ.
- PlayerJourneyTest dùng dữ liệu trong tiến trình debug. Các luồng gồm đặt 2 vé và kiểm tra QR nhóm, tạo đơn từ giỏ hàng, mở đơn từ thông báo, mở hội thoại, câu hỏi AI, xoay màn hình khi sửa hồ sơ rồi lưu, đăng xuất. Không chuyển tiền hay gửi tin cho người thật.

## Chạy lại

Mở emulator, chạy backend HTTPS cổng 7207 rồi dùng PowerShell tại thư mục mobile.

```powershell
.\tools\verify-player.ps1 -Serial emulator-5554 -LiveApi
```

Có thể thêm `-Offline` nếu Gradle đã có đủ thư viện. Bỏ `-LiveApi` để bỏ qua các bài cần máy chủ. Script cài lại APK debug và APK kiểm thử, ghi kết quả Android vào `app/build/player-run.txt`. Hai bài thao tác hộp thoại dùng API 29 trở lên.

## Trước khi phân phối

- Đặt `TKSC_API_URL` trỏ đến máy chủ HTTPS triển khai. Bản release kiểm tra hiện dùng `https://api.invalid`. Kiểm tra lại trên điện thoại thật mà không dùng adb reverse.
- Cấu hình ký release và đối chiếu chứng chỉ ký với OAuth Android cho `com.tksport.app`. Kiểm thử Google với tài khoản Player được phép sử dụng.
- Để dùng push, thực hiện hướng dẫn trong `app/FIREBASE.md` và xác nhận nhận thông báo khi app chạy nền.
- Chạy thử giao dịch trên môi trường thử nghiệm, xác minh trạng thái payOS và QR, kiểm tra hủy, đổi, hoàn tiền, hóa đơn và nhận hàng. Dùng tài khoản thử riêng cho hai người chơi và nhân viên hỗ trợ.
- Kiểm tra nguồn trả lời chatbot, tệp đính kèm và trường hợp mất mạng trong khi gửi.
