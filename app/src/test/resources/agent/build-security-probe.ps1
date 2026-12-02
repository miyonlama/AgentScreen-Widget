param(
    [Parameter(Mandatory=$true)][string]$Sdk,
    [Parameter(Mandatory=$true)][string]$Jdk,
    [Parameter(Mandatory=$true)][string]$Output
)
$ErrorActionPreference = 'Stop'
$tools = Join-Path $Sdk 'build-tools/37.0.0'
$android = Join-Path $Sdk 'platforms/android-37.0/android.jar'
$env:JAVA_HOME = $Jdk
New-Item -ItemType Directory -Force "$Output/classes","$Output/dex" | Out-Null
$manifest = '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.miyonlama.agentwidget.bridgeqa"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="37"/><queries><provider android:authorities="dev.miyonlama.agentwidget.agent"/></queries><application android:label="Agent API security probe"><activity android:name=".AgentApiProbe" android:exported="true" android:theme="@android:style/Theme.NoDisplay"/></application></manifest>'
Set-Content "$Output/AndroidManifest.xml" $manifest -Encoding UTF8
& "$Jdk/bin/javac.exe" -source 17 -target 17 -classpath $android -d "$Output/classes" "$PSScriptRoot/AgentApiProbe.java"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$Jdk/bin/jar.exe" cf "$Output/classes.jar" -C "$Output/classes" .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$tools/d8.bat" --lib $android --min-api 26 --output "$Output/dex" "$Output/classes.jar"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$tools/aapt2.exe" link -I $android --manifest "$Output/AndroidManifest.xml" -o "$Output/unsigned.apk"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$Jdk/bin/jar.exe" uf "$Output/unsigned.apk" -C "$Output/dex" classes.dex
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$tools/zipalign.exe" -f 4 "$Output/unsigned.apk" "$Output/aligned.apk"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$tools/apksigner.bat" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android --out "$Output/security-probe.apk" "$Output/aligned.apk"
exit $LASTEXITCODE
