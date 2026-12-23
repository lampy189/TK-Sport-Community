# Kiến trúc TK Sport Mobile

## Lựa chọn

Ứng dụng Android native dùng Java + XML, một Gradle module `app`. Tách package theo ba lớp presentation, domain và data; tổ chức màn hình theo tính năng. LoginActivity/MainActivity sử dụng RequestViewModel, SportRepository và ApiSportRepository để gọi API thật. ApiClient giữ cookie phiên trong RAM, xử lý CSRF và lỗi HTTP. Xem API-INTEGRATION.md về luồng Google native, cấu hình emulator và kiểm thử. UiKitActivity vẫn giữ các mẫu thành phần tĩnh.

## Cấu trúc

```text
mobile/
├── app/src/main/
│   ├── java/com/tksport/app/
│   │   ├── presentation/
│   │   │   ├── home/           # MainActivity, sau này HomeViewModel, HomeUiState
│   │   │   ├── auth/           # Đăng nhập, đăng ký
│   │   │   ├── profile/        # Hồ sơ người dùng
│   │   │   └── common/         # Thành phần giao diện dùng chung
│   │   ├── domain/
│   │   │   ├── model/          # Mô hình nghiệp vụ Java thuần
│   │   │   ├── repository/     # Interface truy cập dữ liệu
│   │   │   └── usecase/        # Thao tác nghiệp vụ
│   │   ├── data/
│   │   │   ├── remote/dto/     # API và request/response DTO
│   │   │   ├── local/          # Lưu trữ trên thiết bị
│   │   │   ├── mapper/         # Chuyển DTO/entity sang domain model
│   │   │   └── repository/     # Cài đặt repository
│   │   ├── core/common/       # Tiện ích chung nhỏ
│   │   └── di/                # Khởi tạo và kết nối dependency
│   ├── res/                   # XML layout, strings, colors, drawable
│   └── AndroidManifest.xml
├── app/src/test/              # Unit test
├── app/src/androidTest/       # Test trên thiết bị/emulator
├── docs/ARCHITECTURE.md
└── gradle/                    # Wrapper và version catalog
```

Các file `package-info.java` giữ package trong mã nguồn và mô tả trách nhiệm. Những package chưa có lớp triển khai là vị trí chuẩn bị cho chức năng sau này.

## Quan hệ phụ thuộc

```mermaid
flowchart TD
    View[Activity / Fragment XML] --> VM[ViewModel và UI state]
    VM --> UC[Use case]
    UC --> RI[Repository interface trong domain]
    Impl[Repository implementation trong data] -. implements .-> RI
    Impl --> Remote[Remote API / DTO]
    Impl --> Local[Local storage]
    DI[DI / Factory] --> VM
    DI --> Impl
```

- `presentation` phụ thuộc `domain`, không gọi API hoặc database trực tiếp.
- `domain` dùng Java thuần, không import Android, UI hoặc `data`.
- `data` phụ thuộc `domain`, chịu trách nhiệm mapping và truy cập dữ liệu.
- `di` là nơi biết các implementation cụ thể để lắp ghép ứng dụng. Ban đầu dùng constructor injection và factory, chỉ thêm framework DI khi có nhu cầu.
- Sơ đồ mô tả kiến trúc đích. LoginActivity/MainActivity quan sát trạng thái tác vụ qua RequestViewModel; dữ liệu JSON chỉ được đọc/mapping trong tầng data.

## Quy ước triển khai màn hình

1. Tạo domain model và repository interface cho dữ liệu cần dùng.
2. Triển khai repository ở data; chuyển DTO/entity sang domain model tại ranh giới này.
3. Thêm use case khi có nghiệp vụ, kiểm tra điều kiện hoặc phối hợp nhiều repository. Tránh tạo lớp chỉ chuyển tiếp một lời gọi nếu không cần.
4. Tạo ViewModel và UI state trong `presentation/<feature>`. Khi triển khai MVVM, khai báo trực tiếp dependency AndroidX Lifecycle cần dùng trong version catalog.
5. Activity/Fragment chỉ nhận sự kiện và render state; quan sát dữ liệu theo lifecycle. ViewModel không giữ Activity, View hoặc Context của màn hình.
6. Kết nối dependency bằng factory trong `di`. Không tạo repository trực tiếp bên trong Activity.

Ví dụ tên lớp cho chức năng đăng nhập: `AuthRepository` → `AuthRepositoryImpl`; `LoginUseCase`; `LoginViewModel`, `LoginUiState`, `LoginFragment`. Đây là tên gợi ý, chưa phải lớp đã triển khai.

## Bất đồng bộ và trạng thái

- Network và database chạy ngoài main thread. Với Java, có thể dùng ExecutorService được cung cấp qua constructor; UI state được đưa về main thread.
- UI state biểu diễn rõ loading, dữ liệu, empty và lỗi; không đưa Exception hoặc DTO thẳng ra giao diện.
- Chỉ thêm Retrofit, Room hoặc thư viện khác khi bắt đầu chức năng cần chúng và đã có hợp đồng API/schema.
- Không lưu mật khẩu; không commit token, khóa bí mật hoặc local.properties. Cơ chế lưu session cần được chọn khi tích hợp xác thực.

## Kiểm thử

- Unit test use case và repository với fake dependency; kiểm thử mapping, lỗi và điều kiện nghiệp vụ.
- Test ViewModel khi có chuyển đổi trạng thái bất đồng bộ.
- Instrumented test cho navigation, giao diện và local database khi được triển khai.
- Cấu trúc package là ranh giới theo quy ước trong một module, chưa được Gradle cưỡng chế. Chỉ tách module khi quy mô và thời gian build cần đến.

## Mở và build

Mở thư mục `mobile` bằng Android Studio. Dùng JDK tương thích với Gradle/Android Gradle Plugin hiện có và SDK đã khai báo trong dự án.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```


