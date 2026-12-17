# Names the system "OS azhal Pro Max" (model, brand, build label) and installs the
# Azhal boot animation. Needs an image that allows root (Google APIs or AOSP) and an
# emulator started with -writable-system. The caller restarts Android afterwards.
param([string]$Serial)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"

$root = Split-Path $PSScriptRoot -Parent
$sdk = Get-AzhalSdk
if (-not $Serial) { $Serial = Get-AzhalSerial $sdk }
if (-not $Serial) { throw 'The emulator is not running.' }
if (-not (Test-Path "$root\boot\bootanimation.zip")) { throw 'boot\bootanimation.zip is missing. Run: python tools\gen_assets.py' }

function Adb([string[]]$a) { Invoke-Adb $sdk (@('-s', $Serial) + $a) }
function Test-Writable {
    $r = Adb @('shell', 'touch /system/.azhal_rw && rm /system/.azhal_rw && echo writable') | Out-String
    return $r -match 'writable'
}
function Enter-Root {
    Adb @('root') | Out-Null
    Start-Sleep -Seconds 3
    Adb @('wait-for-device') | Out-Null
    Adb @('remount') | Out-Null
    Start-Sleep -Seconds 2
}

Write-Host 'Unlocking the system partition...'
Enter-Root
if (-not (Test-Writable)) {
    # The first remount only turns verification off; it takes effect after a restart.
    Adb @('reboot') | Out-Null
    Start-Sleep -Seconds 8
    Wait-AzhalBoot $sdk $Serial
    Enter-Root
    if (-not (Test-Writable)) { throw 'The system partition could not be made writable. Was the emulator started with -writable-system?' }
}

Write-Host "Naming the system $AzhalName and installing the boot animation..."
Adb @('shell', 'mkdir -p /product/media') | Out-Null
Adb @('push', "$root\boot\bootanimation.zip", '/product/media/bootanimation.zip') | Out-Null
Adb @('push', "$PSScriptRoot\brand-system.sh", '/data/local/tmp/brand-system.sh') | Out-Null
$out = Adb @('shell', "sh /data/local/tmp/brand-system.sh '$AzhalName'") | Out-String
if ($out -notmatch 'branded') { throw "The system files could not be changed: $out" }
Adb @('shell', 'settings', 'put', 'global', 'device_name', "'$AzhalName'") | Out-Null
Write-Host 'System named.'
