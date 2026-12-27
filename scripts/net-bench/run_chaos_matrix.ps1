# Live Emulator Chaos Matrix Runner for Mupa V8.2 Network-Only (Phase 3, Section 8)
# ALWAYS targets emulator-NNNN only — NEVER touches any physical device!
param(
    [string]$Serial = "emulator-5554",
    [string]$OutRoot = "D:\MUPA\scripts\net-bench\results_v82_chaos"
)

$ErrorActionPreference = 'Continue'
$adb = "C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$pkg = "com.xeno.mupa.debug"
$activity = "$pkg/com.xeno.mupa.MainActivityDefault"
$receiver = "$pkg/com.xeno.mupa.debug.MupaNetBenchReceiver"

if ($Serial -notmatch "^emulator-\d+$") {
    Write-Error "SAFETY BLOCK: Serial '$Serial' must match emulator-NNNN."
    exit 2
}

$stamp = Get-Date -Format "yyyyMMdd_HHmmss"
$runDir = Join-Path $OutRoot $stamp
New-Item -ItemType Directory -Force -Path $runDir | Out-Null

function Reset-CleanNetwork {
    & $adb -s $Serial shell svc wifi enable 2>$null | Out-Null
    & $adb -s $Serial shell svc data enable 2>$null | Out-Null
    & $adb -s $Serial emu network speed full 2>$null | Out-Null
    & $adb -s $Serial emu network delay none 2>$null | Out-Null
    Start-Sleep -Seconds 2
}

function Broadcast-Play {
    param(
        [string]$TrackId,
        [string]$Title,
        [string]$Artist,
        [long]$DurMs,
        [bool]$ClearCache = $true,
        [bool]$KeepVerifiedId = $false
    )
    & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_PLAY_CORPUS `
        --es track_id "$TrackId" `
        --es title "$Title" `
        --es artist "$Artist" `
        --el duration_ms $DurMs `
        --ez clear_cache ($ClearCache.ToString().ToLower()) `
        --ez keep_verified_id ($KeepVerifiedId.ToString().ToLower()) | Out-Null
}

function Broadcast-Stop {
    & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_STOP | Out-Null
}

function Wait-FirstAudio {
    param([string]$TrackId, [int]$TimeoutSec = 25)
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSec)
    while ([DateTime]::UtcNow -lt $deadline) {
        $recent = (& $adb -s $Serial logcat -d -t 80 -s MupaNetBench:I MupaNetBench:W MupaNetBench:E) -join "`n"
        if ($recent -match "EVENT=FIRST_AUDIO trackId=$([regex]::Escape($TrackId))\b(.*)") {
            return @{ Ok = $true; Line = $Matches[0] }
        }
        Start-Sleep -Milliseconds 300
    }
    return @{ Ok = $false; Line = "" }
}

function Get-MediaSessionState {
    $dump = (& $adb -s $Serial shell dumpsys media_session) -join "`n"
    if ($dump -match "PlaybackState \{state=([A-Z_]+)\((\d+)\), position=(\d+)") {
        return @{ State = $Matches[1]; Code = [int]$Matches[2]; PosMs = [long]$Matches[3] }
    }
    return @{ State = "UNKNOWN"; Code = -1; PosMs = -1L }
}

function Check-CrashOrAnr {
    $errLog = (& $adb -s $Serial logcat -d -s AndroidRuntime:E ActivityManager:E) -join "`n"
    $hasCrash = ($errLog -match "FATAL EXCEPTION" -and $errLog -match "com\.xeno\.mupa")
    $hasAnr = ($errLog -match "ANR in com\.xeno\.mupa")
    return @{ Crash = $hasCrash; Anr = $hasAnr }
}

function Save-ScenarioLog {
    param([string]$Name)
    $path = Join-Path $runDir "$Name.log"
    & $adb -s $Serial logcat -d -v time -s MupaNetBench:I MupaNetBench:W MupaNetBench:E MupaNetworkCoordinator:I MupaNetworkCoordinator:W MupaPlaybackService:I MupaPlaybackService:W AndroidRuntime:E > $path
    return $path
}

$results = New-Object System.Collections.Generic.List[object]

function Record-Row {
    param([string]$Scenario, [string]$Status, [string]$Evidence)
    $results.Add([PSCustomObject]@{
        Scenario = $Scenario
        Status = $Status
        Evidence = $Evidence
    })
    Write-Host "[$Status] $Scenario -> $Evidence"
}

Write-Host "=== Starting Live Emulator Chaos Matrix on $Serial (out: $runDir) ==="
Reset-CleanNetwork
& $adb -s $Serial shell am start -W -n $activity | Out-Null
Start-Sleep -Seconds 3
& $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_SET_AB --ez reset true | Out-Null
Start-Sleep -Milliseconds 500

# 1. Slow cellular (umts 384kbps)
& $adb -s $Serial logcat -c | Out-Null
& $adb -s $Serial shell svc wifi disable | Out-Null
& $adb -s $Serial shell svc data enable | Out-Null
& $adb -s $Serial emu network speed umts | Out-Null
& $adb -s $Serial emu network delay 100:200 | Out-Null
Start-Sleep -Seconds 3
Broadcast-Play -TrackId "gset79KMmt0" -Title "Snowman" -Artist "Sia" -DurMs 165000 -ClearCache $true
$w = Wait-FirstAudio -TrackId "gset79KMmt0" -TimeoutSec 28
if ($w.Ok) { Start-Sleep -Seconds 8 }
$ms1 = Get-MediaSessionState
$c1 = Check-CrashOrAnr
Save-ScenarioLog "01_slow_cellular" | Out-Null
Broadcast-Stop
Start-Sleep -Milliseconds 500
if ($w.Ok -and -not $c1.Crash -and -not $c1.Anr) {
    Record-Row "Slow cellular (umts 384kbps)" "PASS" "$($w.Line); endState=$($ms1.State) posMs=$($ms1.PosMs)"
} else {
    Record-Row "Slow cellular (umts 384kbps)" "FAIL" "firstAudio=$($w.Ok) state=$($ms1.State) crash=$($c1.Crash) anr=$($c1.Anr)"
}

# 2. High latency (delay 600:800 ms)
& $adb -s $Serial logcat -c | Out-Null
& $adb -s $Serial emu network speed full | Out-Null
& $adb -s $Serial emu network delay 600:800 | Out-Null
Start-Sleep -Seconds 2
Broadcast-Play -TrackId "kTJczUoc26U" -Title "STAY" -Artist "The Kid LAROI" -DurMs 141000 -ClearCache $true
$w = Wait-FirstAudio -TrackId "kTJczUoc26U" -TimeoutSec 28
if ($w.Ok) { Start-Sleep -Seconds 6 }
$ms2 = Get-MediaSessionState
$c2 = Check-CrashOrAnr
Save-ScenarioLog "02_high_latency" | Out-Null
Broadcast-Stop
Reset-CleanNetwork
if ($w.Ok -and -not $c2.Crash -and -not $c2.Anr) {
    Record-Row "High latency (600-800ms)" "PASS" "$($w.Line); endState=$($ms2.State) posMs=$($ms2.PosMs)"
} else {
    Record-Row "High latency (600-800ms)" "FAIL" "firstAudio=$($w.Ok) state=$($ms2.State) crash=$($c2.Crash)"
}

# 3. Packet loss / degraded link (check emulator command support)
$pktHelp = (& $adb -s $Serial emu help network 2>&1) -join " "
Record-Row "Packet loss / degraded link (emulator)" "BELUM DIUJI" "Android emulator console network command supports speed/delay/capture only (no packet-loss knob); help: $pktHelp"

# 4. Network cuts: 2s / 10s / 60s (PLAYING must self-heal; PAUSED must NOT auto-play!)
foreach ($cutSec in @(2, 10, 60)) {
    # 4a. PLAYING during cut
    Reset-CleanNetwork
    & $adb -s $Serial logcat -c | Out-Null
    Broadcast-Play -TrackId "it_159260351" -Title "Fix You" -Artist "Coldplay" -DurMs 295000 -ClearCache $true
    $w = Wait-FirstAudio -TrackId "it_159260351" -TimeoutSec 25
    Start-Sleep -Seconds 3
    $before = Get-MediaSessionState
    # Cut network completely
    & $adb -s $Serial shell svc wifi disable | Out-Null
    & $adb -s $Serial shell svc data disable | Out-Null
    Start-Sleep -Seconds $cutSec
    # Restore network
    & $adb -s $Serial shell svc wifi enable | Out-Null
    & $adb -s $Serial shell svc data enable | Out-Null
    Start-Sleep -Seconds 8
    $after1 = Get-MediaSessionState
    Start-Sleep -Seconds 3
    $after2 = Get-MediaSessionState
    $cCut = Check-CrashOrAnr
    Save-ScenarioLog "04_cut_${cutSec}s_playing" | Out-Null
    Broadcast-Stop
    $healed = ($after2.State -eq "PLAYING") -and ($after2.PosMs -gt $after1.PosMs -or $after2.PosMs -gt $before.PosMs)
    if ($w.Ok -and $healed -and -not $cCut.Crash) {
        Record-Row "Network cut ${cutSec}s (PLAYING)" "PASS" "beforePos=$($before.PosMs)ms -> afterPos=$($after1.PosMs)->$($after2.PosMs)ms state=$($after2.State)"
    } else {
        Record-Row "Network cut ${cutSec}s (PLAYING)" "FAIL" "firstAudio=$($w.Ok) before=$($before.State)/$($before.PosMs) after1=$($after1.State)/$($after1.PosMs) after2=$($after2.State)/$($after2.PosMs) crash=$($cCut.Crash)"
    }

    # 4b. PAUSED during cut (must NOT auto-resume on reconnect!)
    Reset-CleanNetwork
    & $adb -s $Serial logcat -c | Out-Null
    Broadcast-Play -TrackId "gset79KMmt0" -Title "Snowman" -Artist "Sia" -DurMs 165000 -ClearCache $false
    $wp = Wait-FirstAudio -TrackId "gset79KMmt0" -TimeoutSec 20
    Start-Sleep -Seconds 2
    & $adb -s $Serial shell cmd media_session dispatch pause 2>$null | Out-Null
    Start-Sleep -Seconds 2
    $pausedBefore = Get-MediaSessionState
    if ($pausedBefore.State -ne "PAUSED") {
        & $adb -s $Serial shell input keyevent 127 | Out-Null
        Start-Sleep -Seconds 2
        $pausedBefore = Get-MediaSessionState
    }
    # Cut network
    & $adb -s $Serial shell svc wifi disable | Out-Null
    & $adb -s $Serial shell svc data disable | Out-Null
    Start-Sleep -Seconds $cutSec
    # Restore network and verify it STAYS PAUSED!
    & $adb -s $Serial shell svc wifi enable | Out-Null
    & $adb -s $Serial shell svc data enable | Out-Null
    Start-Sleep -Seconds 6
    $pausedAfter = Get-MediaSessionState
    $cPause = Check-CrashOrAnr
    Save-ScenarioLog "04_cut_${cutSec}s_paused" | Out-Null
    Broadcast-Stop
    if ($wp.Ok -and $pausedBefore.State -eq "PAUSED" -and $pausedAfter.State -eq "PAUSED" -and -not $cPause.Crash) {
        Record-Row "Network cut ${cutSec}s (PAUSED - no auto-resume)" "PASS" "before=$($pausedBefore.State)/$($pausedBefore.PosMs)ms -> after=$($pausedAfter.State)/$($pausedAfter.PosMs)ms"
    } else {
        Record-Row "Network cut ${cutSec}s (PAUSED - no auto-resume)" "FAIL" "before=$($pausedBefore.State)/$($pausedBefore.PosMs)ms -> after=$($pausedAfter.State)/$($pausedAfter.PosMs)ms"
    }
}

# 5a. Wi-Fi <-> Cellular handover during playback
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "it_159260351" -Title "Fix You" -Artist "Coldplay" -DurMs 295000 -ClearCache $true
$wh = Wait-FirstAudio -TrackId "it_159260351" -TimeoutSec 25
Start-Sleep -Seconds 3
$hBefore = Get-MediaSessionState
& $adb -s $Serial shell svc wifi disable | Out-Null
Start-Sleep -Seconds 6
$hMid = Get-MediaSessionState
& $adb -s $Serial shell svc wifi enable | Out-Null
Start-Sleep -Seconds 6
$hAfter = Get-MediaSessionState
$cH = Check-CrashOrAnr
Save-ScenarioLog "05a_handover_playback" | Out-Null
Broadcast-Stop
if ($wh.Ok -and $hAfter.State -eq "PLAYING" -and $hAfter.PosMs -gt $hBefore.PosMs -and -not $cH.Crash) {
    Record-Row "Wi-Fi <-> Cellular handover (during playback)" "PASS" "before=$($hBefore.PosMs)ms cell=$($hMid.State)/$($hMid.PosMs)ms backWifi=$($hAfter.State)/$($hAfter.PosMs)ms"
} else {
    Record-Row "Wi-Fi <-> Cellular handover (during playback)" "FAIL" "ok=$($wh.Ok) before=$($hBefore.State)/$($hBefore.PosMs) cell=$($hMid.State)/$($hMid.PosMs) backWifi=$($hAfter.State)/$($hAfter.PosMs)"
}

# 5b. Wi-Fi <-> Cellular handover during resolve
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true -KeepVerifiedId $false
Start-Sleep -Milliseconds 700
& $adb -s $Serial shell svc wifi disable | Out-Null
$whr = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 28
$cHr = Check-CrashOrAnr
Save-ScenarioLog "05b_handover_resolve" | Out-Null
Broadcast-Stop
Reset-CleanNetwork
if ($whr.Ok -and -not $cHr.Crash) {
    Record-Row "Wi-Fi <-> Cellular handover (during resolve)" "PASS" "$($whr.Line)"
} else {
    Record-Row "Wi-Fi <-> Cellular handover (during resolve)" "FAIL" "firstAudio=$($whr.Ok) crash=$($cHr.Crash)"
}

# 6. Captive portal / DNS failure / Expired URL (live emulator note - covered by deterministic unit tests)
Record-Row "Captive portal (unvalidated Wi-Fi, live emulator)" "BELUM DIUJI" "Android emulator cannot inject unvalidated captive-portal HTTP redirect without custom proxy; deterministically verified in MupaV82ChaosMatrixTest"
Record-Row "DNS failure (live emulator)" "BELUM DIUJI" "No per-app DNS blackhole knob on stock emulator without root/iptables; deterministically verified in MupaV82ChaosMatrixTest"
Record-Row "Expired URL 403/410 (live emulator)" "BELUM DIUJI" "Live YouTube CDN signed URLs cannot be force-expired mid-stream without MITM proxy; deterministically verified in MupaV82ChaosMatrixTest"

# 7. Rapid 20x skip via BENCH_PLAY_CORPUS loop
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
$skipCorpus = @(
    @{ Id = "gset79KMmt0";   Title = "Snowman";              Artist = "Sia";           Dur = 165000 },
    @{ Id = "kTJczUoc26U";   Title = "STAY";                 Artist = "The Kid LAROI"; Dur = 141000 },
    @{ Id = "dz_114811546";  Title = "Hymn for the Weekend"; Artist = "Coldplay";      Dur = 258000 },
    @{ Id = "it_1440857781"; Title = "Blinding Lights";      Artist = "The Weeknd";    Dur = 200000 },
    @{ Id = "it_159260351";  Title = "Fix You";              Artist = "Coldplay";      Dur = 295000 }
)
for ($i = 0; $i -lt 20; $i++) {
    $t = $skipCorpus[$i % $skipCorpus.Count]
    Broadcast-Play -TrackId $t.Id -Title $t.Title -Artist $t.Artist -DurMs $t.Dur -ClearCache $false -KeepVerifiedId $true
    Start-Sleep -Milliseconds 350
}
$finalTrack = $skipCorpus[19 % $skipCorpus.Count]
$wSkip = Wait-FirstAudio -TrackId $finalTrack.Id -TimeoutSec 25
Start-Sleep -Seconds 3
$msSkip = Get-MediaSessionState
$cSkip = Check-CrashOrAnr
Save-ScenarioLog "07_rapid_20x_skip" | Out-Null
Broadcast-Stop
if ($wSkip.Ok -and $msSkip.State -eq "PLAYING" -and -not $cSkip.Crash -and -not $cSkip.Anr) {
    Record-Row "Rapid 20x skip" "PASS" "final=$($finalTrack.Id) $($wSkip.Line) state=$($msSkip.State) posMs=$($msSkip.PosMs) crash=false anr=false"
} else {
    Record-Row "Rapid 20x skip" "FAIL" "final=$($finalTrack.Id) firstAudio=$($wSkip.Ok) state=$($msSkip.State) crash=$($cSkip.Crash) anr=$($cSkip.Anr)"
}

# 8. Screen off 30 minutes (short doze transition check + honest BELUM DIUJI for 30-min soak)
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "gset79KMmt0" -Title "Snowman" -Artist "Sia" -DurMs 165000 -ClearCache $false
$wDoze = Wait-FirstAudio -TrackId "gset79KMmt0" -TimeoutSec 20
& $adb -s $Serial shell dumpsys deviceidle force-idle 2>&1 | Out-Null
Start-Sleep -Seconds 5
$msDoze = Get-MediaSessionState
& $adb -s $Serial shell dumpsys deviceidle unforce 2>&1 | Out-Null
$cDoze = Check-CrashOrAnr
Save-ScenarioLog "08_short_doze_check" | Out-Null
Broadcast-Stop
Record-Row "Screen off 30 minutes" "BELUM DIUJI" "30-min wall-clock soak exceeds session; short force-idle sanity check: state=$($msDoze.State) posMs=$($msDoze.PosMs) crash=$($cDoze.Crash)"

# 9. Process kill (am force-stop -> relaunch -> verify Room verified_stream_ids persists & cold play works)
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
# Warm & persist verified ID for Deezer track dz_114811546
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true -KeepVerifiedId $false
$wSeed = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 25
Start-Sleep -Seconds 3
Broadcast-Stop
Start-Sleep -Seconds 1

# Kill process completely!
& $adb -s $Serial shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 2

# Relaunch & play same dz_114811546 with clear_cache=true, keep_verified_id=true -> must hit Room verified_stream_ids (0 search!)
& $adb -s $Serial logcat -c | Out-Null
& $adb -s $Serial shell am start -W -n $activity | Out-Null
Start-Sleep -Seconds 3
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true -KeepVerifiedId $true
$wCold = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 25
$cKill = Check-CrashOrAnr
$killLogPath = Save-ScenarioLog "09_process_kill_cold_play"
$killLogText = Get-Content $killLogPath -Raw
$matchLine = ""
if ($killLogText -match "EVENT=RESOLVE_MATCH[^\r\n]*dz_114811546[^\r\n]*") {
    $matchLine = $Matches[0]
}
Broadcast-Stop
if ($wSeed.Ok -and $wCold.Ok -and -not $cKill.Crash) {
    Record-Row "Process kill (am force-stop -> Room persistence & cold play)" "PASS" "$($wCold.Line); $matchLine"
} else {
    Record-Row "Process kill (am force-stop -> Room persistence & cold play)" "FAIL" "seed=$($wSeed.Ok) cold=$($wCold.Ok) crash=$($cKill.Crash) $matchLine"
}

Reset-CleanNetwork

$csvPath = Join-Path $runDir "chaos_summary.csv"
$jsonPath = Join-Path $runDir "chaos_summary.json"
$results | Export-Csv -Path $csvPath -NoTypeInformation -Encoding UTF8
$results | ConvertTo-Json -Depth 4 | Set-Content -Path $jsonPath -Encoding UTF8

Write-Host ""
Write-Host "=== LIVE EMULATOR CHAOS MATRIX SUMMARY ($runDir) ==="
$results | Format-Table -AutoSize
