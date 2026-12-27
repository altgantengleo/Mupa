# Headless ADB A/B Matrix Runner for Mupa V8.2 (PowerShell 5.1)
# Uses com.xeno.mupa.debug.MupaNetBenchReceiver (zero fragile UI taps!).
# ALWAYS targets emulator-NNNN only — NEVER touches physical devices!
param(
    [string]$Serial = "emulator-5554",
    [string]$OutRoot = "D:\MUPA\scripts\net-bench\ab_runs",
    [int]$Reps = 3,
    [int]$ObserveSeconds = 15,
    [string[]]$Variants = @(
        "M0_v82_default",
        "M1_cronet_on",
        "M2_dns_cache_on",
        "M3_dual_net_on",
        "M4_chunking_off",
        "M5_buf_450",
        "M5_buf_1000",
        "M5_buf_1500"
    ),
    [string[]]$Profiles = @("normal", "slow_cell")
)

$ErrorActionPreference = 'Continue'
$adb = "C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$receiver = "com.xeno.mupa.debug/com.xeno.mupa.debug.MupaNetBenchReceiver"
$parser = "D:\MUPA\scripts\net-bench\parse_bench_log.ps1"

if ($Serial -notmatch "^emulator-\d+$") {
    Write-Error "SAFETY BLOCK: Serial '$Serial' must match emulator-NNNN."
    exit 2
}

$stamp = Get-Date -Format "yyyyMMdd_HHmmss"
$runDir = Join-Path $OutRoot $stamp
New-Item -ItemType Directory -Force -Path $runDir | Out-Null

# 3-category corpus: YouTube direct (yt), Deezer (dz_), iTunes (it_)
$corpus = @(
    @{ Id = "gset79KMmt0";   Title = "Snowman";              Artist = "Sia";        Dur = 165000; Cat = "yt" },
    @{ Id = "kTJczUoc26U";   Title = "STAY";                 Artist = "The Kid LAROI"; Dur = 141000; Cat = "yt" },
    @{ Id = "dz_114811546";  Title = "Hymn for the Weekend"; Artist = "Coldplay";   Dur = 258000; Cat = "dz" },
    @{ Id = "dz_1063560152"; Title = "Yoru ni Kakeru";       Artist = "YOASOBI";    Dur = 261000; Cat = "dz" },
    @{ Id = "it_1440857781"; Title = "Blinding Lights";      Artist = "The Weeknd"; Dur = 200000; Cat = "it" },
    @{ Id = "it_159260351";  Title = "Fix You";              Artist = "Coldplay";   Dur = 295000; Cat = "it" }
)

function Set-EmuProfile {
    param([string]$Profile)
    if ($Profile -eq "normal") {
        & $adb -s $Serial shell svc wifi enable | Out-Null
        & $adb -s $Serial shell svc data enable | Out-Null
        & $adb -s $Serial emu network speed full | Out-Null
        & $adb -s $Serial emu network delay none | Out-Null
    } elseif ($Profile -eq "slow_cell") {
        & $adb -s $Serial shell svc wifi disable | Out-Null
        & $adb -s $Serial shell svc data enable | Out-Null
        & $adb -s $Serial emu network speed umts | Out-Null
        & $adb -s $Serial emu network delay 120:250 | Out-Null
    }
    Start-Sleep -Seconds 2
}

function Apply-AbVariant {
    param([string]$Variant)
    $args = @("-s", $Serial, "shell", "am", "broadcast", "-n", $receiver, "-a", "com.xeno.mupa.debug.BENCH_SET_AB", "--ez", "reset", "true")
    switch ($Variant) {
        "M0_v82_default"  { }
        "M1_cronet_on"    { $args += @("--ez", "cronet", "true") }
        "M2_dns_cache_on" { $args += @("--ez", "dns_cache", "true") }
        "M3_dual_net_on"  { $args += @("--ez", "dual_net", "true") }
        "M4_chunking_off" { $args += @("--ez", "chunking", "false") }
        "M5_buf_450"      { $args += @("--ei", "start_buffer_ms", "450") }
        "M5_buf_1000"     { $args += @("--ei", "start_buffer_ms", "1000") }
        "M5_buf_1500"     { $args += @("--ei", "start_buffer_ms", "1500") }
    }
    & $adb @args | Out-Null
    Start-Sleep -Milliseconds 400
}

function Invoke-CorpusTrial {
    param([hashtable]$Track, [bool]$ClearCache = $true, [bool]$KeepVerifiedId = $false)
    & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_PLAY_CORPUS `
        --es track_id "$($Track.Id)" `
        --es title "$($Track.Title)" `
        --es artist "$($Track.Artist)" `
        --el duration_ms $Track.Dur `
        --ez clear_cache ($ClearCache.ToString().ToLower()) `
        --ez keep_verified_id ($KeepVerifiedId.ToString().ToLower()) | Out-Null

    # Wait for FIRST_AUDIO or PLAYER_ERROR (up to 22s), then observe ObserveSeconds for rebuffers
    $deadline = [System.DateTime]::UtcNow.AddSeconds(22)
    $started = $false
    while ([System.DateTime]::UtcNow -lt $deadline) {
        $recent = (& $adb -s $Serial logcat -d -t 40 -s MupaNetBench:I MupaNetBench:W) -join "`n"
        if ($recent -match "EVENT=FIRST_AUDIO trackId=$([regex]::Escape($Track.Id))\b") {
            $started = $true
            break
        }
        if ($recent -match "EVENT=PLAYER_ERROR trackId=$([regex]::Escape($Track.Id))\b") {
            break
        }
        Start-Sleep -Milliseconds 250
    }
    if ($started -and $ObserveSeconds -gt 0) {
        Start-Sleep -Seconds $ObserveSeconds
    }
    & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_STOP | Out-Null
    Start-Sleep -Milliseconds 500
}

# Ensure app is running
& $adb -s $Serial shell am start -W -n "com.xeno.mupa.debug/com.xeno.mupa.MainActivityDefault" | Out-Null
Start-Sleep -Seconds 3

$matrixSummary = @()

foreach ($profile in $Profiles) {
    Set-EmuProfile $profile
    foreach ($variant in $Variants) {
        Write-Host "=========================================================="
        Write-Host ">>> PROFILE=$profile VARIANT=$variant (reps=$Reps x $($corpus.Count) tracks)"
        & $adb -s $Serial logcat -c | Out-Null
        Apply-AbVariant $variant

        for ($r = 1; $r -le $Reps; $r++) {
            Write-Host "    --- Rep $r/$Reps ---"
            foreach ($track in $corpus) {
                Invoke-CorpusTrial -Track $track -ClearCache $true -KeepVerifiedId $false
            }
        }

        $logFile = Join-Path $runDir "${profile}_${variant}.log"
        $jsonFile = Join-Path $runDir "${profile}_${variant}.json"
        $mdFile = Join-Path $runDir "${profile}_${variant}.md"
        & $adb -s $Serial logcat -d -v time -s MupaNetBench:I MupaNetBench:W MupaNetBench:E MupaPerf:D MupaCronet:I MupaCronet:W > $logFile
        & powershell -NoProfile -ExecutionPolicy Bypass -File $parser -LogFile $logFile -OutJson $jsonFile -OutMarkdown $mdFile | Out-Null

        if (Test-Path $jsonFile) {
            $j = Get-Content $jsonFile -Raw | ConvertFrom-Json
            $matrixSummary += [PSCustomObject]@{
                Profile = $profile
                Variant = $variant
                OK = "$($j.SuccessSessions)/$($j.TotalSessions)"
                ResolveP50 = $j.ResolveP50Ms
                ResolveP95 = $j.ResolveP95Ms
                TtfaP50 = $j.TtfaP50Ms
                TtfaP95 = $j.TtfaP95Ms
                Rebuffers = $j.TotalRebuffers
                StallRescues = $j.TotalStallRescues
                WrongSongs = $j.WrongSongs
            }
        }
    }
}

# Restore normal network & default A/B flags
Set-EmuProfile "normal"
Apply-AbVariant "M0_v82_default"

$matrixCsv = Join-Path $runDir "matrix_summary.csv"
$matrixSummary | Export-Csv -Path $matrixCsv -NoTypeInformation -Encoding UTF8
Write-Output ""
Write-Output "=== A/B MATRIX SUMMARY ($runDir) ==="
$matrixSummary | Format-Table -AutoSize
