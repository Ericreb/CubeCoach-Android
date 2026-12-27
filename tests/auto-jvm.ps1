# Windows/JDK 17 replay. The reference model replaces only Puzzle for JVM
# testing. No production source, APK, or device classes are modified here.
$ErrorActionPreference="Stop"
$bin=Join-Path $env:JAVA_HOME 'bin'
Push-Location "$PSScriptRoot/.."
try {
    $v="app/src/main/java/dev/cubecoach/vision"
    $output="out/auto-test-"+[guid]::NewGuid().ToString('N').Substring(0,8)
    New-Item -ItemType Directory -Path $output | Out-Null
    $targets=[regex]::Matches((Get-Content tests/jni.sh -Raw),'(?:\$J|tests)/\w+\.java') | ForEach-Object {
        if($_.Value -eq '$J/Puzzle.java'){'tests/reference/Puzzle.java'}else{$_.Value.Replace('$J',$v)}
    }
    & "$bin/javac.exe" -encoding UTF-8 -d $output $targets
    if($LASTEXITCODE){throw "JVM test build failed"}
    foreach($name in @('Recorded14Check','Hints14Check','Free13Check','Guidance10Check','Guide70Check','Recorded11Check',
        'Continuity10Check','OcclusionGuidanceCheck','AlignmentCheck','LiveGeometryCheck',
        'Model61Check','FreeStress','Arc13Check')){
        & "$bin/java.exe" -Xmx256m -cp $output "dev.cubecoach.vision.$name"
        if($LASTEXITCODE){throw "Failed $name"}
    }
} finally { Pop-Location }
