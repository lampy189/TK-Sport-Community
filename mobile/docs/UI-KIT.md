> Cập nhật: màn hình chính đã nối API thật. Các mục bản mẫu bên dưới mô tả giai đoạn thiết kế và UiKitActivity; xem [API-INTEGRATION.md](API-INTEGRATION.md) cho cách chạy hiện tại.

# Bộ giao diện TK Sport

Bộ nền tảng Java + XML dùng Material 3 đã có trong dự án. Màu chủ đạo ban đầu là xanh lá; có thể đổi tập trung mà không sửa từng màn hình.

## Tài nguyên dùng chung

- `res/values/colors.xml`, `res/values-night/colors.xml`: màu theo ý nghĩa (primary, surface, on_surface, muted, outline, error).
- `res/values/themes.xml`: theme DayNight và style mặc định cho MaterialButton, TextInputLayout, MaterialCardView.
- `res/values/dimens.xml`: khoảng cách 4/8/16/24/32dp, bo góc 16dp, chiều cao điều khiển tối thiểu 48dp.
- `res/values/styles.xml`: Headline, Title, Body, Caption; nút chính, viền, chữ; ô nhập viền; thẻ viền.
- `res/layout/activity_main.xml`: màn hình giới thiệu thành phần tạm thời, thay cho Hello World; chưa phải trang chủ nghiệp vụ.

## Cách dùng

MaterialButton tự nhận style nút chính từ theme. Nút phụ dùng `style="@style/Widget.TKSport.Button.Outlined"`, nút chữ dùng `Widget.TKSport.Button.Text`.

TextView dùng `android:textAppearance="@style/TextAppearance.TKSport.Body"`. Dùng Title cho tiêu đề nhóm, Headline cho tiêu đề màn hình, Caption cho thông tin phụ.

TextInputLayout chứa TextInputEditText và nhận style từ theme. Đặt hint trên TextInputLayout, inputType trên EditText; gọi setError khi có lỗi thật và setError(null) khi lỗi đã được xử lý.

MaterialCardView nhận style từ theme. Nội dung thẻ dùng padding `@dimen/tk_space_md`. Chỉ gắn click khi có hành động thực tế.

Dùng wrap_content cho chiều cao nội dung và sp cho cỡ chữ; không dùng màu cố định trong layout. Đặt nội dung người dùng đọc trong strings.xml.

## Kiểm tra bản mẫu

Chạy app để xem bộ thành phần. Ba nút đang hoạt động chỉ hiển thị Snackbar minh họa; nút hết chỗ bị vô hiệu hóa. Ô email luôn hiển thị lỗi mẫu, không thực hiện xác thực. Thẻ buổi chơi dùng dữ liệu minh họa. Thanh tải chạy liên tục để xem trạng thái loading.

Đổi chế độ sáng/tối của thiết bị; thử cỡ chữ lớn, cuộn toàn bộ trang và mở bàn phím. MainActivity xử lý insets của thanh hệ thống và bàn phím. Màn hình nghiệp vụ về sau cần chuyển trạng thái qua ViewModel theo ARCHITECTURE.md.

## Thẻ có ảnh, thông báo và mua hàng

- `res/layout/item_session_card.xml`: ảnh sân, trạng thái, tiêu đề, thời gian/địa điểm, giá và nút tham gia.
- `res/layout/item_notification_card.xml`: trạng thái chưa đọc/đã đọc, tiêu đề, nội dung, thời gian và nút đánh dấu đã đọc. Bản mẫu giữ trạng thái khi Activity được tạo lại.
- `res/layout/item_product_card.xml`: ảnh sản phẩm, nhóm hàng, tên, giá, tồn kho và nút mua/thêm giỏ hàng.

Dùng `<include layout="@layout/item_session_card" />` cho một thẻ hoặc inflate layout trong adapter khi có danh sách. Các view có ID để bind dữ liệu; khi dùng nhiều thẻ, tìm view trong root của từng item.

Ảnh hiện là vector minh họa cục bộ (`illustration_court`, `illustration_racket`), không cần mạng. Khi có dữ liệu thật, bind ảnh vào `session_image`/`product_image`, giữ placeholder và cập nhật contentDescription theo nội dung. Không dùng giá minh họa để tạo đơn thật.

Nút mua mở hộp thoại xem thử; thêm giỏ chỉ hiện Snackbar minh họa. Thanh toán hàng hóa và đăng ký buổi chơi tiếp tục là hai luồng riêng khi triển khai nghiệp vụ.

## Đăng nhập và khung trang chủ

Launcher hiện là `presentation/auth/LoginActivity`, dùng `activity_login.xml`. Màn hình chọn cơ sở và giữ hai lối Google/Email theo PROJECT_CONTEXT (Login correction, 10 Nov 2026), SCR/FR-01 và UC-49 trong SRS. Không thêm mật khẩu TKSC hoặc lựa chọn vai trò.

Đây là bước triển khai UI: danh sách cơ sở là dữ liệu mẫu, hai nút xác thực chỉ báo chưa tích hợp. Nút riêng “Xem thử trang chủ” mở MainActivity, không tạo session, token hoặc tài khoản. Chưa gọi API và chưa xác thực người dùng.

MainActivity có 5 tab: Trang chủ, Buổi chơi, Mua hàng, Thông báo, Cá nhân. Bộ lọc môn, số lượng giỏ mẫu và trạng thái đã đọc hoạt động cục bộ, giữ qua việc tái tạo Activity. Các hành động tham gia/mua mở thông tin minh họa; không tạo đơn. Cá nhân có lối trở về đăng nhập. Bộ UI cũ giữ tại UiKitActivity/activity_ui_kit.xml, không exported.

Tích hợp tiếp theo: backend hiện nhận POST /api/auth/google kèm CSRF và dùng cookie, redirect về web; chưa triển khai hợp đồng callback/session Android. Cần chốt luồng OAuth native và địa chỉ backend trước khi nối AuthRepository/ViewModel. Không tái sử dụng dev-login như đăng nhập production, không tự mở WebView thu thập mật khẩu, không giả định API cấp JWT.

Kiểm tra thủ công: chọn cơ sở → xem thử → lần lượt mở 5 tab → đổi môn → thêm giỏ → đọc thông báo → xoay màn hình → trở về đăng nhập. Kiểm tra thêm theme tối, font lớn và Back hệ thống. Build/lint đã chạy; chưa xác minh hiển thị trên emulator.

