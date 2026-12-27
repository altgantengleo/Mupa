# Reproducible Gradle baseline unit test runner (PowerShell 5.1, Windows low-RAM flags)
param(
    [switch]$OnlineFallback = $false,
    [switch]$Rerun = $true
)

$ErrorActionPreference = 'Continue'
$env:JAVA_HOME = "C:\Users\USER\.jdks\openjdk-21.0.2"
$mupaDir = "D:\MUPA"

$gradleArgs = @(
    ":streaming:api:test",
    ":streaming:innertube:test",
    ":streaming:aggregator:test",
    ":playback:testDebugUnitTest"
)
if ($Rerun) {
    $gradleArgs = @(
        ":streaming:api:test", "--rerun",
        ":streaming:innertube:test", "--rerun",
        ":streaming:aggregator:test", "--rerun",
        ":playback:testDebugUnitTest", "--rerun"
    )
}
if (-not $OnlineFallback) {
    $gradleArgs += "--offline"
}
$gradleArgs += @(
    "--no-daemon",
    "--no-parallel",
    "--max-workers=1",
    "-Pandroid.r8.maxWorkers=1",
    "-Dorg.gradle.jvmargs=-Xmx1792m -XX:+UseSerialGC -XX:CICompilerCount=2 -XX:MaxMetaspaceSize=512m -XX:ReservedCodeCacheSize=160m"
)

Push-Location $mupaDir
$sw = [System.Diagnostics.Stopwatch]::StartNew()
& .\gradlew.bat @gradleArgs
$exitCode = $LASTEXITCODE
$sw.Stop()
Pop-Location

Write-Output ""
Write-Output "=== BASELINE TEST SUMMARY (exit=$exitCode, wall=$([math]::Round($sw.Elapsed.TotalSeconds, 2))s) ==="
$modules = @(
    @{ Name = ":streaming:api:test"; Path = "streaming\api\build\test-results\test" },
    @{ Name = ":streaming:innertube:test"; Path = "streaming\innertube\build\test-results\test" },
    @{ Name = ":streaming:aggregator:test"; Path = "streaming\aggregator\build\test-results\test" },
    @{ Name = ":playback:testDebugUnitTest"; Path = "playback\build\test-results\testDebugUnitTest" }
)

$totTests = 0; $totFail = 0; $totErr = 0; $totSkip = 0; $totTime = 0.0
foreach ($m in $modules) {
    $dir = Join-Path $mupaDir $m.Path
    $tests = 0; $fail = 0; $err = 0; $skip = 0; $time = 0.0; $suites = 0
    if (Test-Path $dir) {
        Get-ChildItem $dir -Filter "TEST-*.xml" | ForEach-Object {
            $suites++
            [xml]$x = Get-Content $_.FullName
            $ts = $x.testsuite
            $tests += [int]$ts.tests
            $fail += [int]$ts.failures
            $err += [int]$ts.errors
            $skip += [int]$ts.skipped
            $time += [double]$ts.time
        }
    }
    $passed = $tests - $fail - $err - $skip
    $totTests += $tests; $totFail += $fail; $totErr += $err; $totSkip += $skip; $totTime += $time
    Write-Output ("{0,-32} suites={1,2} tests={2,3} pass={3,3} fail={4} err={5} skip={6} time={7:N3}s" -f $m.Name, $suites, $tests, $passed, $fail, $err, $skip, $time)
}
Write-Output ("{0,-32} tests={1,3} pass={2,3} fail={3} err={4} skip={5} sumTime={6:N3}s" -f "TOTAL", $totTests, ($totTests - $totFail - $totErr - $totSkip), $totFail, $totErr, $totSkip, $totTime)
exit $exitCode
