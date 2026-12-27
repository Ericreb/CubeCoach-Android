# Geometry sanity tests against the app's actual Java drawing code in a Java2D harness.
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot
$j=Join-Path $env:JAVA_HOME 'bin'
$dir=Join-Path $root ('out/arrow-'+[guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory -Path $dir | Out-Null
foreach($name in 'ArrowLight','GuideArrow','PivotArrow'){
    $src=Join-Path $root "app/src/main/java/dev/cubecoach/vision/$name.java"
    $lines=Get-Content -Encoding UTF8 -LiteralPath $src | Where-Object {$_ -notmatch '^(package |import android\.)'}
    [IO.File]::WriteAllLines((Join-Path $dir "$name.java"),[string[]]$lines,[Text.UTF8Encoding]::new($false))
}
$files=(Get-ChildItem $dir -Filter '*.java').FullName
& "$j/javac.exe" -encoding UTF-8 -d $dir "$PSScriptRoot/arrow/ArrowTest.java" $files
if($LASTEXITCODE){throw 'Arrow test compile failed'}
& "$j/java.exe" '-Djava.awt.headless=true' -cp $dir ArrowTest
if($LASTEXITCODE){throw 'Arrow geometry failed'}
