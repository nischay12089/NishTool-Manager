# Builds only NishTools.apk (package com.android.nishtools) (aapt2, javac, d8, apksigner; no gradle).
# The full ROM payload (framework/services hooks, sepolicy) is still built by ..\scripts\build_all.ps1.
# Output: out\system\priv-app\NishTools\NishTools.apk + the privapp and sysconfig XMLs
$ErrorActionPreference = "Stop"

$App = Split-Path -Parent $MyInvocation.MyCommand.Path
$Build = Join-Path $App "build"
$Out = Join-Path $App "out"

$Jbr = "C:\Program Files\Android\Android Studio\jbr\bin"
$Sdk = "$env:LOCALAPPDATA\Android\Sdk"
$BuildTools = Join-Path $Sdk "build-tools\36.0.0"
$AndroidJar = Join-Path $Sdk "platforms\android-36.1\android.jar"
$Aapt2 = Join-Path $BuildTools "aapt2.exe"

if (Test-Path $Build) { Remove-Item -Recurse -Force $Build }
if (Test-Path $Out) { Remove-Item -Recurse -Force $Out }
New-Item -ItemType Directory -Force "$Build\dex", "$Out\system\priv-app\NishTools", "$Out\system\etc\permissions" | Out-Null

& $Aapt2 compile --dir "$App\res" -o "$Build\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }
& $Aapt2 link -I $AndroidJar --manifest "$App\AndroidManifest.xml" -A "$App\assets" `
    --java "$Build\gen" -o "$Build\unaligned.apk" "$Build\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

$src = @(Get-ChildItem "$Build\gen", "$App\src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
# javac notes/warnings go to stderr; ErrorActionPreference=Stop would make them fatal, so relax it for this call only.
$eapJavac = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
& "$Jbr\javac.exe" --release 17 -encoding UTF-8 -classpath $AndroidJar -d "$Build\classes" @src 2>"$Build\javac.log"
$ErrorActionPreference = $eapJavac
if ($LASTEXITCODE -ne 0) { Get-Content "$Build\javac.log" -ErrorAction SilentlyContinue; throw "javac failed" }
$classes = @(Get-ChildItem "$Build\classes" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& "$Jbr\java.exe" -cp "$BuildTools\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 33 --lib $AndroidJar --output "$Build\dex" @classes
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$Build\unaligned.apk", [System.IO.Compression.ZipArchiveMode]::Update)
$old = $zip.GetEntry("classes.dex"); if ($old) { $old.Delete() }
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$Build\dex\classes.dex", "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
$zip.Dispose()
& (Join-Path $BuildTools "zipalign.exe") -f -p 4 "$Build\unaligned.apk" "$Build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

# The signing cert is pinned in system_server's hooks: always sign with the existing key, never a new one.
$Keystore = Join-Path $App "pifmanager.jks"
if (-not (Test-Path $Keystore)) { throw "pifmanager.jks missing (kept out of git); copy it into $App" }
$Apk = "$Out\system\priv-app\NishTools\NishTools.apk"
& "$Jbr\java.exe" -jar "$BuildTools\lib\apksigner.jar" sign --v4-signing-enabled false --ks $Keystore `
    --ks-pass pass:android --key-pass pass:android --out $Apk "$Build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Copy-Item "$App\privapp-permissions-nishtools.xml" "$Out\system\etc\permissions\"
New-Item -ItemType Directory -Force "$Out\system\etc\sysconfig" | Out-Null
Copy-Item "$App\sysconfig-nishtools.xml" "$Out\system\etc\sysconfig\"
Write-Host "Built $Apk"
