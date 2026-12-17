# Creates (or refreshes) the "Azhal" Android Virtual Device.
#   -Reset                wipe the device data and start from a clean phone
#   -HighPerformanceGpu   ask Windows to run the emulator on the dedicated GPU (laptops with two GPUs)
param([switch]$Reset, [switch]$HighPerformanceGpu)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\tools\common.ps1"

$sdk = Get-AzhalSdk
$avdHome = Get-AzhalAvdHome
$avdDir = "$avdHome\$AzhalAvd.avd"

# --- pick a system image: newest x86_64, Google Play first -------------------
$images = Get-ChildItem "$sdk\system-images" -Directory -ErrorAction SilentlyContinue | ForEach-Object {
    $api = $_
    Get-ChildItem $api.FullName -Directory | ForEach-Object {
        $tag = $_
        if (Test-Path "$($tag.FullName)\x86_64\system.img") {
            [pscustomobject]@{
                Api   = $api.Name
                Level = [double]($api.Name -replace 'android-', '' -replace '[^0-9.]', '')
                Tag   = $tag.Name
                Rel   = "system-images\$($api.Name)\$($tag.Name)\x86_64\"
                Pages = if ($tag.Name -match '16k') { 1 } else { 0 }
            }
        }
    }
}
if (-not $images) {
    throw 'No x86_64 system image is installed. Run: sdkmanager "system-images;android-36.1;google_apis;x86_64"  (or install a "Google APIs Intel x86_64" image from Android Studio > SDK Manager).'
}
# Images that allow root come first: only they can be renamed "OS azhal" and given the
# Azhal boot animation. A Google Play image is used when nothing else is installed.
$image = $images | Sort-Object Pages, @{ Expression = { $_.Tag -like '*playstore*' } },
    @{ Expression = { $_.Tag -like 'google_apis*' }; Descending = $true },
    @{ Expression = 'Level'; Descending = $true } | Select-Object -First 1
$playStore = $image.Tag -like '*playstore*'
$tagId = $image.Tag
$tagName = if ($playStore) { 'Google Play' } elseif ($tagId -like 'google_apis*') { 'Google APIs' } else { 'Default' }

# --- skin -------------------------------------------------------------------
$skinDir = "$env:USERPROFILE\.android\skins\azhal_phone"
New-Item -ItemType Directory -Force $skinDir | Out-Null
Copy-Item "$PSScriptRoot\skin\azhal_phone\*" $skinDir -Force

# --- size the virtual hardware to this computer ------------------------------
$ramGb = [math]::Round((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB)
$ram = if ($ramGb -ge 24) { 4096 } elseif ($ramGb -ge 12) { 2560 }   # the emulator raises anything lower to 2560 for this image else { 2048 }
$threads = [Environment]::ProcessorCount
$cores = [math]::Max(2, [math]::Min(4, [int]($threads / 2)))

if ($Reset -and (Test-Path $avdDir)) {
    if (Get-AzhalSerial $sdk) { throw 'Close the Azhal emulator before using -Reset.' }
    Remove-Item -Recurse -Force $avdDir
}
$fresh = -not (Test-Path "$avdDir\userdata-qemu.img")
New-Item -ItemType Directory -Force $avdDir | Out-Null

$config = @"
AvdId=$AzhalAvd
PlayStore.enabled=$("$playStore".ToLower())
abi.type=x86_64
avd.ini.displayname=$AzhalName
avd.ini.encoding=UTF-8
disk.dataPartition.size=8G
fastboot.chosenSnapshotFile=
fastboot.forceChosenSnapshotBoot=no
fastboot.forceColdBoot=no
fastboot.forceFastBoot=yes
hw.accelerometer=yes
hw.arc=false
hw.audioInput=no
hw.audioOutput=yes
hw.battery=yes
hw.camera.back=emulated
hw.camera.front=emulated
hw.cpu.arch=x86_64
hw.cpu.ncore=$cores
hw.dPad=no
hw.device.manufacturer=Azhal
hw.device.name=azhal_phone
hw.gps=yes
hw.gpu.enabled=yes
hw.gpu.mode=host
hw.gyroscope=yes
hw.initialOrientation=portrait
hw.keyboard=yes
hw.lcd.density=320
hw.lcd.height=1748
hw.lcd.width=804
hw.mainKeys=no
hw.ramSize=$ram
hw.sdCard=yes
hw.sensors.light=yes
hw.sensors.magnetic_field=yes
hw.sensors.orientation=yes
hw.sensors.pressure=yes
hw.sensors.proximity=yes
hw.trackBall=no
image.sysdir.1=$($image.Rel)
runtime.network.latency=none
runtime.network.speed=full
sdcard.size=512M
showDeviceFrame=yes
skin.dynamic=yes
skin.name=azhal_phone
skin.path=$skinDir
tag.display=$tagName
tag.displaynames=$tagName
tag.id=$tagId
tag.ids=$tagId
target=$($image.Api)
vm.heapSize=384
"@
$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText("$avdDir\config.ini", ($config -replace "`r`n", "`n") + "`n", $utf8)
$ini = "avd.ini.encoding=UTF-8`npath=$avdDir`npath.rel=avd\$AzhalAvd.avd`ntarget=$($image.Api)`n"
[IO.File]::WriteAllText("$avdHome\$AzhalAvd.ini", $ini, $utf8)

if ($HighPerformanceGpu) {
    $key = 'HKCU:\Software\Microsoft\DirectX\UserGpuPreferences'
    New-Item -Path $key -Force | Out-Null
    foreach ($exe in @("$sdk\emulator\qemu\windows-x86_64\qemu-system-x86_64.exe", "$sdk\emulator\emulator.exe")) {
        Set-ItemProperty -Path $key -Name $exe -Value 'GpuPreference=2;'
    }
    Write-Host 'Windows will run the emulator on the high-performance GPU.'
}

Write-Host "$AzhalName is ready: $($image.Api) / $tagName, $cores cores, $ram MB RAM, 804x1748."
Write-Host 'Run Start-Azhal.bat to open it.'
