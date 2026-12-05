param([string]$Serial='emulator-5560')
$ErrorActionPreference='Stop'
$taskProject=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$taskAdb='C:\Users\huqin\.cache\film-camera-android-tools\sdk\platform-tools\adb.exe'
foreach($taskApk in @('app/build/outputs/apk/debug/app-debug.apk','app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk')) {
    & $taskAdb -s $Serial install -r (Join-Path $taskProject $taskApk)
    if($LASTEXITCODE -ne 0){throw "Test APK installation failed: $taskApk"}
}
$taskResult=& $taskAdb -s $Serial shell am instrument -w -e class com.filmritual.camera.StreamingPhotoTest com.filmritual.camera.cube.dev.test/androidx.test.runner.AndroidJUnitRunner
$taskResult | Set-Content -LiteralPath (Join-Path $taskProject 'research/dec05-es3-native-tests.log')
$taskResult | Select-Object -Last 25
if($LASTEXITCODE -ne 0 -or ($taskResult -join "`n") -notmatch 'OK \([0-9]+ tests?\)'){throw 'Native photo tests did not pass'}
