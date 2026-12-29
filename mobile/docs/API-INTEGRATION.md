# Kết nối Android với API TKSC

## Chạy local trên emulator bằng HTTPS

1. Giữ backend ở profile **https** trong Visual Studio (cổng 7207). Không đổi Vite proxy hoặc cấu hình web.
2. Mở emulator trong Android Studio.
3. Build và chạy bản debug. Trên Android 17 trở lên, cho phép truy cập mạng cục bộ. App giữ URL `https://localhost:7207` và kết nối tới máy tính qua `10.0.2.2` trên Android Emulator. Khi mở lại emulator, chỉ cần đảm bảo backend đang chạy.

Nếu cần cập nhật chứng chỉ hoặc dùng chuyển tiếp cổng khi chưa cấp quyền, chạy trong mobile:

```powershell
.\tools\connect-emulator.ps1
```

Chỉ khi dùng phương án dự phòng `adb reverse` mới cần chạy lại script sau mỗi lần khởi động emulator.

Script xuất **chỉ chứng chỉ công khai** ASP.NET HTTPS từ Windows CurrentUser/My vào `app/src/debug/res/raw/tksport_dev_certificate.cer`, không xuất private key, không cài hoặc đổi chứng chỉ hệ thống. Nếu có nhiều chứng chỉ hợp lệ, chỉ định `-CertificateThumbprint` tương ứng với backend. Sau khi thay/gia hạn chứng chỉ, chạy lại script và build/cài lại app.

Debug network security config chỉ tin cậy chứng chỉ đó cho **localhost**. Xác minh hostname và TLS vẫn bật; HTTP bị chặn. Release không chứa chứng chỉ/config debug, dùng trust hệ thống với tên miền HTTPS thật.

App tải cơ sở thật từ `/api/auth/centers`. Chọn cơ sở rồi đăng nhập. Debug có nút **Đăng nhập Development** dùng API dev-login sẵn có; chỉ nhận tài khoản Player đã tồn tại. Release ẩn nút này và backend Production chặn endpoint đó.

## Google native

- App dùng Android Credential Manager/GetSignInWithGoogleOption, không mở WebView nhập mật khẩu.
- Hai endpoint mới `/api/auth/mobile/challenge` và `/api/auth/mobile/google` là cầu nối duy nhất được bổ sung. API web Google hiện tại giữ nguyên.
- Server trả web client ID đã cấu hình và nonce 5 phút. Google ID token được xác minh chữ ký, issuer, audience, thời hạn và nonce dùng một lần; cần đúng cookie challenge và CSRF trước khi tạo phiên.
- `GoogleSignIn` hiện có xử lý account/role/linking; cổng Player được áp dụng phía server. Không thay database, không tự liên kết bằng email.
- Cookie phiên được dùng lại cho các API nghiệp vụ và kiểm tra account hiện có. Cookie chỉ giữ trong RAM; đóng tiến trình app sẽ phải đăng nhập lại. ID token không lưu trên thiết bị hoặc ghi log.

Trong Google Cloud project tương ứng web client ID, cần OAuth client loại Android cho package `com.tksport.app` và SHA-1 của signing certificate. Debug certificate trên máy này:

```
26:BD:34:FC:24:18:F6:36:FA:25:F6:A9:1E:CD:EE:F0:FC:F3:B7:6E
```

Emulator cần Google Play Services và tài khoản Google. Server đã có web Google config; chưa xác minh client Android trong Google Cloud hoặc đăng nhập Google tương tác thực tế. Client ID được tải từ backend; không đặt client secret trong APK.

## API đã nối

| Chức năng | API |
| --- | --- |
| Cơ sở / kiểm tra phiên / đăng xuất | `/api/auth/centers`, `/api/auth/me`, `/api/auth/logout` |
| Buổi chơi | `GET /api/sessions` (Social, hôm nay đến 14 ngày tới), `GET /api/sessions/{id}`, `POST /api/sessions/{id}/register` (1–8 vé theo số chỗ còn lại, tối đa 8 người tính cả chỗ đã có theo quy tắc server) |
| Đơn buổi chơi / checkout / cập nhật | `/api/v1/commerce/payment/orders/{id}`, `/process`, `/refresh` |
| Vé của tôi | `/api/v1/commerce/payment/tickets` |
| Sản phẩm / ảnh | `/api/v1/store/products`, `/api/products/{id}/image` |
| Tạo đơn giỏ hàng | `/api/v1/store/orders/cart`, với Idempotency-Key giữ nguyên khi retry cùng giỏ |
| Đơn hàng cá nhân / checkout / cập nhật | `/api/v1/commerce/my-goods-orders`, `/{id}`, `/{id}/payment-instructions`, `/{id}/refresh` |
| Thông báo | `/api/notifications`, `/{id}/read` |
| Hồ sơ | `/api/profile/me` |

Hai loại đơn và đường thanh toán giữ tách biệt. Người dùng xem giỏ/tổng dự kiến và xác nhận trước khi tạo đơn. Giá/quyền/tồn kho/điều kiện tham gia do server quyết định. Thanh toán mở URL HTTPS do server trả về; trạng thái thanh toán đọc lại từ server, không tự coi thao tác quay về app là đã trả tiền.

Không tự retry POST đăng ký/checkout. Nếu mất mạng sau thao tác tạo đơn, kiểm tra Vé của tôi/Đơn mua hàng trước khi gửi lại. Giỏ hàng có idempotency riêng. Thông báo hiện tải khi refresh và cập nhật sau đánh dấu đọc; chưa tích hợp push Firebase/SSE. Ảnh buổi chơi vẫn là placeholder vì SessionSummary chưa có trường ảnh; ảnh sản phẩm tải qua API thật, lỗi ảnh giữ placeholder.

## Kiến trúc

`LoginActivity/MainActivity -> RequestViewModel -> SportRepository -> ApiSportRepository -> ApiClient`.

Domain dùng Java thuần; DTO JSON được map trong data. ViewModel chạy tác vụ qua executor, phát loading/error/data theo lifecycle. UI không gửi request trực tiếp; ảnh sản phẩm sử dụng loader riêng qua container. Lỗi 401 quay lại đăng nhập. Không vô hiệu hóa kiểm tra TLS.

Release dùng `-PTKSC_API_URL=https://your-api-host`, mặc định chưa cấu hình là `https://api.invalid`; chỉ cho phép HTTPS. HTTP bị chặn ở cả debug và release.

## Kiểm thử

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.tksport.app.ApiIntegrationTest' '-Pandroid.testInstrumentationRunnerArguments.liveApi=true'
```

Test Android live chỉ đọc danh sách cơ sở và thử tài khoản không tồn tại để xác minh CSRF; fixture kiểm tra giỏ hàng và ánh xạ ID/số tiền thanh toán, không tạo giao dịch thật. Backend có MobileAuthTests kiểm tra cookie, CSRF, nonce, verified email, token giả và cấu hình thiếu.

## Bổ sung kiểm tra

- Giữ thông tin đơn đang thanh toán qua việc tái tạo Activity; đọc lại trạng thái khi quay về từ trình duyệt.
- Không hiện nút thanh toán cho đơn Paid/Cancelled/Expired/Refunded/Completed; có unit test cho các trạng thái này.
- Tên cơ sở đang chọn lấy từ phiên API, không dùng tên mẫu. Ảnh sản phẩm có cache theo màn hình và đi qua repository.
- Emulator đã kiểm tra được hình ảnh bằng chế độ GPU phần mềm `-gpu swiftshader`; chế độ đồ họa cũ cho ảnh chụp đen dù view vẫn tồn tại.
- Kết quả Android: 5 instrumented tests đạt, 1 bài kiểm tra tài khoản thật bỏ qua khi chưa truyền `playerEmail`; 2 unit tests đạt (gồm bài mẫu có sẵn). Muốn kiểm tra tài khoản thật thêm `-Pandroid.testInstrumentationRunnerArguments.playerEmail=EMAIL_PLAYER` và `-Pandroid.testInstrumentationRunnerArguments.centerId=ID_CO_SO` vào lệnh connectedDebugAndroidTest. Bài này chỉ đăng nhập, đọc dữ liệu và đăng xuất.

## Kiểm tra HTTPS (10/12/2026)

Kiểm thử live xác minh phản hồi HTTPS dùng đúng chứng chỉ debug đã đóng gói, tải cơ sở/CSRF qua TLS, đồng thời kiểm tra chứng chỉ này không được tự động tin cậy cho host khác (`127.0.0.1`). Không thay đổi cấu hình web hoặc backend.

Kết quả xác minh cuối: build/lint đạt. Gradle test runner lần đầu bị crash trước khi chạy test; chạy trực tiếp bằng `adb shell am instrument` sau khi cài APK test đã hoàn tất: 7 bài đạt, 1 bài kiểm tra Player thật bỏ qua vì chưa có `playerEmail`. Hai bài TLS (đúng chứng chỉ localhost và không mở rộng trust sang host khác) đều đạt. Hash Vite config và launchSettings.json trước/sau giống nhau.

