# Staff trên Android

Trang chính dùng StaffActivity. Mỗi mục mở StaffModuleActivity với một trang React đóng gói sẵn, hiển thị bằng Android System WebView. Các màn hình dùng dữ liệu từ API của app. Không cần chạy Vite trên điện thoại hoặc máy tính khi dùng APK.

## Chạy thử

Dùng bản debug với backend Development hoặc Testing. Ở màn hình đăng nhập chọn “Nhân viên · Đăng nhập demo”, nhập email của tài khoản Staff đã tồn tại. Để trống cơ sở để hệ thống dùng nơi được phân công. Phiên được kiểm tra bằng /api/auth/me. Không đưa tài khoản thật hoặc cookie vào mã nguồn hay bộ kiểm thử.

Google trên endpoint mobile hiện chỉ chấp nhận Player. APK release không bật đăng nhập thử nghiệm. Muốn đăng nhập Staff mới trên production cần hỗ trợ xác thực từ backend.

## Đóng gói lại giao diện

Các tệp nguồn dành riêng cho mobile nằm trong staff-ui. APK dùng bản đã đóng gói trong app/src/main/assets/staff. Để cập nhật các trang từ phiên bản web cùng máy, chạy lệnh sau tại thư mục mobile với Node và các thư viện frontend đã cài trong ../fe_da/node_modules.

```powershell
node staff-ui/build.mjs
.\gradlew.bat :app:assembleDebug
```

Script đọc các thành phần React và mẫu nhập kho từ frontend. Vite chạy với write tắt. Script chỉ ghi các tài nguyên trong thư mục assets của Android. Kiểm tra các thay đổi API và bộ lọc StaffBridge khi đồng bộ phiên bản mới.

## Kiểm thử

StaffJourneyTest dùng VariantApi của bản debug và dữ liệu mô phỏng. Kiểm tra thêm trên môi trường thử nghiệm có cơ sở được phân công trước khi triển khai.

- Nhận ca, kiểm tra lịch và thông báo trên thiết bị khác.
- Quét SKU, tạo đơn, kiểm tra tiền mặt hoặc chuyển khoản, giao nhận và in lại hóa đơn.
- Nhập mẫu Excel, kiểm tra lỗi từng dòng, kiểm kê, cấp phát và thu hồi vật tư.
- Kiểm tra trao đổi kèm ảnh, đối soát, sự cố sân, đổi vé, hoàn tiền và gửi yêu cầu ngoại lệ.
- Đối chiếu tổng theo cơ sở, ngày và bản in PDF với web.

