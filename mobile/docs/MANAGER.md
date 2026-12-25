# Manager trên Android

## Truy cập

Trên APK debug, chọn Đăng nhập rồi chọn “Quản lý · Đăng nhập demo”. Dùng email Manager có trong backend Development hoặc Testing. Để trống cơ sở nếu muốn dùng cơ sở được phân công. App sử dụng cổng staff, sau đó xác thực lại vai trò qua /api/auth/me. Google mobile hiện chỉ hỗ trợ Player. Đăng nhập thử nghiệm bị tắt trên APK release.

## Màn hình và quyền

ManagerActivity tổ chức các mục theo nhóm. StaffModuleActivity phục vụ chung hai vai trò và kiểm tra tài khoản trước khi mở nội dung. StaffBridge giới hạn nhóm API theo vai trò. Backend quyết định quyền trên từng thao tác và cơ sở.

| Mục | Thành phần đóng gói |
|---|---|
| Tổng quan, phản hồi | OperationsOverview |
| Quản lý buổi chơi, phân công | SessionManagementPage và ShiftsPage |
| Điểm danh, vé giờ lẻ | CheckInPage với managerOnly và LateEntryManagement |
| Cơ sở, sân, phê duyệt nhân sự | OperationsPage và AccessPage |
| Ngoại lệ trình độ và khiếu nại đánh giá | SkillReviews |
| Sự cố, đổi và hoàn vé, đối soát thanh toán | TicketOperations với các tab issues, changes, reviews |
| Ngoại lệ vận hành | OperationalExceptions |
| Kho, danh mục và vật tư | StockPage |
| Chính sách và giá | PolicyPage |
| Thống kê và báo cáo | RevenuePage và BusinessReportPage |
| Thông báo | MessagesPage |

Manager được đề xuất chính sách. Phê duyệt chính sách thuộc Owner. Bán hàng tại quầy và xử lý đơn bán hàng thuộc Staff.

## Bảo trì

APK chứa tài nguyên sẵn trong app/src/main/assets/staff. Khi cập nhật, chạy `node staff-ui/build.mjs` từ thư mục mobile với các gói frontend đã có tại ../fe_da/node_modules. Script chỉ đọc nguồn web và ghi tài nguyên vào mobile. Giữ thứ tự ManagerActivity.PAGES đồng bộ với managerPages trong staff-ui/main.jsx.

ManagerJourneyTest dùng dữ liệu mô phỏng qua VariantApi. Trước khi triển khai, kiểm tra camera, tệp ảnh sản phẩm, in báo cáo, giao dịch tài chính và quyền theo cơ sở trên máy chủ thử nghiệm có dữ liệu riêng.
