# Headless ADB A/B Matrix & Before-vs-After Runner for Mupa V8.2 (PowerShell 5.1)
# Uses com.xeno.mupa.debug.MupaNetBenchReceiver (zero fragile UI taps!).
# ALWAYS targets emulator-NNNN only — NEVER touches physical devices!
param(
    [string]$Serial = "emulator-5554",
    [string]$OutDir = "D:\MUPA\scripts\net-bench\results_v82_ab",
    [int]$Reps = 3,
    [int]$ObserveSeconds = 8,
    [string[]]$SlowAbVariants = @(
        "M0_v82_default",
        "M1_cronet_on",
        "M2_dns_cache_on",
        "M3_dual_net_on",
        "M4_chunking_off",
        "M5_buf_450",
        "M5_buf_1000",
        "M5_buf_1500"
    ),
    [switch]$RunNormalM0 = $true,
    [switch]$RunWarmVerifiedIdCheck = $true
)

$ErrorActionPreference = 'Continue'
$adb = "C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$receiver = "com.xeno.mupa.debug/com.xeno.mupa.debug.MupaNetBenchReceiver"
$parser = "D:\MUPA\scripts\net-bench\parse_bench_log.ps1"

if ($Serial -notmatch "^emulator-\d+$") {
    Write-Error "SAFETY BLOCK: Serial '$Serial' must match emulator-NNNN."
    exit 2
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# 3-category representative corpus (YouTube direct, Deezer dz_, iTunes it_)
$corpus = @(
    @{ Id = "gset79KMmt0";   Title = "Snowman";              Artist = "Sia";        Dur = 165000; Cat = "yt" },
    @{ Id = "dz_114811546";  Title = "Hymn for the Weekend"; Artist = "Coldplay";   Dur = 258000; Cat = "dz" },
    @{ Id = "it_1440857781"; Title = "Blinding Lights";      Artist = "The Weeknd"; Dur = 200000; Cat = "it" }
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
    if ($Variant -eq "M1_cronet_on") {
        # Give async GMS Cronet engine initialization time to attach before trials start
        Start-Sleep -Seconds 3
        & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_SET_AB | Out-Null
    } elseif ($Variant -eq "M3_dual_net_on") {
        # Give Cellular NetworkCallback time to validate before trials start
        Start-Sleep -Seconds 2
        & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_SET_AB | Out-Null
    } else {
        Start-Sleep -Milliseconds 600
    }
}

function Invoke-CorpusTrial {
    param([hashtable]$Track, [bool]$ClearCache = $true, [bool]$KeepVerifiedId = $false)
    $clearStr = if ($ClearCache) { "true" } else { "false" }
    $keepStr = if ($KeepVerifiedId) { "true" } else { "false" }
    & $adb -s $Serial shell am broadcast -n $receiver -a com.xeno.mupa.debug.BENCH_PLAY_CORPUS `
        --es track_id "$($Track.Id)" `
        --es title "$($Track.Title)" `
        --es artist "$($Track.Artist)" `
        --el duration_ms $Track.Dur `
        --ez clear_cache $clearStr `
        --ez keep_verified_id $keepStr | Out-Null

    $deadline = [System.DateTime]::UtcNow.AddSeconds(22)
    $started = $false
    while ([System.DateTime]::UtcNow -lt $deadline) {
        $recent = (& $adb -s $Serial logcat -d -t 50 -s MupaNetBench:I) -join "`n"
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

function Run-VariantSweep {
    param([string]$Profile, [string]$Variant, [bool]$KeepVerifiedId = $false, [string]$LabelOverride = "")
    $runName = if ($LabelOverride) { $LabelOverride } else { "${Profile}_${Variant}" }
    Write-Host "=========================================================="
    Write-Host ">>> RUN=$runName (profile=$Profile, variant=$Variant, reps=$Reps x $($corpus.Count) tracks, keepVerifiedId=$KeepVerifiedId)"
    & $adb -s $Serial logcat -c | Out-Null
    Apply-AbVariant $Variant

    for ($r = 1; $r -le $Reps; $r++) {
        Write-Host "    Rep $r/$Reps ..."
        foreach ($track in $corpus) {
            Invoke-CorpusTrial -Track $track -ClearCache $true -KeepVerifiedId $KeepVerifiedId
        }
    }

    $logFile = Join-Path $OutDir "${runName}.log"
    $jsonFile = Join-Path $OutDir "${runName}.json"
    $mdFile = Join-Path $OutDir "${runName}.md"
    & $adb -s $Serial logcat -d -v time -s MupaNetBench:I MupaPerf:D MupaCronet:I > $logFile
    & powershell -NoProfile -ExecutionPolicy Bypass -File $parser -LogFile $logFile -OutJson $jsonFile -OutMarkdown $mdFile | Out-Null

    if (Test-Path $jsonFile) {
        $j = Get-Content $jsonFile -Raw | ConvertFrom-Json
        $yt = $j.ByCategory | Where-Object { $_.Category -eq 'yt' }
        $dz = $j.ByCategory | Where-Object { $_.Category -eq 'dz' }
        $it = $j.ByCategory | Where-Object { $_.Category -eq 'it' }
        $row = [PSCustomObject]@{
            Run = $runName
            Profile = $Profile
            Variant = $Variant
            OK = "$($j.SuccessSessions)/$($j.TotalSessions)"
            AllTtfaP50 = $j.TtfaP50Ms
            AllTtfaP95 = $j.TtfaP95Ms
            AllResP50 = $j.ResolveP50Ms
            YtTtfaP50 = $yt.TtfaP50Ms
            DzTtfaP50 = $dz.TtfaP50Ms
            ItTtfaP50 = $it.TtfaP50Ms
            Rebuffers = $j.TotalRebuffers
            StallRescues = $j.TotalStallRescues
            WrongSongs = $j.WrongSongs
            AvgHttpYt = $yt.AvgHttpReqs
            AvgHttpDz = $dz.AvgHttpReqs
            AvgHttpIt = $it.AvgHttpReqs
        }
        Write-Host ("    SUMMARY: OK={0} TTFA_p50={1}ms TTFA_p95={2}ms (yt={3} dz={4} it={5}) rebuf={6} wrong={7}" -f $row.OK, $row.AllTtfaP50, $row.AllTtfaP95, $row.YtTtfaP50, $row.DzTtfaP50, $row.ItTtfaP50, $row.Rebuffers, $row.WrongSongs)
        return $row
    }
    return $null
}

# Launch app cleanly
& $adb -s $Serial shell am start -W -n "com.xeno.mupa.debug/com.xeno.mupa.MainActivityDefault" | Out-Null
Start-Sleep -Seconds 3

$matrixSummary = @()

# 1. Normal Wi-Fi M0 baseline
if ($RunNormalM0) {
    Set-EmuProfile "normal"
    $r = Run-VariantSweep -Profile "normal" -Variant "M0_v82_default" -KeepVerifiedId $false
    if ($r) { $matrixSummary += $r }
}

# 2. Slow Cellular (Wi-Fi OFF + UMTS 384kbps + 120:250ms) full Section 7 A/B Matrix
Set-EmuProfile "slow_cell"
foreach ($variant in $SlowAbVariants) {
    $r = Run-VariantSweep -Profile "slow_cell" -Variant $variant -KeepVerifiedId $false
    if ($r) { $matrixSummary += $r }
}

# 3. Bonus: Slow Cellular M0 with warm VerifiedStreamIdStore (Room persisted IDs -> 0 search calls)
if ($RunWarmVerifiedIdCheck) {
    $r = Run-VariantSweep -Profile "slow_cell" -Variant "M0_v82_default" -KeepVerifiedId $true -LabelOverride "slow_cell_M0_warm_verified_id"
    if ($r) { $matrixSummary += $r }
}

# Restore clean default network & A/B flags (leaving emulator running for chaos handoff!)
Set-EmuProfile "normal"
Apply-AbVariant "M0_v82_default"

$matrixCsv = Join-Path $OutDir "matrix_summary.csv"
$matrixJson = Join-Path $OutDir "matrix_summary.json"
$matrixSummary | Export-Csv -Path $matrixCsv -NoTypeInformation -Encoding UTF8
$matrixSummary | ConvertTo-Json -Depth 4 | Set-Content -Path $matrixJson -Encoding UTF8
Write-Output ""
Write-Output "=== V8.2 FULL A/B MATRIX SUMMARY ($OutDir) ==="
$matrixSummary | Format-Table -AutoSize
