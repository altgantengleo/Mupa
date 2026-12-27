# Emulator network profile & safety helper (PowerShell 5.1)
# ALWAYS targets emulator serial (e.g. emulator-5554), NEVER touches physical devices.
param(
    [ValidateSet("status", "boot", "profile", "wifi", "data", "stop")]
    [string]$Action = "status",
    [string]$AvdName = "Medium_Phone_API_36.0",
    [string]$Serial = "emulator-5554",
    [ValidateSet("full", "lte", "umts", "edge", "slow_cell", "offline")]
    [string]$Profile = "full",
    [ValidateSet("enable", "disable")]
    [string]$State = "enable"
)

$ErrorActionPreference = 'Continue'
$adb = "C:\Users\USER\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$emu = "C:\Users\USER\AppData\Local\Android\Sdk\emulator\emulator.exe"

if ($Serial -notmatch "^emulator-\d+$") {
    Write-Error "SAFETY BLOCK: Serial '$Serial' is not an emulator serial (must match emulator-NNNN)."
    exit 2
}

switch ($Action) {
    "status" {
        & $adb devices
        & $adb -s $Serial shell getprop sys.boot_completed 2>$null
        & $adb -s $Serial emu network status 2>$null
    }
    "boot" {
        $existing = (& $adb devices) | Select-String $Serial
        if ($existing) {
            Write-Output "$Serial already present."
        } else {
            Write-Output "Booting AVD $AvdName headless..."
            Start-Process -FilePath $emu -ArgumentList @(
                "-avd", $AvdName,
                "-no-window",
                "-no-audio",
                "-no-boot-anim",
                "-gpu", "swiftshader_indirect",
                "-memory", "2048"
            ) -WindowStyle Hidden
        }
        $deadline = (Get-Date).AddSeconds(120)
        while ((Get-Date) -lt $deadline) {
            $rawBoot = & $adb -s $Serial shell getprop sys.boot_completed 2>$null
            $boot = ("$rawBoot").Trim()
            if ($boot -eq "1") {
                Write-Output "Emulator $Serial booted cleanly (sys.boot_completed=1)."
                exit 0
            }
            Start-Sleep -Seconds 3
        }
        Write-Error "Timed out waiting for $Serial to boot."
        exit 1
    }
    "profile" {
        switch ($Profile) {
            "full" {
                & $adb -s $Serial shell svc wifi enable
                & $adb -s $Serial shell svc data enable
                & $adb -s $Serial emu network speed full
                & $adb -s $Serial emu network delay none
            }
            "lte" {
                & $adb -s $Serial shell svc wifi disable
                & $adb -s $Serial shell svc data enable
                & $adb -s $Serial emu network speed lte
                & $adb -s $Serial emu network delay 35:65
            }
            "umts" {
                & $adb -s $Serial shell svc wifi disable
                & $adb -s $Serial shell svc data enable
                & $adb -s $Serial emu network speed umts
                & $adb -s $Serial emu network delay 100:200
            }
            "slow_cell" {
                & $adb -s $Serial shell svc wifi disable
                & $adb -s $Serial shell svc data enable
                & $adb -s $Serial emu network speed 500:500
                & $adb -s $Serial emu network delay 120:250
            }
            "edge" {
                & $adb -s $Serial shell svc wifi disable
                & $adb -s $Serial shell svc data enable
                & $adb -s $Serial emu network speed edge
                & $adb -s $Serial emu network delay 200:400
            }
            "offline" {
                & $adb -s $Serial shell svc wifi disable
                & $adb -s $Serial shell svc data disable
            }
        }
        & $adb -s $Serial emu network status
    }
    "wifi" {
        & $adb -s $Serial shell svc wifi $State
    }
    "data" {
        & $adb -s $Serial shell svc data $State
    }
    "stop" {
        & $adb -s $Serial emu kill
    }
}
