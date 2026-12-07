# Thuê sân riêng theo các slot liên tiếp

Yêu cầu cập nhật ngày 06/12/2026 mở rộng UC-06, UC-08, UC-11 và thay đổi UC-16
đối với thuê riêng: hiển thị slot trống ngay trên màn hình Lịch social, chọn nhiều
slot nối tiếp của cùng sân, lựa chọn cần trọng tài, không điểm danh.

## Hành vi

UI mới nhất: danh sách thẻ sân có ảnh giống lịch social, nhóm theo ngày tăng dần.
Chỉ render sân/ngày còn ít nhất một slot thuê riêng hợp lệ; mỗi thẻ liệt kê giờ trống,
select giờ bắt đầu và thời lượng, yêu cầu trọng tài và nút Đặt sân tại chỗ.
Bộ lọc Ngày thuê sân đồng bộ với bộ lọc ngày của lịch. Mặc định chỉ hiện hôm nay
(theo múi giờ Việt Nam); chọn ngày khác thay toàn bộ danh sách sang ngày đó.
Không có chế độ tất cả ngày. Nút Hôm nay quay lại ngày hiện tại; ngày hết chỗ có trạng thái trống.
Xác nhận giữ sân ở cấp danh sách để không mất nút thanh toán khi thẻ hết slot trống.


UI cập nhật 07/12/2026: một thanh select Sân/ngày → Giờ bắt đầu → Thời lượng.
Nút Đặt sân luôn hiển thị ngay dưới thanh chọn, chỉ bật khi chọn đủ thông tin hợp lệ.
Mobile dùng nút toàn chiều ngang và khoảng trống dưới để tránh nút chat che thao tác.
Thay đổi giờ bắt đầu xóa thời lượng cũ. Thay thế cách trải nhiều nút giờ/thời lượng trước đó.


Cập nhật cách chọn: bấm giờ bắt đầu, sau đó bấm nút thời lượng (2 giờ, 4 giờ, 6 giờ…).
Mỗi nút ghi rõ khoảng giờ và tổng giá, tự chọn tất cả slot liền nhau; không hiện thời lượng
vượt qua slot đã bận hoặc khoảng chưa có lịch. Đổi giờ bắt đầu sẽ xóa thời lượng cũ.


- Khối Thuê sân riêng nằm ngay trên danh sách; dùng bộ lọc môn/ngày/giờ hiện có.
- Chỉ hiện slot đã mở, chưa bắt đầu, có giá và hoàn toàn chưa có vé hoặc giữ chỗ còn hạn.
  Ví dụ 8–10, 10–12 trống và 12–14 có người đặt: chỉ hai slot đầu được chọn.
- Chọn 1–12 slot cùng sân, ngày và môn, giờ kết thúc slot trước bằng giờ bắt đầu slot sau.
  Không nối qua khoảng bận hoặc khoảng chưa có lịch. Slot lấy từ các buổi đã được mở bán;
  không tự sinh lịch thuê ngoài các buổi hiện có.
- Một đơn payOS cho toàn bộ lựa chọn. Giá mỗi slot = giá vé hiệu lực × sức chứa;
  lựa chọn trọng tài ghi nhận nhu cầu, không tự cộng phí hoặc tự phân công trọng tài.
- Có checkbox Cần trọng tài trên danh sách và khi bao sân từ chi tiết.
  Checkout, lịch sử và lịch được phân công hiển thị lựa chọn này.
- Thuê riêng không yêu cầu trình độ social, không có QR điểm danh; API chặn điểm danh
  kể cả Manager, roster không chứa các vé thuộc đơn thuê riêng.
- Hủy toàn bộ đơn và áp dụng hạn hủy theo slot bắt đầu sớm nhất. Không đổi từng vé.
  Giữ chỗ tối đa 15 phút và không vượt giờ bắt đầu slot đầu.

## Triển khai và dữ liệu

POST /api/sessions/court-bookings nhận sessionIds và needsReferee. Backend khóa các
session theo ID trong transaction Serializable, xác minh cùng sân/ngày/môn và liên tiếp,
kiểm tra trạng thái/sức chứa/giá/cơ sở/tài khoản/trùng giờ ở server. Tất cả vé giữ chỗ
thuộc cùng một order; nếu một slot lỗi, transaction không commit bất kỳ slot nào.

Giữ luồng POST /api/sessions/{id}/register tương thích cho vé social/bao sân một slot.
Tái sử dụng social_booking_orders, tickets, payments, payOS và thông báo hiện có.
Mỗi slot vẫn có capacity dòng vé nội bộ để bảo toàn thanh toán, occupancy và hoàn tiền;
giao diện thuê riêng gộp thành một dòng/slot. Không dùng các dòng vé này để điểm danh.

Order code SBO-COURT-REF- hoặc SBO-COURT-SELF- lưu lựa chọn trọng tài. Tiền tố
SBO-COURT- cũ vẫn được nhận diện là đơn bao sân, mặc định không yêu cầu trọng tài.
Không thêm bảng, cột, migration hoặc sửa dữ liệu hiện tại.

## Xác minh

- dotnet build be_da/be_da.csproj --no-restore: đạt, 0 warning/error.
- API tests: 904 passed, 35 skipped (SQL/integration opt-in).
- Payment tests: 79 passed, gồm từ chối điểm danh thuê riêng.
- Frontend build: đạt, cảnh báo kích thước bundle hiện có.
- Node tests: 10 passed (slot trống/liên tiếp và trạng thái/hủy vé).
- Playwright: cả 5 test case báo ok; kiểm tra luồng danh sách, chọn liên tiếp, slot bận bị ẩn, yêu cầu trọng tài,
  tổng tiền, giữ chỗ thất bại, và luồng chi tiết tương thích; ảnh mobile trong test-results.

Chưa kiểm thử ghi đồng thời nhiều slot trên SQL thật hoặc giao dịch payOS thật.
Không khởi động backend nền; các test UI dùng API giả lập, không ghi dữ liệu thật.

Playwright bị treo ở bước dọn webServer sau khi 5 test báo ok; đã ngắt runner và dừng
đúng tiến trình Vite do lượt kiểm thử khởi động. Không ghi nhận exit code thành công cho runner.
