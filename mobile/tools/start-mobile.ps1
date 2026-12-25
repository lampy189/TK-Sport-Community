param([string]$Serial)
$ErrorActionPreference = 'Stop'
$project = Join-Path $PSScriptRoot '..\..\be_da\be_da.csproj'
$connect = Join-Path $PSScriptRoot 'connect-emulator.ps1'
$listener = Get-NetTCPConnection -State Listen -LocalPort 7207 -ErrorAction SilentlyContinue
if ($listener) {
    & $connect -Serial $Serial
    $result = Invoke-RestMethod 'https://localhost:7207/api/auth/centers' -TimeoutSec 15
    if ($null -eq $result.centers) { throw 'Cổng 7207 không trả về danh sách cơ sở TK Sport.' }
    Write-Host 'Backend đã chạy. Bấm Tải lại trên app.'
    return
}
if (!(Test-Path -LiteralPath $project)) { throw "Không tìm thấy $project" }
if (Get-NetTCPConnection -State Listen -LocalPort 5051 -ErrorAction SilentlyContinue) {
    throw 'Cổng 5051 đang được dùng. Nếu đang chạy profile http trong Visual Studio, chuyển về https rồi chạy lại script.'
}
& $connect -Serial $Serial -SkipApiCheck
Write-Host 'Đang khởi động backend HTTPS. Khi thấy Now listening on https://localhost:7207, bấm Tải lại trên app. Giữ cửa sổ này mở. Ctrl+C để dừng.'
dotnet run --project $project --launch-profile https
if ($LASTEXITCODE -ne 0) { throw 'Backend đã dừng. Xem lỗi dotnet ở trên.' }
