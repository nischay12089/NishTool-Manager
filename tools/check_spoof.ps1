# Runs tests\SpoofCheck.java on the attached phone's Android runtime (org.json, XmlPull and X.509 are Android's own,
# so a desktop JVM would not check the same thing). Run build.ps1 first. Nothing on the phone is changed.
$ErrorActionPreference = "Stop"
$App = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Jbr = "C:\Program Files\Android\Android Studio\jbr\bin"
$Sdk = "$env:LOCALAPPDATA\Android\Sdk"
$AndroidJar = "$Sdk\platforms\android-36.1\android.jar"
$Adb = "$Sdk\platform-tools\adb.exe"
$Out = "$App\build\check"
New-Item -ItemType Directory -Force "$Out\classes" | Out-Null

& "$Jbr\javac.exe" --release 17 -encoding UTF-8 -classpath "$AndroidJar;$App\build\classes" -d "$Out\classes" "$App\tests\SpoofCheck.java"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }
$classes = @(Get-ChildItem "$App\build\classes", "$Out\classes" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& "$Jbr\java.exe" -cp "$Sdk\build-tools\36.0.0\lib\d8.jar" com.android.tools.r8.D8 --min-api 33 --lib $AndroidJar --output $Out @classes
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }
& $Adb push "$Out\classes.dex" /sdcard/nish_check.dex | Out-Null
& $Adb shell "CLASSPATH=/sdcard/nish_check.dex app_process / com.android.nishtools.SpoofCheck; r=`$?; rm /sdcard/nish_check.dex; exit `$r"
if ($LASTEXITCODE -ne 0) { throw "checks failed" }
