# Local portable Android APK build script (zero Gradle dependency)
$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ToolsDir = "d:\oneplus\_android_tools"
$JdkDir = "$ToolsDir\jdk17"
$SdkRoot = "$ToolsDir\android-sdk"
$BuildTools = "$SdkRoot\build-tools\35.0.0"
$AndroidJar = "$SdkRoot\platforms\android-35\android.jar"

$Javac = "$JdkDir\bin\javac.exe"
$Java = "$JdkDir\bin\java.exe"
$Jar = "$JdkDir\bin\jar.exe"
$Keytool = "$JdkDir\bin\keytool.exe"
$Aapt2 = "$BuildTools\aapt2.exe"
$D8 = "$BuildTools\d8.bat"
$ZipAlign = "$BuildTools\zipalign.exe"
$ApkSigner = "$BuildTools\apksigner.bat"

$env:JAVA_HOME = $JdkDir
$env:ANDROID_SDK_ROOT = $SdkRoot
$env:ANDROID_HOME = $SdkRoot
$env:PATH = "$JdkDir\bin;$env:PATH"

if (-not (Test-Path $Javac)) { throw "JDK 17 not found at $JdkDir" }
if (-not (Test-Path $Aapt2)) { throw "Build-Tools 35.0.0 not found at $BuildTools" }
if (-not (Test-Path $AndroidJar)) { throw "android-35/android.jar not found at $AndroidJar" }

$BuildDir = "$RootDir\build"
$GenDir = "$BuildDir\gen"
$ClassesDir = "$BuildDir\classes"
$TestClassesDir = "$BuildDir\test-classes"
$DexDir = "$BuildDir\dex"
$ApkDir = "$BuildDir\apk"
$OutApk = "$BuildDir\countdown-widget-debug.apk"

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path $GenDir, $ClassesDir, $TestClassesDir, $DexDir, $ApkDir | Out-Null

Write-Host "==> [1/7] Running unit tests"
$testSources = @(
    "$RootDir\src\com\oneplus\countdownwidget\CountdownFormatter.java",
    "$RootDir\src\com\oneplus\countdownwidget\WidgetSizeCalculator.java",
    "$RootDir\src\com\oneplus\countdownwidget\AlarmFormatter.java",
    "$RootDir\src\com\oneplus\countdownwidget\SharedItemParser.java",
    "$RootDir\src\com\oneplus\countdownwidget\NotifyHubConfig.java",
    "$RootDir\src\com\oneplus\countdownwidget\WeatherFormatter.java",
    "$RootDir\src\com\oneplus\countdownwidget\WidgetConfig.java",
    "$RootDir\src\com\oneplus\countdownwidget\WeatherConfig.java",
    "$RootDir\src\com\oneplus\countdownwidget\GeelyFormatter.java",
    "$RootDir\src\com\oneplus\countdownwidget\VersionChecker.java",
    "$RootDir\src\com\oneplus\countdownwidget\BackupCrypto.java",
    "$RootDir\src\com\oneplus\countdownwidget\WebDavConfig.java",
    "$RootDir\tests\CountdownFormatterTest.java"
)
& $Javac -encoding UTF-8 -d $TestClassesDir $testSources
if ($LASTEXITCODE -ne 0) { throw "Unit test compile failed" }
& $Java -cp $TestClassesDir CountdownFormatterTest
if ($LASTEXITCODE -ne 0) { throw "Unit tests failed" }

Write-Host "==> [2/7] Compiling Android resources (aapt2 compile)"
& $Aapt2 compile --dir "$RootDir\res" -o "$BuildDir\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "==> [3/7] Linking resources and generating R.java (aapt2 link)"
$unsignedUnaligned = "$ApkDir\unsigned-unaligned.apk"
& $Aapt2 link `
    -o $unsignedUnaligned `
    -I $AndroidJar `
    --manifest "$RootDir\AndroidManifest.xml" `
    --java $GenDir `
    --auto-add-overlay `
    "$BuildDir\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "==> [4/7] Compiling Java sources (javac)"
$javaFiles = @(Get-ChildItem -Path "$RootDir\src", $GenDir -Recurse -Filter "*.java" | Sort-Object FullName | ForEach-Object { $_.FullName })
$javacArgsFile = "$BuildDir\javac_sources.txt"
$javaFiles | ForEach-Object { "`"$_`"" -replace "\\", "/" } | Set-Content -Path $javacArgsFile -Encoding ASCII
& $Javac -encoding UTF-8 --release 11 -classpath $AndroidJar -d $ClassesDir "@$javacArgsFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "==> [5/7] Converting bytecode to DEX (d8)"
$classesJar = "$BuildDir\classes.jar"
& $Jar cf $classesJar -C $ClassesDir .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
& $D8 --min-api 26 --lib $AndroidJar --output $DexDir $classesJar
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "==> [6/7] Packing DEX into APK and running zipalign"
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($unsignedUnaligned, [System.IO.Compression.ZipArchiveMode]::Update)
try {
    Get-ChildItem -Path $DexDir -Filter "classes*.dex" | ForEach-Object {
        $existing = $zip.GetEntry($_.Name)
        if ($existing) { $existing.Delete() }
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, $_.Name, [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally {
    $zip.Dispose()
}

$unsignedAligned = "$ApkDir\unsigned-aligned.apk"
& $ZipAlign -f -p 4 $unsignedUnaligned $unsignedAligned
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "==> [7/7] Signing APK (apksigner)"
$localKs = "$ToolsDir\local-debug.keystore"
if ($env:ANDROID_KEYSTORE_BASE64 -and $env:ANDROID_KEYSTORE_PASSWORD -and $env:ANDROID_KEY_ALIAS) {
    Write-Host "Using fixed signing keystore from environment variables"
    $tempKs = "$BuildDir\fixed-signing.p12"
    $cleanB64 = $env:ANDROID_KEYSTORE_BASE64 -replace "\s", ""
    [System.IO.File]::WriteAllBytes($tempKs, [Convert]::FromBase64String($cleanB64))
    & $ApkSigner sign `
        --ks $tempKs `
        --ks-type PKCS12 `
        --ks-pass "env:ANDROID_KEYSTORE_PASSWORD" `
        --key-pass "env:ANDROID_KEYSTORE_PASSWORD" `
        --ks-key-alias $env:ANDROID_KEY_ALIAS `
        --out $OutApk `
        $unsignedAligned
    $signCode = $LASTEXITCODE
    Remove-Item -Force $tempKs -ErrorAction SilentlyContinue
    if ($signCode -ne 0) { throw "apksigner failed" }
} else {
    if (-not (Test-Path $localKs)) {
        Write-Host "Creating reusable local debug keystore at $localKs"
        & $Keytool -genkeypair `
            -keystore $localKs `
            -storepass android `
            -keypass android `
            -alias androiddebugkey `
            -keyalg RSA `
            -keysize 2048 `
            -validity 10000 `
            -dname "CN=Android Debug,O=Android,C=US" `
            -noprompt | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
    } else {
        Write-Host "Reusing local debug keystore at $localKs"
    }
    & $ApkSigner sign `
        --ks $localKs `
        --ks-pass pass:android `
        --key-pass pass:android `
        --ks-key-alias androiddebugkey `
        --out $OutApk `
        $unsignedAligned
    if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }
}

Write-Host "==> Verifying APK metadata and signature"
& $Aapt2 dump badging $OutApk | Select-Object -First 15
& $ApkSigner verify --verbose $OutApk | Select-Object -First 12
$apkInfo = Get-Item $OutApk
Write-Host ("BUILD SUCCESS: {0} ({1} bytes)" -f $apkInfo.FullName, $apkInfo.Length)
