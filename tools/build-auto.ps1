# Build the 0.14.0 Java/UI changes on Windows. Reuse only the four native
# libraries from the verified 0.13.0 APK. Native source and JNI ABI unchanged.
param(
    [Parameter(Mandatory=$true)][string]$PreviousApk,
    [Parameter(Mandatory=$true)][string]$BuildTools,
    [Parameter(Mandatory=$true)][string]$AndroidJar,
    [Parameter(Mandatory=$true)][string]$Keystore
)
$ErrorActionPreference='Stop'
function Invoke-BuildTool([string]$file, [string[]]$arguments){
    & $file @arguments
    if($LASTEXITCODE -ne 0){ throw "$file failed with exit code $LASTEXITCODE" }
}
$java=Join-Path $env:JAVA_HOME 'bin'
$bt=(Resolve-Path -LiteralPath $BuildTools).Path
$android=(Resolve-Path -LiteralPath $AndroidJar).Path
$prev=(Resolve-Path -LiteralPath $PreviousApk).Path
$key=(Resolve-Path -LiteralPath $Keystore).Path
if(!$env:COACH_KEY_PASS){ throw 'Set COACH_KEY_PASS before building' }
if((Get-FileHash -LiteralPath $prev).Hash -ne '5807f94173b9205c59e7799bbfa967b391809405fefc19accff587dabc4b5283'){ throw 'Expected CubeCoach-0.13.0.apk' }
Push-Location "$PSScriptRoot/.."
try {
    $src="app/src/main"
    $tmp="out/pkg-"+[guid]::NewGuid().ToString('N').Substring(0,8)
    foreach($sub in @('java','classes','dex','lib')){ New-Item -ItemType Directory -Path "$tmp/$sub" -Force | Out-Null }
    $manifest=(Get-Content "$src/AndroidManifest.xml" -Encoding UTF8 -Raw).Replace('<manifest ', '<manifest package="dev.cubecoach.vision.auto" android:versionCode="17" android:versionName="0.14.0" ').Replace('<application ', '<application android:extractNativeLibs="true" ')
    [IO.File]::WriteAllText((Join-Path (Get-Location) "$tmp/AndroidManifest.xml"),$manifest,[Text.UTF8Encoding]::new($false))
    Invoke-BuildTool "$bt/aapt2.exe" @('compile','--dir',"$src/res",'-o',"$tmp/res.zip")
    Invoke-BuildTool "$bt/aapt2.exe" @('link','--custom-package','dev.cubecoach.vision','-I',$android,'--min-sdk-version','26','--target-sdk-version','35','--manifest',"$tmp/AndroidManifest.xml",'--java',"$tmp/java",'-o',"$tmp/base.apk","$tmp/res.zip")
    $sources=Get-ChildItem -Path "$src/java","$tmp/java" -Filter '*.java' -File -Recurse
    Invoke-BuildTool "$java/javac.exe" (@('-source','8','-target','8','-encoding','UTF-8','-bootclasspath',"$bt/core-lambda-stubs.jar;$android",'-d',"$tmp/classes") + $sources.FullName)
    Invoke-BuildTool "$java/jar.exe" @('cf',"$tmp/code.jar",'-C',"$tmp/classes",'.')
    Invoke-BuildTool "$java/java.exe" @('-cp',"$bt/lib/d8.jar",'com.android.tools.r8.D8','--lib',$android,'--min-api','26','--output',"$tmp/dex","$tmp/code.jar")
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $base=[IO.Compression.ZipFile]::OpenRead($prev)
    $archive=[IO.Compression.ZipFile]::Open((Resolve-Path "$tmp/base.apk").Path,[IO.Compression.ZipArchiveMode]::Update)
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Resolve-Path "$tmp/dex/classes.dex").Path,'classes.dex') | Out-Null
        foreach ($abi in @('arm64-v8a','armeabi-v7a','x86_64','x86')){
            $name="lib/$abi/libcoach.so"
            $entry=$base.GetEntry($name)
            if(!$entry){ throw "Missing $name" }
            $from=$entry.Open()
            $to=$archive.CreateEntry($name).Open()
            try { $from.CopyTo($to) } finally { $to.Dispose(); $from.Dispose() }
        }
    } finally { $archive.Dispose(); $base.Dispose() }
    $out="out/CubeCoach-0.14.0.apk"
    Invoke-BuildTool "$bt/zipalign.exe" @('-f','-P','16','4',"$tmp/base.apk","$tmp/aligned.apk")
    Invoke-BuildTool "$java/java.exe" @('-jar',"$bt/lib/apksigner.jar",'sign','--ks',$key,'--ks-pass','env:COACH_KEY_PASS','--key-pass','env:COACH_KEY_PASS','--out',$out,"$tmp/aligned.apk")
    Invoke-BuildTool "$java/java.exe" @('-jar',"$bt/lib/apksigner.jar",'verify','--verbose','--print-certs',$out)
    Invoke-BuildTool "$bt/zipalign.exe" @('-c','-P','16','4',$out)
    Invoke-BuildTool "$bt/aapt.exe" @('dump','badging',$out) | Select-String '^(package|sdkVersion|targetSdkVersion|native-code|uses-permission|launchable-activity)'
    Get-FileHash -LiteralPath $out
} finally { Pop-Location }
