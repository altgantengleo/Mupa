# Parse MupaNetBench & MupaPerf logcat output into p50/p95 + rebuffer + HTTP request + wrong-song summary
param(
    [Parameter(Mandatory = $true)]
    [string]$LogFile,
    [string]$OutJson = "",
    [string]$OutMarkdown = ""
)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path $LogFile)) {
    Write-Error "Log file not found: $LogFile"
    exit 1
}

function Get-Percentile {
    param([double[]]$Values, [double]$Pct)
    if (-not $Values -or $Values.Count -eq 0) { return $null }
    $sorted = @($Values | Sort-Object)
    if ($sorted.Count -eq 1) { return [math]::Round($sorted[0], 1) }
    $rank = ($Pct / 100.0) * ($sorted.Count - 1)
    $lo = [int][math]::Floor($rank)
    $hi = [int][math]::Ceiling($rank)
    if ($lo -eq $hi) { return [math]::Round($sorted[$lo], 1) }
    $frac = $rank - $lo
    return [math]::Round($sorted[$lo] + ($sorted[$hi] - $sorted[$lo]) * $frac, 1)
}

function Parse-Kv {
    param([string]$Text)
    $map = @{}
    $matches = [regex]::Matches($Text, '(\w+)=("([^"]*)"|(\S+))')
    foreach ($m in $matches) {
        $k = $m.Groups[1].Value
        $v = if ($m.Groups[3].Success) { $m.Groups[3].Value } else { $m.Groups[4].Value }
        $map[$k] = $v
    }
    return $map
}

$lines = Get-Content $LogFile
$mupaPerfSamples = @()
$sessions = @()
$currentSession = $null
$cronetFallbacks = 0
$stallRescues = 0
$abConfigs = @()
$diagResults = @()

foreach ($line in $lines) {
    if ($line -match 'MupaPerf\[([^\]]+)\]\s+(.*)$') {
        $kind = $Matches[1]
        $kv = Parse-Kv $Matches[2]
        $msVal = if ($kv['ms']) { [double]$kv['ms'] } else { 0.0 }
        $mupaPerfSamples += [PSCustomObject]@{
            Kind = $kind
            Provider = $kv['provider']
            Label = $kv['label']
            Ms = $msVal
            Cache = ($kv['cache'] -eq 'true')
        }
        if ($kind -eq 'time_to_audio' -and $currentSession -and $currentSession.ResolveMs -eq $null) {
            $currentSession.ResolveMs = $msVal
            $currentSession.Provider = $kv['provider']
            $currentSession.FromCache = ($kv['cache'] -eq 'true')
        }
    }
    if ($line -match 'MupaCronet.*fallback OkHttp') {
        $cronetFallbacks++
    }
    if ($line -match 'MupaNetBench.*?(EVENT=.*)$') {
        $kv = Parse-Kv $Matches[1]
        $ev = $kv['EVENT']
        switch ($ev) {
            "AB_CONFIG" {
                $abConfigs += $kv
            }
            "DIAG_RESULT" {
                $diagResults += $kv['summary']
            }
            "TAP_PLAY" {
                if ($currentSession) { $sessions += $currentSession }
                $currentSession = [PSCustomObject]@{
                    TrackId = $kv['trackId']
                    Category = $kv['cat']
                    Title = $kv['title']
                    Artist = $kv['artist']
                    TapMs = if ($kv['tMs']) { [double]$kv['tMs'] } else { 0.0 }
                    ResolveMs = $null
                    FirstAudioMs = $null
                    Provider = $null
                    FromCache = $false
                    RebufferCount = 0
                    HttpApiReqs = 0
                    HttpCdnReqs = 0
                    ResolveReqCount = 0
                    ResolvedVideoId = $null
                    MatchResult = $null
                    WrongSong = $false
                    PlayerError = $null
                    HadFirstReady = $false
                }
            }
            "RESOLVE_DONE" {
                if ($currentSession -and ($kv['trackId'] -eq $currentSession.TrackId -or -not $kv['trackId'])) {
                    if ($kv['resolveMs']) { $currentSession.ResolveMs = [double]$kv['resolveMs'] }
                    if ($kv['provider']) { $currentSession.Provider = $kv['provider'] }
                    if ($kv['cache']) { $currentSession.FromCache = ($kv['cache'] -eq 'true') }
                    if ($kv['reqs']) { $currentSession.ResolveReqCount += [int]$kv['reqs'] }
                }
            }
            "RESOLVE_MATCH" {
                if ($currentSession -and ($kv['trackId'] -eq $currentSession.TrackId -or -not $kv['trackId'])) {
                    if ($kv['videoId']) { $currentSession.ResolvedVideoId = $kv['videoId'] }
                    if ($kv['reqCount']) { $currentSession.ResolveReqCount = [int]$kv['reqCount'] }
                    if ($kv['matchResult']) { $currentSession.MatchResult = $kv['matchResult'] }
                    if ($kv['wrongSong'] -eq 'true' -or $kv['matchResult'] -match 'mismatch|wrong') {
                        $currentSession.WrongSong = $true
                    }
                }
            }
            "HTTP_CALL" {
                if ($currentSession) {
                    if ($kv['role'] -eq 'stream' -or ($kv['host'] -and $kv['host'] -match 'googlevideo|saavncdn|dzcdn|scdn')) {
                        $currentSession.HttpCdnReqs++
                    } else {
                        $currentSession.HttpApiReqs++
                    }
                }
            }
            "CHUNK_OPEN" {
                if ($currentSession) { $currentSession.HttpCdnReqs++ }
            }
            "FIRST_AUDIO" {
                if ($currentSession -and ($kv['trackId'] -eq $currentSession.TrackId -or -not $kv['trackId'])) {
                    $currentSession.HadFirstReady = $true
                    if ($kv['ttfaMs']) {
                        $currentSession.FirstAudioMs = [double]$kv['ttfaMs']
                    } elseif ($kv['tMs'] -and $currentSession.TapMs -gt 0) {
                        $currentSession.FirstAudioMs = [math]::Max(0.0, ([double]$kv['tMs']) - $currentSession.TapMs)
                    }
                }
            }
            "REBUFFER" {
                # MupaNetBenchReceiver emits REBUFFER with count=<n>; MupaPlaybackService also emits REBUFFER without count=.
                # Count only receiver's authoritative session-scoped count= events to avoid 2x double-counting.
                if ($currentSession -and $kv['count'] -and ($kv['trackId'] -eq $currentSession.TrackId -or -not $kv['trackId'])) {
                    $currentSession.RebufferCount++
                }
            }
            "PLAYER_STATE" {
                if ($currentSession -and $kv['trackId'] -eq $currentSession.TrackId) {
                    $st = $kv['state']
                    $t = if ($kv['tMs']) { [double]$kv['tMs'] } else { 0.0 }
                    if ($st -eq 'READY' -and $kv['playWhenReady'] -ne 'false' -and -not $currentSession.HadFirstReady) {
                        $currentSession.HadFirstReady = $true
                        if ($currentSession.FirstAudioMs -eq $null -and $t -gt 0 -and $currentSession.TapMs -gt 0) {
                            $currentSession.FirstAudioMs = [math]::Max(0.0, $t - $currentSession.TapMs)
                        }
                    }
                }
            }
            "PLAYER_ERROR" {
                if ($currentSession -and ($kv['trackId'] -eq $currentSession.TrackId -or -not $kv['trackId'])) {
                    $currentSession.PlayerError = "$($kv['errorCode']): $($kv['msg'])"
                }
            }
            "STALL_RESCUE" {
                $stallRescues++
            }
        }
    }
}
if ($currentSession) { $sessions += $currentSession }

$ttaSamples = @($mupaPerfSamples | Where-Object { $_.Kind -eq 'time_to_audio' -and -not $_.Cache })
$ttaVals = @($ttaSamples | ForEach-Object { $_.Ms })
$ttfaVals = @($sessions | Where-Object { $_.FirstAudioMs -ne $null } | ForEach-Object { $_.FirstAudioMs })
$resVals = @($sessions | Where-Object { $_.ResolveMs -ne $null } | ForEach-Object { $_.ResolveMs })

$byCat = @()
foreach ($cat in @("yt", "dz", "it")) {
    $catSess = @($sessions | Where-Object { $_.Category -eq $cat })
    $catTtfa = @($catSess | Where-Object { $_.FirstAudioMs -ne $null } | ForEach-Object { $_.FirstAudioMs })
    $catRes = @($catSess | Where-Object { $_.ResolveMs -ne $null } | ForEach-Object { $_.ResolveMs })
    $catRebuf = if ($catSess.Count -gt 0) { ($catSess | Measure-Object -Property RebufferCount -Sum).Sum } else { 0 }
    $catHttp = if ($catSess.Count -gt 0) {
        $tot = ($catSess | ForEach-Object { [math]::Max($_.HttpApiReqs, $_.ResolveReqCount) + $_.HttpCdnReqs } | Measure-Object -Average).Average
        [math]::Round($tot, 2)
    } else { 0 }
    $byCat += [PSCustomObject]@{
        Category = $cat
        Trials = $catSess.Count
        Successes = $catTtfa.Count
        ResolveP50Ms = Get-Percentile $catRes 50
        ResolveP95Ms = Get-Percentile $catRes 95
        TtfaP50Ms = Get-Percentile $catTtfa 50
        TtfaP95Ms = Get-Percentile $catTtfa 95
        Rebuffers = $catRebuf
        AvgHttpReqs = $catHttp
        WrongSongs = (@($catSess | Where-Object { $_.WrongSong })).Count
        Errors = (@($catSess | Where-Object { $_.PlayerError -ne $null })).Count
    }
}

$summary = [PSCustomObject]@{
    LogFile = $LogFile
    TotalSessions = $sessions.Count
    SuccessSessions = $ttfaVals.Count
    ResolveP50Ms = Get-Percentile $resVals 50
    ResolveP95Ms = Get-Percentile $resVals 95
    TtfaP50Ms = Get-Percentile $ttfaVals 50
    TtfaP95Ms = Get-Percentile $ttfaVals 95
    MupaPerfTimeToAudioCount = $ttaVals.Count
    MupaPerfResolveP50Ms = Get-Percentile $ttaVals 50
    MupaPerfResolveP95Ms = Get-Percentile $ttaVals 95
    TotalRebuffers = if ($sessions.Count -gt 0) { ($sessions | Measure-Object -Property RebufferCount -Sum).Sum } else { 0 }
    TotalStallRescues = $stallRescues
    CronetFallbacks = $cronetFallbacks
    WrongSongs = (@($sessions | Where-Object { $_.WrongSong })).Count
    DiagResults = $diagResults
    ByCategory = $byCat
    Sessions = $sessions
}

Write-Output "=== MUPA NET BENCH SUMMARY ==="
$summary | Select-Object LogFile, TotalSessions, SuccessSessions, ResolveP50Ms, ResolveP95Ms, TtfaP50Ms, TtfaP95Ms, TotalRebuffers, TotalStallRescues, CronetFallbacks, WrongSongs | Format-List
$byCat | Format-Table -AutoSize

if ($OutJson) {
    $summary | ConvertTo-Json -Depth 6 | Set-Content -Path $OutJson -Encoding UTF8
    Write-Output "Saved JSON summary to $OutJson"
}

if ($OutMarkdown) {
    $md = @()
    $md += "# Mupa Net Bench Summary"
    $md += ""
    $md += "- **Log:** ``$LogFile``"
    $md += "- **Sessions:** $($summary.SuccessSessions)/$($summary.TotalSessions) succeeded | **TTFA p50/p95:** $($summary.TtfaP50Ms) / $($summary.TtfaP95Ms) ms | **Resolve p50/p95:** $($summary.ResolveP50Ms) / $($summary.ResolveP95Ms) ms"
    $md += "- **Rebuffers:** $($summary.TotalRebuffers) | **Stall rescues:** $($summary.TotalStallRescues) | **Cronet fallbacks:** $($summary.CronetFallbacks) | **Wrong songs:** $($summary.WrongSongs)"
    $md += ""
    $md += "| Category | Trials | OK | Resolve p50 (ms) | Resolve p95 (ms) | TTFA p50 (ms) | TTFA p95 (ms) | Rebuffers | Avg HTTP Reqs | Wrong Songs | Errors |"
    $md += "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|"
    foreach ($c in $byCat) {
        $md += "| $($c.Category) | $($c.Trials) | $($c.Successes) | $($c.ResolveP50Ms) | $($c.ResolveP95Ms) | $($c.TtfaP50Ms) | $($c.TtfaP95Ms) | $($c.Rebuffers) | $($c.AvgHttpReqs) | $($c.WrongSongs) | $($c.Errors) |"
    }
    $md -join "`n" | Set-Content -Path $OutMarkdown -Encoding UTF8
    Write-Output "Saved Markdown summary to $OutMarkdown"
}
