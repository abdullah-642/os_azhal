# Shared helpers for the Azhal emulator scripts.
$script:AzhalAvd = 'OS_azhal'            # the virtual device
$script:AzhalName = 'OS azhal Pro Max'   # shown as the device name and model

function Get-AzhalSdk {
    foreach ($p in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk")) {
        if ($p -and (Test-Path "$p\emulator\emulator.exe")) { return $p }
    }
    throw 'Android SDK with the emulator was not found. Install Android Studio, or set ANDROID_HOME.'
}

function Get-AzhalAvdHome {
    if ($env:ANDROID_AVD_HOME) { return $env:ANDROID_AVD_HOME }
    return "$env:USERPROFILE\.android\avd"
}

# Runs adb and returns its output. adb chatters on stderr while a device is
# still booting; that must not stop the calling script.
function Invoke-Adb {
    param([string]$Sdk, [string[]]$AdbArgs)
    $ErrorActionPreference = 'Continue'
    $out = & "$Sdk\platform-tools\adb.exe" @AdbArgs 2>$null
    return $out
}

# Makes Android cut the screen corners with the frame's own squircle instead of
# its built-in round corners. SystemUI forgets this on a full boot, so it is
# applied on every start.
function Set-AzhalScreenCorners {
    param([string]$Sdk, [string]$Serial, [string]$Root)
    $spec = Get-Content "$Root\skin\azhal_phone\system-corner.txt"
    $size = $spec[0].Trim()
    $path = $spec[1].Trim()
    Invoke-Adb $Sdk @('-s', $Serial, 'shell', 'cmd statusbar screen-decor --debug true -c black') | Out-Null
    foreach ($edge in 'rounded-top', 'rounded-bottom') {
        Invoke-Adb $Sdk @('-s', $Serial, 'shell',
            "cmd statusbar screen-decor $edge --width $size --height $size -d '$path'") | Out-Null
    }
}

# Sizes and places the running emulator window so the whole phone sits on the screen,
# above the taskbar. Left alone, the emulator opens the frame taller than a laptop
# screen and partly off its top edge.
function Set-AzhalWindow {
    param([string]$Root)
    try {
        Add-Type -AssemblyName System.Windows.Forms, System.Drawing
        if (-not ('AzhalWin' -as [type])) {
            Add-Type -Namespace '' -Name AzhalWin -MemberDefinition '[DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr after, int x, int y, int w, int ht, uint flags);'
        }
        $window = Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue |
            Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -like "*$($script:AzhalAvd)*" } | Select-Object -First 1
        if (-not $window) { return }
        $frame = [System.Drawing.Image]::FromFile("$Root\skin\azhal_phone\back.png")
        $ratio = $frame.Width / $frame.Height
        $frame.Dispose()
        $area = [System.Windows.Forms.Screen]::PrimaryScreen.WorkingArea
        $h = $area.Height - 16
        $w = [int]($h * $ratio)
        # 0x14 = keep z-order, do not activate
        [void][AzhalWin]::SetWindowPos($window.MainWindowHandle, [IntPtr]::Zero, $area.X + [int](($area.Width - $w) / 2), $area.Y + 8, $w, $h, 0x14)
    } catch {
        # the window keeps the emulator's own size
    }
}
# True when the device's system image allows root (anything but Google Play).
function Test-AzhalRootable {
    param([string]$AvdDir)
    $tag = Select-String -Path "$AvdDir\config.ini" -Pattern '^tag\.id=(.*)$' | Select-Object -First 1
    return [bool]($tag -and $tag.Matches[0].Groups[1].Value -notlike '*playstore*')
}

# Waits until Android has finished booting.
function Wait-AzhalBoot {
    param([string]$Sdk, [string]$Serial)
    $deadline = (Get-Date).AddMinutes(10)
    while ((Invoke-Adb $Sdk @('-s', $Serial, 'shell', 'getprop', 'sys.boot_completed') | Out-String).Trim() -ne '1') {
        if ((Get-Date) -gt $deadline) { throw 'Android did not finish booting.' }
        Start-Sleep -Seconds 2
    }
}

# Serial (emulator-55xx) of the running Azhal emulator, or $null.
function Get-AzhalSerial {
    param([string]$Sdk)
    foreach ($line in @(Invoke-Adb $Sdk @('devices'))) {
        if ($line -match '^(emulator-\d+)\s+device') {
            $serial = $Matches[1]
            $name = @(Invoke-Adb $Sdk @('-s', $serial, 'emu', 'avd', 'name')) | Select-Object -First 1
            if ($name -and $name.Trim() -eq $script:AzhalAvd) { return $serial }
        }
    }
    return $null
}
