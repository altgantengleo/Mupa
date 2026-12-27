# Fast finisher for remaining Section 7 A/B variants (<= 2 minutes total)
param(
    [string]$Serial = "emulator-5554",
    [string]$OutDir = "D:\MUPA\scripts\net-bench\results_v82_ab"
)
$ErrorActionPreference = 'Continue'
$adb = "C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$receiver = "com.xeno.mupa.debug/com.xeno.mupa.debug.MupaNetBenchReceiver"
$parser = "D:\MUPA\scripts\net-bench\parse_bench_log.ps1"

# Ensure slow_cell is active
& $adb -s $Serial shell svc wifi disable | Out-Null
& $adb -s $Serial shell svc data enable | Out-Null
& $adb -s $Serial emu network speed umts | Out-Null
& $adb -s $Serial emu network delay 120:250 | Out-Null
Start-Sleep -Seconds 1

# Exact same yt + dz tracks from M0/M1/M2 (3 reps each = 6 trials per variant, 3s observe)
$corpus = @(
    @{ Id = "dz_114811546";  Title = "Hymn for the Weekend"; Artist = "Coldplay"; Dur = 258000; Cat = "dz" },
    @{ Id = "it_1440857781"; Title = "Blinding Lights";      Artist = "The Weeknd"; Dur = 200000; Cat = "it" }
)

$variants = @("M3_dual_net_on", "M4_chunking_off", "M5_buf_450", "M5_buf_1000")

foreach ($variant in $variants) {
    Write-Host ">>> FAST VARIANT=$variant (slow_cell, 3 reps x 2 tracks, 3s observe)"
    & $adb -s $Serial logcat -c | Out-Null
    $args = @("-s", $Serial, "shell", "am", "broadcast", "-n", $receiver, "-a", "com.xeno.mupa.debug.BENCH_SET_AB", "--ez", "reset", "true")
    switch ($variant) {
        "M3_dual_net_on"  { $args += @("--ez", "dual_net", "true") }
        "M4_chunking_off" { $args += @("--ez", "chunking", "false") }
        "M5_buf_450"      { $args += @("--ei", "start_buffer_ms", "450") }
        "M5_buf_1000"     { $args += @("--ei", "start_buffer_ms", "1000") }
    }
    & $adb @args | Out-Null
    if ($variant -eq "M3_dual_net_on") {
        Start-Sleep -Seconds 2
        & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_SET_AB | Out-Null
    } else {
        Start-Sleep -Milliseconds 400
    }

    for ($r = 1; $r -le 3; $r++) {
        foreach ($track in $corpus) {
            & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_PLAY_CORPUS `
                --es track_id "$($track.Id)" --es title "$($track.Title)" --es artist "$($track.Artist)" `
                --el duration_ms $track.Dur --ez clear_cache true --ez keep_verified_id false | Out-Null
            $deadline = [System.DateTime]::UtcNow.AddSeconds(16)
            $started = $false
            while ([System.DateTime]::UtcNow -lt $deadline) {
                $recent = (& $adb -s $Serial logcat -d -t 40 -s MupaNetBench:I) -join "`n"
                if ($recent -match "EVENT=FIRST_AUDIO trackId=$([regex]::Escape($track.Id))\b") { $started = $true; break }
                if ($recent -match "EVENT=PLAYER_ERROR trackId=$([regex]::Escape($track.Id))\b") { break }
                Start-Sleep -Milliseconds 250
            }
            if ($started) { Start-Sleep -Seconds 3 }
            & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_STOP | Out-Null
            Start-Sleep -Milliseconds 300
        }
    }

    $runName = "slow_cell_$variant"
    $logFile = Join-Path $OutDir "${runName}.log"
    $jsonFile = Join-Path $OutDir "${runName}.json"
    $mdFile = Join-Path $OutDir "${runName}.md"
    & $adb -s $Serial logcat -d -v time -s MupaNetBench:I MupaPerf:D MupaCronet:I > $logFile
    & powershell -NoProfile -ExecutionPolicy Bypass -File $parser -LogFile $logFile -OutJson $jsonFile -OutMarkdown $mdFile | Out-Null
    $j = Get-Content $jsonFile -Raw | ConvertFrom-Json
    Write-Host ("    DONE {0}: OK={1}/{2} TTFA_p50={3}ms TTFA_p95={4}ms res_p50={5}ms rebuf={6} wrong={7}" -f $runName, $j.SuccessSessions, $j.TotalSessions, $j.TtfaP50Ms, $j.TtfaP95Ms, $j.ResolveP50Ms, $j.TotalRebuffers, $j.WrongSongs)
}

# Reset emulator cleanly to normal Wi-Fi + default A/B flags for chaos handoff!
& $adb -s $Serial shell svc wifi enable | Out-Null
& $adb -s $Serial shell svc data enable | Out-Null
& $adb -s $Serial emu network speed full | Out-Null
& $adb -s $Serial emu network delay none | Out-Null
& $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_SET_AB --ez reset true | Out-Null
Write-Host ">>> EMULATOR RESET TO CLEAN WIFI/FULL + DEFAULT A/B FLAGS!"
