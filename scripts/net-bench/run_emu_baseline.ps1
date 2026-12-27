# Automated Emulator Baseline Runner for Mupa V8.2 (PowerShell 5.1)
# Targets ONLY emulator-5554 (never physical devices).
param(
    [string]$Serial = "emulator-5554",
    [string]$OutDir = "D:\MUPA\scripts\net-bench\results_baseline_c29939f_v2"
)

$ErrorActionPreference = 'Continue'
$adb = "C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe"

if ($Serial -notmatch "^emulator-\d+$") {
    Write-Error "SAFETY BLOCK: Must target emulator-NNNN only."
    exit 2
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Set-NetProfile {
    param([string]$Name)
    if ($Name -eq "normal") {
        & $adb -s $Serial shell svc wifi enable | Out-Null
        & $adb -s $Serial shell svc data enable | Out-Null
        & $adb -s $Serial emu network speed full | Out-Null
        & $adb -s $Serial emu network delay none | Out-Null
        Start-Sleep -Seconds 2
    } elseif ($Name -eq "slow_cell") {
        & $adb -s $Serial shell svc wifi disable | Out-Null
        & $adb -s $Serial shell svc data enable | Out-Null
        & $adb -s $Serial emu network speed umts | Out-Null
        & $adb -s $Serial emu network delay 120:250 | Out-Null
        Start-Sleep -Seconds 2
    }
    $activeNet = (& $adb -s $Serial shell dumpsys connectivity) | Select-String -Pattern "Active default network:" | Select-Object -First 1
    $emuStatus = (& $adb -s $Serial emu network status) -join " | "
    Write-Host ">>> PROFILE=$Name | $activeNet | $emuStatus"
}

function Get-PlaybackSnapshot {
    $raw = (& $adb -s $Serial shell dumpsys media_session) -join "`n"
    $state = "UNKNOWN"
    $pos = -1L
    $title = ""
    if ($raw -match 'state=([A-Z_]+)\((\d+)\),\s*position=(\d+)') {
        $state = $Matches[1]
        $pos = [long]$Matches[3]
    }
    if ($raw -match 'description=([^,\r\n]+)') {
        $title = $Matches[1].Trim()
    }
    return [PSCustomObject]@{ State = $state; PositionMs = $pos; Title = $title }
}

function Ensure-SearchScreen {
    # Tap Cari tab in bottom nav (420, 2220)
    & $adb -s $Serial shell input tap 420 2220 | Out-Null
    Start-Sleep -Milliseconds 600
}

function Run-TrackTrial {
    param([string]$Profile, [string]$Query, [int]$TrialIdx)
    Write-Host ">>> [$Profile #$TrialIdx] Searching '$Query'..."
    # Pause any currently playing track first so state transitions are clean
    & $adb -s $Serial shell input keyevent 127 | Out-Null
    Start-Sleep -Milliseconds 300
    Ensure-SearchScreen

    & $adb -s $Serial logcat -c | Out-Null
    # Clear search box & type query
    & $adb -s $Serial shell input tap 811 301 | Out-Null
    Start-Sleep -Milliseconds 350
    & $adb -s $Serial shell input tap 450 301 | Out-Null
    Start-Sleep -Milliseconds 350
    $encoded = $Query -replace ' ', '%s'
    & $adb -s $Serial shell input text $encoded | Out-Null
    & $adb -s $Serial shell input keyevent 66 | Out-Null
    $searchWaitSec = if ($Profile -eq "slow_cell") { 7 } else { 4 }
    Start-Sleep -Seconds $searchWaitSec
    # Dismiss keyboard
    & $adb -s $Serial shell input keyevent 4 | Out-Null
    Start-Sleep -Milliseconds 600

    # Locate first song row via UI dump
    & $adb -s $Serial shell uiautomator dump /sdcard/ui.xml | Out-Null
    & $adb -s $Serial pull /sdcard/ui.xml "$OutDir\ui_${Profile}_${TrialIdx}.xml" | Out-Null
    $tapX = 400; $tapY = 1000
    try {
        [xml]$xr = Get-Content "$OutDir\ui_${Profile}_${TrialIdx}.xml"
        $optNode = $xr.SelectNodes("//node[contains(@content-desc, 'Opsi lainnya untuk')]") | Select-Object -First 1
        if ($optNode -and $optNode.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
            $tapY = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
        }
    } catch {}

    # Record search first_result before clearing logcat for play tap
    $searchPerf = (& $adb -s $Serial logcat -d -v time -s MupaPerf:D | Select-String "first_result" | Select-Object -Last 1).Line

    & $adb -s $Serial logcat -c | Out-Null
    $prevSnap = Get-PlaybackSnapshot
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    & $adb -s $Serial shell input tap $tapX $tapY | Out-Null

    $ttfaMs = $null
    $resolvedTitle = ""
    $deadline = [System.DateTime]::UtcNow.AddSeconds(25)
    while ([System.DateTime]::UtcNow -lt $deadline) {
        $snap = Get-PlaybackSnapshot
        $isNewTrack = ($snap.Title -ne "" -and $snap.Title -ne $prevSnap.Title)
        if ($snap.State -eq "PLAYING" -and $isNewTrack) {
            $ttfaMs = [math]::Round($sw.Elapsed.TotalMilliseconds, 0)
            $resolvedTitle = $snap.Title
            break
        }
        Start-Sleep -Milliseconds 150
    }

    # Observe 12s window for rebuffers
    $rebufferCount = 0
    $wasPlaying = ($ttfaMs -ne $null)
    $obsEnd = [System.DateTime]::UtcNow.AddSeconds(12)
    while ([System.DateTime]::UtcNow -lt $obsEnd) {
        Start-Sleep -Milliseconds 500
        $snap = Get-PlaybackSnapshot
        if ($snap.State -eq "BUFFERING" -and $wasPlaying) {
            $rebufferCount++
            $wasPlaying = $false
        } elseif ($snap.State -eq "PLAYING") {
            $wasPlaying = $true
        }
    }

    $logFile = "$OutDir\trial_${Profile}_${TrialIdx}.log"
    & $adb -s $Serial logcat -d -v time -s MupaPerf:D MupaCronet:I MupaCronet:W ExoPlayerImpl:I > $logFile
    $perfLines = Select-String -Path $logFile -Pattern "MupaPerf\[time_to_audio\]" | ForEach-Object { $_.Line }
    $resolveMs = $null; $provider = ""; $fromCache = $false
    if ($perfLines) {
        $firstPerf = ($perfLines | Select-Object -First 1)
        if ($firstPerf -match 'provider=(\S+)') { $provider = $Matches[1] }
        if ($firstPerf -match 'ms=(\d+)') { $resolveMs = [long]$Matches[1] }
        if ($firstPerf -match 'cache=(\S+)') { $fromCache = ($Matches[1] -eq 'true') }
    }
    $cronetWarn = (Select-String -Path $logFile -Pattern "MupaCronet.*fallback").Count

    $res = [PSCustomObject]@{
        Profile = $Profile
        Trial = $TrialIdx
        Query = $Query
        ResolvedTitle = $resolvedTitle
        Provider = $provider
        FromCache = $fromCache
        ResolveMs = $resolveMs
        TtfaMs = $ttfaMs
        Rebuffers12s = $rebufferCount
        CronetFallbacks = $cronetWarn
        SearchPerf = $searchPerf
    }
    Write-Host ("    RESULT: title='{0}' provider={1} resolveMs={2} ttfaMs={3} rebuffers={4} cronetFb={5}" -f $res.ResolvedTitle, $res.Provider, $res.ResolveMs, $res.TtfaMs, $res.Rebuffers12s, $res.CronetFallbacks)
    return $res
}

$results = @()

Set-NetProfile "normal"
$normalQueries = @("Billie Eilish Birds of a Feather", "Bruno Mars Just The Way You Are", "Adele Someone Like You")
for ($i = 0; $i -lt $normalQueries.Count; $i++) {
    $results += Run-TrackTrial -Profile "normal" -Query $normalQueries[$i] -TrialIdx ($i + 1)
}

Set-NetProfile "slow_cell"
$slowQueries = @("Linkin Park Numb", "Tulus Hati Hati di Jalan", "Queen Bohemian Rhapsody")
for ($i = 0; $i -lt $slowQueries.Count; $i++) {
    $results += Run-TrackTrial -Profile "slow_cell" -Query $slowQueries[$i] -TrialIdx ($i + 1)
}

# Reset back to normal
Set-NetProfile "normal"

$results | Export-Csv -Path "$OutDir\summary.csv" -NoTypeInformation -Encoding UTF8
$results | ConvertTo-Json -Depth 4 | Set-Content -Path "$OutDir\summary.json" -Encoding UTF8
Write-Output ""
Write-Output "=== BASELINE EMULATOR SUMMARY v2 (c29939f) ==="
$results | Select-Object Profile, Trial, Query, ResolvedTitle, Provider, FromCache, ResolveMs, TtfaMs, Rebuffers12s, CronetFallbacks | Format-Table -AutoSize
