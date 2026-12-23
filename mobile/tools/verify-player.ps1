param([string]$Serial="emulator-5554",[switch]$LiveApi,[switch]$Offline)
$ErrorActionPreference='Stop'
$adb=Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if($Serial -notmatch '^emulator-[0-9]+$'){throw 'Chọn emulator Android để chạy kiểm thử.'}
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $boot=& $adb -s $Serial shell getprop sys.boot_completed
    if($LASTEXITCODE -ne 0 -or "$boot".Trim() -ne '1'){throw 'Emulator chưa sẵn sàng.'}
    if($LiveApi){& "$PSScriptRoot\connect-emulator.ps1" -Serial $Serial}
    $tasks=@(':app:testDebugUnitTest',':app:lintDebug',':app:lintRelease',':app:compileReleaseJavaWithJavac',':app:assembleDebug',':app:assembleDebugAndroidTest','--console=plain')
    if($Offline){$tasks+='--offline'}
    & .\gradlew.bat @tasks
    if($LASTEXITCODE -ne 0){throw 'Gradle không hoàn tất.'}
    foreach($apk in @('app/build/outputs/apk/debug/app-debug.apk','app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk')){
        & $adb -s $Serial install -r $apk
        if($LASTEXITCODE -ne 0){throw "Không cài được $apk"}
    }
    $live=$LiveApi.IsPresent.ToString().ToLowerInvariant()
    $result=& $adb -s $Serial shell am instrument -w -r -e liveApi $live com.tksport.app.test/androidx.test.runner.AndroidJUnitRunner
    $rc=$LASTEXITCODE
    $result | Set-Content -Encoding utf8 app/build/player-run.txt
    $passed=@($result | Where-Object {$_ -match '^INSTRUMENTATION_STATUS_CODE: 0\s*$'}).Count
    $skipped=@($result | Where-Object {$_ -match '^INSTRUMENTATION_STATUS_CODE: -[34]\s*$'}).Count
    Write-Host "Android: $passed đạt, $skipped bỏ qua. Nhật ký app/build/player-run.txt"
    if($rc -ne 0 -or $passed -eq 0 -or ($result -match '^INSTRUMENTATION_STATUS_CODE: -[12]\s*$') -or !($result -match '^INSTRUMENTATION_CODE: -1\s*$')){
        throw 'Kiểm thử trên emulator chưa đạt. Xem app/build/player-run.txt.'
    }
} finally { Pop-Location }
