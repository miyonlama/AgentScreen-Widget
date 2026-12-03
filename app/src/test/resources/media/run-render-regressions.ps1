param(
    [Parameter(Mandatory=$true)][string]$Sdk,
    [Parameter(Mandatory=$true)][string]$Jdk,
    [Parameter(Mandatory=$true)][string]$Serial,
    [Parameter(Mandatory=$true)][string]$Output,
    [ValidateSet('snapshot','html','transition','recovery')][string]$Mode='html',
    [int]$WidgetId=49
)
$ErrorActionPreference='Stop'
$tools=Join-Path $Sdk 'build-tools/37.0.0'
$android=Join-Path $Sdk 'platforms/android-37.0/android.jar'
$adb=Join-Path $Sdk 'platform-tools/adb.exe'
$env:JAVA_HOME=$Jdk
New-Item -ItemType Directory -Force "$Output/classes","$Output/dex" | Out-Null
$manifest='<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.miyonlama.agentwidget.qa"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="37"/><instrumentation android:name=".MediaRenderRegression" android:targetPackage="dev.miyonlama.agentwidget"/><application android:label="Media render regression"/></manifest>'
Set-Content "$Output/AndroidManifest.xml" $manifest -Encoding UTF8
& "$Jdk/bin/javac.exe" -source 17 -target 17 -classpath $android -d "$Output/classes" "$PSScriptRoot/MediaRenderRegression.java"
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& "$Jdk/bin/jar.exe" cf "$Output/classes.jar" -C "$Output/classes" .
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& "$tools/d8.bat" --lib $android --min-api 26 --output "$Output/dex" "$Output/classes.jar"
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& "$tools/aapt2.exe" link -I $android --manifest "$Output/AndroidManifest.xml" -o "$Output/unsigned.apk"
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& "$Jdk/bin/jar.exe" uf "$Output/unsigned.apk" -C "$Output/dex" classes.dex
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& "$tools/zipalign.exe" -f 4 "$Output/unsigned.apk" "$Output/aligned.apk"
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& "$tools/apksigner.bat" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android --out "$Output/regression.apk" "$Output/aligned.apk"
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& $adb -s $Serial install -r "$Output/regression.apk"
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
$result= & $adb -s $Serial shell am instrument -w -e mode $Mode -e widgetId $WidgetId dev.miyonlama.agentwidget.qa/.MediaRenderRegression
$result
if($LASTEXITCODE -ne 0 -or ($result -join "`n") -notmatch "MEDIA_REGRESSION_PASS $Mode"){exit 1}
