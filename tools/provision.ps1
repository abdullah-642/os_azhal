# Sets up a booted Azhal emulator: apps, home screen, wallpaper and system look.
# Safe to run again at any time.
param([string]$Serial)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"

$root = Split-Path $PSScriptRoot -Parent
$sdk = Get-AzhalSdk
$adb = "$sdk\platform-tools\adb.exe"
if (-not $Serial) { $Serial = Get-AzhalSerial $sdk }
if (-not $Serial) { throw 'The Azhal emulator is not running.' }

function Sh([string]$cmd) { Invoke-Adb $sdk @('-s', $Serial, 'shell', $cmd) | Out-Null }

foreach ($apk in 'launcher', 'azhal-web') {
    if (-not (Test-Path "$root\apks\$apk.apk")) { throw "apks\$apk.apk is missing. Run tools\build-apps.ps1." }
    Write-Host "Installing $apk..."
    $result = Invoke-Adb $sdk @('-s', $Serial, 'install', '-r', '-g', "$root\apks\$apk.apk") | Out-String
    if ($result -notmatch 'Success') { throw "Could not install $apk.apk: $result" }
}

# Home screen
Sh 'cmd package set-home-activity io.azhal.launcher/.Home'

# System look: gestures, dark, pill cutout behind the frame's camera island
Sh 'cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural'
# Rounded-corner padding comes from the image's built-in device overlays (ignored when missing);
# the emu01 cutout keeps the clock and icons on either side of the island without the system
# painting anything itself, so the island in the frame stays floating.
foreach ($o in 'hole', 'tall', 'corner', 'double', 'waterfall') { Sh "cmd overlay disable com.android.internal.display.cutout.emulation.$o" }
Sh 'cmd overlay disable com.android.internal.emulation.pixel_9_pro'
Sh 'cmd overlay disable com.android.systemui.emulation.pixel_9_pro'
Sh 'cmd overlay enable com.android.internal.emulation.pixel_10_pro'
Sh 'cmd overlay disable com.android.systemui.emulation.pixel_10_pro'
Sh 'cmd overlay enable com.android.internal.display.cutout.emulation.emu01'
Start-Sleep -Seconds 3
Set-AzhalScreenCorners $sdk $Serial $root
Sh 'cmd uimode night yes'
Sh 'settings put system status_bar_show_battery_percent 1'
Sh "settings put global device_name '$AzhalName'"
# notification counts for the icon badges
Sh 'cmd notification allow_listener io.azhal.launcher/io.azhal.launcher.Notes'
# Arabic, right to left, Arabic-Indic digits. The system reads this on its next boot.
Sh 'settings put system system_locales ar-SA-u-nu-arab'
Sh 'settings put secure show_ime_with_hard_keyboard 0'
Sh 'settings put system screen_off_timeout 1800000'

# Speed: short animations, nothing running that an emulator does not need
Sh 'settings put global window_animation_scale 0.6'
Sh 'settings put global transition_animation_scale 0.6'
Sh 'settings put global animator_duration_scale 0.6'
Sh 'settings put global wifi_scan_always_enabled 0'
Sh 'settings put global ble_scan_always_enabled 0'
Sh 'settings put secure location_mode 0'

# Wallpaper (home + lock) and show the new home screen
Sh 'am start -n io.azhal.launcher/.Home --ez wallpaper true'
Start-Sleep -Seconds 7
Sh 'input keyevent KEYCODE_HOME'
# Write everything to the virtual disk now, so it survives the emulator being closed abruptly.
Sh 'sync'
Write-Host 'Azhal Phone is set up.'
