# Opens the OS azhal emulator. Creates the device on first run and sets it up
# (home screen, wallpapers, Azhal app, system name, boot animation) the first time it boots.
#   -QuickBoot  resume from the saved snapshot instead of booting Android.
#               Off by default: resuming has frozen the emulator at startup on this
#               project's test machine (little free RAM), and a full boot takes about as long.
param([switch]$QuickBoot, [switch]$ColdBoot)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\tools\common.ps1"

$sdk = Get-AzhalSdk
$adb = "$sdk\platform-tools\adb.exe"
$avdDir = "$(Get-AzhalAvdHome)\$AzhalAvd.avd"

if (-not (Test-Path "$avdDir\config.ini")) {
    & "$PSScriptRoot\install.ps1"
}
$rootable = Test-AzhalRootable $avdDir

Invoke-Adb $sdk @('start-server') | Out-Null
$serial = Get-AzhalSerial $sdk
if (-not $serial) {
    $emuArgs = @('-avd', $AzhalAvd, '-gpu', 'host', '-netfast', '-camera-back', 'none')
    if (-not $QuickBoot) { $emuArgs += '-no-snapshot' }
    # System changes (name, model, boot animation) live in a writable copy of the system image.
    if ($rootable) { $emuArgs += '-writable-system' }
    # The emulator needs its RAM in real memory; when Windows has to page it out, frames halve.
    $freeMb = [int]((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory / 1KB)
    if ($freeMb -lt 3000) {
        Write-Warning "Only $freeMb MB of memory is free. The emulator will stutter; close heavy programs (browser tabs, IDEs) for smooth motion."
    }
    Write-Host "Starting $AzhalName..."
    # The emulator can stall at startup when it has nowhere to write its log, so give it files.
    Start-Process -FilePath "$sdk\emulator\emulator.exe" -ArgumentList $emuArgs -WindowStyle Hidden `
        -RedirectStandardOutput "$avdDir\azhal-emulator.log" -RedirectStandardError "$avdDir\azhal-emulator.err.log"

    $deadline = (Get-Date).AddMinutes(8)
    while (-not $serial) {
        if ((Get-Date) -gt $deadline) { throw "The emulator did not appear. Run it once from a terminal to see the error: emulator -avd $AzhalAvd" }
        Start-Sleep -Seconds 2
        $serial = Get-AzhalSerial $sdk
    }
}
Set-AzhalWindow $PSScriptRoot     # the whole phone must sit on the screen
Wait-AzhalBoot $sdk $serial

# Set the phone up whenever the Azhal apps are not on it (first boot, or after a reset).
$restart = $false
$installed = Invoke-Adb $sdk @('-s', $serial, 'shell', 'pm list packages io.azhal') | Out-String
if ($installed -notmatch 'io\.azhal\.launcher' -or $installed -notmatch 'io\.azhal\.app') {
    & "$PSScriptRoot\tools\provision.ps1" -Serial $serial
    $restart = $true        # the Arabic locale is read at boot
}
# Name the system and install the boot animation (images that allow root only).
if ($rootable) {
    $model = (Invoke-Adb $sdk @('-s', $serial, 'shell', 'getprop ro.product.model') | Out-String).Trim()
    if ($model -ne $AzhalName) {
        & "$PSScriptRoot\tools\brand-system.ps1" -Serial $serial
        $restart = $true
    }
}
if ($restart) {
    Write-Host 'Restarting Android to apply the setup...'
    Invoke-Adb $sdk @('-s', $serial, 'shell', 'sync') | Out-Null
    Invoke-Adb $sdk @('-s', $serial, 'reboot') | Out-Null
    Start-Sleep -Seconds 8
    Wait-AzhalBoot $sdk $serial
    Start-Sleep -Seconds 6
}

Set-AzhalWindow $PSScriptRoot
Set-AzhalScreenCorners $sdk $serial $PSScriptRoot
# The home screen choice can be lost when the emulator is closed abruptly; set it on every start.
Invoke-Adb $sdk @('-s', $serial, 'shell', 'cmd package set-home-activity io.azhal.launcher/.Home') | Out-Null
Invoke-Adb $sdk @('-s', $serial, 'shell', 'input keyevent KEYCODE_WAKEUP') | Out-Null
Invoke-Adb $sdk @('-s', $serial, 'shell', 'am start -a android.intent.action.MAIN -c android.intent.category.HOME') | Out-Null
Write-Host "$AzhalName is running ($serial)."
