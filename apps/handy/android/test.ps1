param([string]$JavaHome = $env:JAVA_HOME)
$ErrorActionPreference = "Stop"
$output = Join-Path $PSScriptRoot "app\build\core-tests"
New-Item -ItemType Directory -Force -Path $output | Out-Null
$source = Join-Path $PSScriptRoot "app\src\main\java\app\handy\phone\direct"
& (Join-Path $JavaHome "bin\javac.exe") -d $output (Join-Path $source "Rpc.java") (Join-Path $source "MotionEngine.java") (Join-Path $source "BleQueueTiming.java") (Join-Path $source "BlePointReducer.java") (Join-Path $source "LoopLibrary.java") (Join-Path $source "LoopStore.java") (Join-Path $source "LoopSmoother.java") (Join-Path $source "LoopTiming.java") (Join-Path $source "LoopSpeedRamp.java") (Join-Path $source "StrokeHistory.java") (Join-Path $source "StrokeRange.java") (Join-Path $PSScriptRoot "tests\CoreTest.java")
if ($LASTEXITCODE -ne 0) { throw "Core test compilation failed." }
& (Join-Path $JavaHome "bin\java.exe") -cp $output app.handy.phone.direct.CoreTest
if ($LASTEXITCODE -ne 0) { throw "Core tests failed." }
