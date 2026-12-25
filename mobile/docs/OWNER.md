# Chủ sân trên Android

## Truy cập

Trong bản debug, chọn Đăng nhập → Chủ sân · Đăng nhập demo. Dùng email Owner đã tồn tại trên backend Development hoặc Testing. Để trống cơ sở nếu muốn xem toàn chuỗi. Khi backend bật lựa chọn cơ sở, có thể chuyển phạm vi ngay dưới tên chủ sân. Quay về trang chính để đổi cơ sở trước khi mở nghiệp vụ khác.

Ứng dụng đăng nhập thử nghiệm qua cổng staff và kiểm tra vai trò bằng /api/auth/me. Phiên đăng nhập hợp lệ được khôi phục theo vai trò. Điểm đăng nhập Google mobile hiện chỉ hỗ trợ Player. Đăng nhập thử nghiệm không được bật trên bản release.

## Nghiệp vụ

- Kinh doanh hiển thị số buổi, lượt điểm danh, số chính sách chờ duyệt và doanh số theo ngày.
- Báo cáo tổng hợp hỗ trợ chọn cơ sở, thời gian và in báo cáo.
- Cơ sở, sân và nhân sự hỗ trợ thiết lập, đổi phân công, chọn người thay thế và xem lịch sử.
- Đổi và hoàn vé, sự cố, ngoại lệ vận hành sử dụng quy trình xử lý của web theo quyền Owner.
- Chính sách và giá hỗ trợ đề xuất phiên bản mới và xử lý đề xuất của người khác.
- Bổ nhiệm quản lý dùng quy trình quyền truy cập trên web.
- Phê duyệt tổng hợp số lượng theo nhóm, mở đúng danh sách và cập nhật khi quay về.
- Thông báo hỗ trợ đọc và chuyển sang hồ sơ quyền truy cập.

## Bảo trì và kiểm tra

OwnerActivity chứa menu Android. Thứ tự PAGES khớp với staff-ui/owner.jsx. Các màn hình React nằm trong APK. Chạy `node staff-ui/build.mjs` từ thư mục mobile khi muốn đóng gói lại với nguồn frontend và node_modules hiện có ở ../fe_da. Script chỉ ghi tài nguyên trong mobile.

OwnerJourneyTest kiểm tra bằng VariantApi mô phỏng trên Android. Trước khi triển khai, kiểm tra dữ liệu từng cơ sở, quyền phê duyệt độc lập, thay đổi nhân sự, in báo cáo và đối soát tài chính trên môi trường thử nghiệm.
