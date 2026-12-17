# Builds the two Azhal APKs (home screen + Azhal platform app) without Gradle.
# Needs: Android SDK (build-tools + a platform) and a JDK 11 or newer.
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"

$root = Split-Path $PSScriptRoot -Parent
$sdk = Get-AzhalSdk
$bt = Get-ChildItem "$sdk\build-tools" -Directory | Sort-Object { [version]($_.Name -replace '[^0-9.]', '') } | Select-Object -Last 1
$platform = Get-ChildItem "$sdk\platforms" -Directory | Where-Object { Test-Path "$($_.FullName)\android.jar" } |
    Sort-Object { [double]($_.Name -replace 'android-', '') } | Select-Object -Last 1
if (-not $bt -or -not $platform) { throw 'Android build-tools or platform not found. Install them from the SDK Manager.' }
$androidJar = "$($platform.FullName)\android.jar"
$javac = (Get-Command javac -ErrorAction SilentlyContinue).Source
if (-not $javac -and $env:JAVA_HOME) { $javac = "$env:JAVA_HOME\bin\javac.exe" }
if (-not $javac) {
    $java = (Get-Command java -ErrorAction SilentlyContinue).Source
    if ($java) { $javac = Join-Path (Split-Path $java) 'javac.exe' }
}
if (-not $javac -or -not (Test-Path $javac)) { throw 'JDK (javac) not found.' }
$keytool = Join-Path (Split-Path $javac) 'keytool.exe'

$keystore = "$env:USERPROFILE\.android\debug.keystore"
if (-not (Test-Path $keystore)) {
    New-Item -ItemType Directory -Force (Split-Path $keystore) | Out-Null
    & $keytool -genkeypair -keystore $keystore -storepass android -keypass android -alias androiddebugkey `
        -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US' | Out-Null
}

function Invoke-Tool {
    param([string]$Exe, [string[]]$ToolArgs)
    & $Exe @ToolArgs
    if ($LASTEXITCODE -ne 0) { throw "$([IO.Path]::GetFileName($Exe)) failed ($LASTEXITCODE)" }
}

function Build-App {
    param([string]$Name, [string]$Version)
    $app = "$root\apps\$Name"
    $out = "$root\build\$Name"
    if (Test-Path $out) { Remove-Item -Recurse -Force $out }
    New-Item -ItemType Directory -Force "$out\gen", "$out\classes", "$out\dex" | Out-Null

    Invoke-Tool "$($bt.FullName)\aapt2.exe" @('compile', '--dir', "$app\res", '-o', "$out\res.zip")
    $link = @('link', '-I', $androidJar, '--manifest', "$app\AndroidManifest.xml", '--java', "$out\gen",
        '--min-sdk-version', '30', '--target-sdk-version', '36', '--version-code', '1', '--version-name', $Version,
        '-o', "$out\unsigned.apk", "$out\res.zip")
    if (Test-Path "$app\assets") { $link += @('-A', "$app\assets") }
    Invoke-Tool "$($bt.FullName)\aapt2.exe" $link

    $sources = @(Get-ChildItem "$app\src", "$out\gen" -Recurse -Filter *.java | ForEach-Object FullName)
    Invoke-Tool $javac (@('-encoding', 'UTF-8', '--release', '11', '-Xlint:-options', '-nowarn',
            '-cp', $androidJar, '-d', "$out\classes") + $sources)

    $classes = @(Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object FullName)
    Invoke-Tool "$($bt.FullName)\d8.bat" (@('--release', '--lib', $androidJar, '--min-api', '30',
            '--output', "$out\dex") + $classes)

    Push-Location "$out\dex"
    try { Invoke-Tool "$($bt.FullName)\aapt.exe" @('add', "$out\unsigned.apk", 'classes.dex') | Out-Null }
    finally { Pop-Location }

    New-Item -ItemType Directory -Force "$root\apks" | Out-Null
    $apk = "$root\apks\$Name.apk"
    Invoke-Tool "$($bt.FullName)\zipalign.exe" @('-f', '-p', '4', "$out\unsigned.apk", $apk)
    Invoke-Tool "$($bt.FullName)\apksigner.bat" @('sign', '--ks', $keystore, '--ks-pass', 'pass:android',
        '--key-pass', 'pass:android', $apk)
    Remove-Item "$apk.idsig" -ErrorAction SilentlyContinue
    Write-Host "built apks\$Name.apk ($([math]::Round((Get-Item $apk).Length / 1KB)) KB)"
}

Build-App 'launcher' '1.0'
Build-App 'azhal-web' '1.0'
