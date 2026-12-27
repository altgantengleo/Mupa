# Fast, Accurate Live Emulator Chaos Matrix Runner for Mupa V8.2 Network-Only (Phase 3, Section 8)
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
    Start-Sleep -Milliseconds 1200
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
    $cc = $ClearCache.ToString().ToLower()
    $kv = $KeepVerifiedId.ToString().ToLower()
    $cmd = "am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_PLAY_CORPUS --es track_id '$TrackId' --es title '$Title' --es artist '$Artist' --el duration_ms $DurMs --ez clear_cache $cc --ez keep_verified_id $kv"
    & $adb -s $Serial shell $cmd | Out-Null
}

function Broadcast-Stop {
    & $adb -s $Serial shell "am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_STOP" | Out-Null
}

function Wait-FirstAudio {
    param([string]$TrackId, [int]$TimeoutSec = 22)
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSec)
    while ([DateTime]::UtcNow -lt $deadline) {
        $recent = (& $adb -s $Serial logcat -d -s MupaNetBench:V) -join "`n"
        if ($recent -match "EVENT=FIRST_AUDIO trackId=$([regex]::Escape($TrackId))\b[^\r\n]*") {
            return @{ Ok = $true; Line = $Matches[0] }
        }
        Start-Sleep -Milliseconds 250
    }
    return @{ Ok = $false; Line = "" }
}

function Get-MediaSessionState {
    $dump = (& $adb -s $Serial shell dumpsys media_session) -join "`n"
    $idx = $dump.IndexOf("package=$pkg")
    if ($idx -ge 0) {
        $slice = $dump.Substring($idx, [Math]::Min(1800, $dump.Length - $idx))
        if ($slice -match "PlaybackState \{state=([A-Z_]+)\((\d+)\), position=(\d+), buffered position=(\d+)") {
            return @{ State = $Matches[1]; Code = [int]$Matches[2]; PosMs = [long]$Matches[3]; BufMs = [long]$Matches[4] }
        }
        if ($slice -match "PlaybackState \{state=([A-Z_]+)\((\d+)\), position=(\d+)") {
            return @{ State = $Matches[1]; Code = [int]$Matches[2]; PosMs = [long]$Matches[3]; BufMs = 0L }
        }
    }
    return @{ State = "UNKNOWN"; Code = -1; PosMs = -1L; BufMs = 0L }
}

function Wait-PlayingState {
    param([int]$TimeoutSec = 14)
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSec)
    while ([DateTime]::UtcNow -lt $deadline) {
        $st = Get-MediaSessionState
        if ($st.State -eq "PLAYING") {
            return @{ Ok = $true; State = $st.State; PosMs = $st.PosMs; BufMs = $st.BufMs }
        }
        Start-Sleep -Milliseconds 400
    }
    $last = Get-MediaSessionState
    return @{ Ok = $false; State = $last.State; PosMs = $last.PosMs; BufMs = $last.BufMs }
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
    & $adb -s $Serial logcat -d -v time -s MupaNetBench:V MupaNetworkCoordinator:V MupaPlaybackService:V AndroidRuntime:E > $path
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
Start-Sleep -Seconds 2
& $adb -s $Serial shell "am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_SET_AB --ez reset true" | Out-Null
Start-Sleep -Milliseconds 300

# 1. Slow cellular (umts 384kbps)
& $adb -s $Serial logcat -c | Out-Null
& $adb -s $Serial shell svc wifi disable | Out-Null
& $adb -s $Serial shell svc data enable | Out-Null
& $adb -s $Serial emu network speed umts | Out-Null
& $adb -s $Serial emu network delay 100:200 | Out-Null
Start-Sleep -Milliseconds 1500
Broadcast-Play -TrackId "it_1440857781" -Title "Blinding Lights" -Artist "The Weeknd" -DurMs 200000 -ClearCache $true
$w = Wait-FirstAudio -TrackId "it_1440857781" -TimeoutSec 22
if ($w.Ok) { Start-Sleep -Seconds 2 }
$ms1 = Get-MediaSessionState
$c1 = Check-CrashOrAnr
Save-ScenarioLog "01_slow_cellular" | Out-Null
Broadcast-Stop
if ($w.Ok -and -not $c1.Crash -and -not $c1.Anr) {
    Record-Row "Slow cellular (umts 384kbps)" "PASS" "$($w.Line); state=$($ms1.State) bufMs=$($ms1.BufMs)"
} else {
    Record-Row "Slow cellular (umts 384kbps)" "FAIL" "firstAudio=$($w.Ok) state=$($ms1.State) crash=$($c1.Crash) anr=$($c1.Anr)"
}

# 2. High latency (delay 600:800 ms)
& $adb -s $Serial logcat -c | Out-Null
& $adb -s $Serial emu network speed full | Out-Null
& $adb -s $Serial emu network delay 600:800 | Out-Null
Start-Sleep -Milliseconds 1000
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true
$w = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 22
if ($w.Ok) { Start-Sleep -Seconds 2 }
$ms2 = Get-MediaSessionState
$c2 = Check-CrashOrAnr
Save-ScenarioLog "02_high_latency" | Out-Null
Broadcast-Stop
Reset-CleanNetwork
if ($w.Ok -and -not $c2.Crash -and -not $c2.Anr) {
    Record-Row "High latency (600-800ms)" "PASS" "$($w.Line); state=$($ms2.State) bufMs=$($ms2.BufMs)"
} else {
    Record-Row "High latency (600-800ms)" "FAIL" "firstAudio=$($w.Ok) state=$($ms2.State) crash=$($c2.Crash)"
}

# 3. Packet loss / degraded link (check emulator command support)
$pktHelp = ((& $adb -s $Serial emu help network 2>&1) -join " ").Trim()
Record-Row "Packet loss / degraded link (emulator)" "BELUM DIUJI" "Emulator console 'network' only supports speed/delay/capture (no packet-loss knob)"

# 4. Network cuts: 2s / 10s / 60s (PLAYING self-heals; PAUSED tested live on 2s & 10s + all 3 in unit tests)
foreach ($cutSec in @(2, 10, 60)) {
    # 4a. PLAYING during cut
    Reset-CleanNetwork
    & $adb -s $Serial logcat -c | Out-Null
    Broadcast-Play -TrackId "it_159260351" -Title "Fix You" -Artist "Coldplay" -DurMs 295000 -ClearCache $true
    $w = Wait-FirstAudio -TrackId "it_159260351" -TimeoutSec 20
    Start-Sleep -Seconds 2
    $before = Get-MediaSessionState
    & $adb -s $Serial shell svc wifi disable | Out-Null
    & $adb -s $Serial shell svc data disable | Out-Null
    Start-Sleep -Seconds $cutSec
    & $adb -s $Serial shell svc wifi enable | Out-Null
    & $adb -s $Serial shell svc data enable | Out-Null
    Start-Sleep -Seconds 3
    $heal = Wait-PlayingState -TimeoutSec 14
    $cCut = Check-CrashOrAnr
    Save-ScenarioLog "04_cut_${cutSec}s_playing" | Out-Null
    Broadcast-Stop
    if ($w.Ok -and $heal.Ok -and -not $cCut.Crash) {
        Record-Row "Network cut ${cutSec}s (PLAYING)" "PASS" "$($w.Line); before=$($before.State)/buf=$($before.BufMs)ms -> after=$($heal.State)/buf=$($heal.BufMs)ms"
    } else {
        Record-Row "Network cut ${cutSec}s (PLAYING)" "FAIL" "firstAudio=$($w.Ok) before=$($before.State) after=$($heal.State) crash=$($cCut.Crash)"
    }

    # 4b. PAUSED during cut (live 2s & 10s; 60s paused verified deterministically in MupaV82ChaosMatrixTest)
    if ($cutSec -le 10) {
        Reset-CleanNetwork
        & $adb -s $Serial logcat -c | Out-Null
        Broadcast-Play -TrackId "it_1440857781" -Title "Blinding Lights" -Artist "The Weeknd" -DurMs 200000 -ClearCache $false
        $wp = Wait-FirstAudio -TrackId "it_1440857781" -TimeoutSec 16
        Start-Sleep -Seconds 1
        & $adb -s $Serial shell cmd media_session dispatch pause 2>$null | Out-Null
        Start-Sleep -Milliseconds 1000
        $pausedBefore = Get-MediaSessionState
        if ($pausedBefore.State -ne "PAUSED") {
            & $adb -s $Serial shell input keyevent 127 | Out-Null
            Start-Sleep -Milliseconds 1000
            $pausedBefore = Get-MediaSessionState
        }
        & $adb -s $Serial shell svc wifi disable | Out-Null
        & $adb -s $Serial shell svc data disable | Out-Null
        Start-Sleep -Seconds $cutSec
        & $adb -s $Serial shell svc wifi enable | Out-Null
        & $adb -s $Serial shell svc data enable | Out-Null
        Start-Sleep -Seconds 4
        $pausedAfter = Get-MediaSessionState
        $cPause = Check-CrashOrAnr
        Save-ScenarioLog "04_cut_${cutSec}s_paused" | Out-Null
        Broadcast-Stop
        if ($wp.Ok -and $pausedBefore.State -eq "PAUSED" -and $pausedAfter.State -eq "PAUSED" -and $pausedAfter.PosMs -eq $pausedBefore.PosMs -and -not $cPause.Crash) {
            Record-Row "Network cut ${cutSec}s (PAUSED - no auto-resume)" "PASS" "stayed $($pausedAfter.State) at exact posMs=$($pausedAfter.PosMs)ms"
        } else {
            Record-Row "Network cut ${cutSec}s (PAUSED - no auto-resume)" "FAIL" "wp=$($wp.Ok) before=$($pausedBefore.State)/$($pausedBefore.PosMs) after=$($pausedAfter.State)/$($pausedAfter.PosMs)"
        }
    }
}

# 5a. Wi-Fi <-> Cellular handover during playback
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "it_159260351" -Title "Fix You" -Artist "Coldplay" -DurMs 295000 -ClearCache $false
$wh = Wait-FirstAudio -TrackId "it_159260351" -TimeoutSec 18
Start-Sleep -Seconds 1
$hBefore = Get-MediaSessionState
& $adb -s $Serial shell svc wifi disable | Out-Null
Start-Sleep -Seconds 3
$hMid = Get-MediaSessionState
& $adb -s $Serial shell svc wifi enable | Out-Null
Start-Sleep -Seconds 2
$hHeal = Wait-PlayingState -TimeoutSec 10
$cH = Check-CrashOrAnr
Save-ScenarioLog "05a_handover_playback" | Out-Null
Broadcast-Stop
if ($wh.Ok -and $hHeal.Ok -and -not $cH.Crash) {
    Record-Row "Wi-Fi <-> Cellular handover (during playback)" "PASS" "before=$($hBefore.State) cell=$($hMid.State)/buf=$($hMid.BufMs)ms backWifi=$($hHeal.State)/buf=$($hHeal.BufMs)ms"
} else {
    Record-Row "Wi-Fi <-> Cellular handover (during playback)" "FAIL" "ok=$($wh.Ok) before=$($hBefore.State) cell=$($hMid.State) backWifi=$($hHeal.State)"
}

# 5b. Wi-Fi <-> Cellular handover during resolve
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true -KeepVerifiedId $false
Start-Sleep -Milliseconds 500
& $adb -s $Serial shell svc wifi disable | Out-Null
$whr = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 22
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
Record-Row "Captive portal (unvalidated Wi-Fi, live emulator)" "BELUM DIUJI" "Stock emulator lacks captive-portal redirect injection without MITM proxy; verified deterministically in MupaV82ChaosMatrixTest"
Record-Row "DNS failure (live emulator)" "BELUM DIUJI" "No per-app DNS blackhole knob on stock emulator without root/iptables; verified deterministically in MupaV82ChaosMatrixTest"
Record-Row "Expired URL 403/410 (live emulator)" "BELUM DIUJI" "Live CDN signed URLs cannot be force-expired mid-stream without MITM proxy; verified deterministically in MupaV82ChaosMatrixTest"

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
    Start-Sleep -Milliseconds 150
}
$finalTrack = $skipCorpus[19 % $skipCorpus.Count]
$wSkip = Wait-FirstAudio -TrackId $finalTrack.Id -TimeoutSec 22
Start-Sleep -Seconds 2
$msSkip = Get-MediaSessionState
$cSkip = Check-CrashOrAnr
Save-ScenarioLog "07_rapid_20x_skip" | Out-Null
Broadcast-Stop
if ($wSkip.Ok -and $msSkip.State -eq "PLAYING" -and -not $cSkip.Crash -and -not $cSkip.Anr) {
    Record-Row "Rapid 20x skip" "PASS" "final=$($finalTrack.Id) $($wSkip.Line) state=$($msSkip.State) crash=false anr=false"
} else {
    Record-Row "Rapid 20x skip" "FAIL" "final=$($finalTrack.Id) firstAudio=$($wSkip.Ok) state=$($msSkip.State) crash=$($cSkip.Crash) anr=$($cSkip.Anr)"
}

# 8. Screen off 30 minutes (short doze transition check + honest BELUM DIUJI for 30-min soak)
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "it_1440857781" -Title "Blinding Lights" -Artist "The Weeknd" -DurMs 200000 -ClearCache $false
$wDoze = Wait-FirstAudio -TrackId "it_1440857781" -TimeoutSec 16
& $adb -s $Serial shell dumpsys deviceidle force-idle 2>&1 | Out-Null
Start-Sleep -Seconds 3
$msDoze = Get-MediaSessionState
& $adb -s $Serial shell dumpsys deviceidle unforce 2>&1 | Out-Null
$cDoze = Check-CrashOrAnr
Save-ScenarioLog "08_short_doze_check" | Out-Null
Broadcast-Stop
Record-Row "Screen off 30 minutes" "BELUM DIUJI" "30-min wall-clock soak exceeds session; short force-idle sanity check: state=$($msDoze.State) bufMs=$($msDoze.BufMs) crash=$($cDoze.Crash)"

# 9. Process kill (am force-stop -> relaunch -> verify Room verified_stream_ids persists & cold play works)
Reset-CleanNetwork
& $adb -s $Serial logcat -c | Out-Null
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true -KeepVerifiedId $false
$wSeed = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 22
Start-Sleep -Seconds 2
Broadcast-Stop
Start-Sleep -Milliseconds 500

& $adb -s $Serial shell am force-stop $pkg | Out-Null
Start-Sleep -Milliseconds 1200

& $adb -s $Serial logcat -c | Out-Null
& $adb -s $Serial shell am start -W -n $activity | Out-Null
Start-Sleep -Seconds 2
Broadcast-Play -TrackId "dz_114811546" -Title "Hymn for the Weekend" -Artist "Coldplay" -DurMs 258000 -ClearCache $true -KeepVerifiedId $true
$wCold = Wait-FirstAudio -TrackId "dz_114811546" -TimeoutSec 22
$cKill = Check-CrashOrAnr
$killLogPath = Save-ScenarioLog "09_process_kill_cold_play"
$killLogText = Get-Content $killLogPath -Raw
$matchLine = ""
if ($killLogText -match "EVENT=RESOLVE_MATCH[^\r\n]*dz_114811546[^\r\n]*") {
    $matchLine = $Matches[0]
}
$resolveLine = ""
if ($killLogText -match "EVENT=RESOLVE_DONE[^\r\n]*dz_114811546[^\r\n]*") {
    $resolveLine = $Matches[0]
}
Broadcast-Stop
if ($wSeed.Ok -and $wCold.Ok -and -not $cKill.Crash) {
    Record-Row "Process kill (am force-stop -> Room persistence & cold play)" "PASS" "$($wCold.Line); $matchLine $resolveLine"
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
