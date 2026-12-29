param([string]$Serial, [string]$CertificateThumbprint, [switch]$SkipApiCheck)
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (!(Test-Path -LiteralPath $adb)) { throw 'Không tìm thấy adb. Cập nhật đường dẫn Android SDK trong script.' }

# Export only the public certificate. Never export private keys or modify the Windows trust store.
$certificates = @(Get-ChildItem Cert:\CurrentUser\My | Where-Object {
    $_.Extensions.Oid.Value -contains '1.3.6.1.4.1.311.84.1.1' -and
    $_.NotBefore -le (Get-Date) -and $_.NotAfter -gt (Get-Date)
})
if ($CertificateThumbprint) {
    $certificates = @($certificates | Where-Object Thumbprint -eq $CertificateThumbprint)
}
if ($certificates.Count -ne 1) {
    throw 'Cần đúng một chứng chỉ ASP.NET HTTPS còn hạn. Nếu có nhiều chứng chỉ, truyền -CertificateThumbprint của chứng chỉ backend đang dùng.'
}
$projectRoot = Split-Path -Parent $PSScriptRoot
$rawDirectory = Join-Path $projectRoot 'app\src\debug\res\raw'
New-Item -ItemType Directory -Force -Path $rawDirectory | Out-Null
$certificatePath = Join-Path $rawDirectory 'tksport_dev_certificate.cer'
$certificate = $certificates[0]
$bytes = $certificate.Export([System.Security.Cryptography.X509Certificates.X509ContentType]::Cert)
$changed = !(Test-Path -LiteralPath $certificatePath)
if (!$changed) {
    $changed = [Convert]::ToBase64String([IO.File]::ReadAllBytes($certificatePath)) -ne [Convert]::ToBase64String($bytes)
}
if ($changed) {
    [System.IO.File]::WriteAllBytes($certificatePath, $bytes)
    Write-Host 'Đã cập nhật chứng chỉ công khai cho debug. Cần build/cài lại app.'
}
$argsList = @()
if ($Serial) { $argsList += @('-s', $Serial) }
& $adb @argsList reverse tcp:7207 tcp:7207
if ($LASTEXITCODE -ne 0) { throw 'Không tạo được adb reverse. Hãy mở emulator trước.' }
Write-Host 'Emulator API: https://localhost:7207 -> backend https://localhost:7207'
Write-Host ('Debug certificate: ' + $certificate.Thumbprint + ', hết hạn: ' + $certificate.NotAfter.ToString('yyyy-MM-dd'))
if ($SkipApiCheck) { return }
Write-Host 'Giữ profile https trong Visual Studio. Web giữ nguyên cấu hình.'
try {
    $null = Invoke-RestMethod 'https://localhost:7207/api/auth/centers' -TimeoutSec 10
    Write-Host 'API HTTPS đang hoạt động; xác thực chứng chỉ trên máy host thành công.'
} catch {
    Write-Warning 'Chưa kiểm tra được API HTTPS. Bật backend bằng profile https, kiểm tra chứng chỉ và chạy lại script.'
}


