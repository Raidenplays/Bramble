<# : Bramble for the Titan Pocket. Double-click this file. It is a batch file and a PowerShell script in one.
@echo off
title Bramble installer
set "BRAMBLE_SELF=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$t=[IO.File]::ReadAllText($env:BRAMBLE_SELF); & ([scriptblock]::Create($t.Substring(0,$t.IndexOf('<'+'#FILES'))))"
echo.
pause
exit /b
#>

$version = '@VERSION@'
$pkg  = 'ca.itsraiden.bramble'
$work = Join-Path $env:LOCALAPPDATA 'BrambleInstaller'
$log  = Join-Path $work 'last-run.txt'

function Log($t) { [IO.File]::AppendAllText($log, "$(Get-Date -Format 'HH:mm:ss') $t`r`n") }
function Say($text, $color = 'Gray') { Write-Host "  $text" -ForegroundColor $color; Log $text }
function Head($text) { Write-Host ''; Say $text 'White' }
function Stop-Here($text) { Write-Host ''; Say $text 'Red'; Say "Details: $log" }

# The recovery zips travel inside this file.
function Expand-Files {
    $text = [IO.File]::ReadAllText($env:BRAMBLE_SELF)
    foreach ($m in [regex]::Matches($text, '(?s)\r?\nFILE (\S+) ([0-9A-F]{64})\r?\n(.+?)\r?\nEND')) {
        $path = Join-Path $work $m.Groups[1].Value
        [IO.File]::WriteAllBytes($path, [Convert]::FromBase64String(($m.Groups[3].Value -replace '\s', '')))
        if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $m.Groups[2].Value) { return $false }
    }
    return ((Test-Path -LiteralPath (Join-Path $work 'install.zip')) -and (Test-Path -LiteralPath (Join-Path $work 'remove.zip')))
}

function Find-Adb {
    $c = Get-Command adb.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($c) { return $c.Path }
    foreach ($d in @((Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Links'), (Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages'), (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools'))) {
        if (Test-Path -LiteralPath $d) {
            $f = Get-ChildItem -LiteralPath $d -Recurse -Filter adb.exe -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($f) { return $f.FullName }
        }
    }
    return $null
}

# device, recovery, sideload, unauthorized, or empty when nothing is there
function State { return ((& $adb devices 2>$null | Select-String -Pattern "\t(\w+)" | ForEach-Object { $_.Matches[0].Groups[1].Value }) | Select-Object -First 1) }
function Shell($c) { $o = (& $adb shell $c 2>&1 | Out-String).Trim(); Log "> $c`r`n$o"; return $o }
function Wait-State($want, $seconds) {
    $told = $false
    for ($i = 0; $i -lt $seconds; $i += 2) {
        $s = State
        if ($want -contains $s) { return $s }
        if ($s -eq 'unauthorized' -and -not $told) { Say 'Tap Allow on the phone.' 'Yellow'; $told = $true }
        Start-Sleep -Seconds 2
    }
    return $null
}

# LineageOS's recovery for this exact build, from roge-rm's installer. It's the way back if Android won't start.
$recoveryHash = '40A00EC45FC4A2DAB6D607119EB22B2B3E2CFD8C49ACC1A9E6386A4C0037A7CB'
function Find-Recovery {
    $mine = Join-Path $work 'recovery.img'
    $look = @($mine)
    $lin = Join-Path $env:SystemDrive 'titan\lineage'
    if (Test-Path -LiteralPath $lin) { $look += Get-ChildItem -LiteralPath $lin -Recurse -File -Filter recovery.img -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName } }
    foreach ($f in $look) {
        if ((Test-Path -LiteralPath $f) -and (Get-FileHash -LiteralPath $f -Algorithm SHA256).Hash -eq $recoveryHash) {
            if ($f -ne $mine) { Copy-Item -LiteralPath $f -Destination $mine -Force }
            return $mine
        }
    }
    return $null
}

# With Android running: check the recovery every time, and put LineageOS's back if something replaced it.
function Repair-Recovery {
    $node = '/dev/block/by-name/recovery'
    if ((Shell "sha256sum $node") -match $recoveryHash) { Say 'Recovery: LineageOS. Good.' 'Green'; return }
    $img = Find-Recovery
    if (-not $img) { Say 'Recovery is not LineageOS, and I could not find its recovery.img in C:\titan\lineage to put back.' 'Yellow'; return }
    Say 'Recovery had been replaced. Putting LineageOS recovery back...'
    & $adb push $img /data/local/tmp/recovery.img 2>&1 | ForEach-Object { Log "$_" }
    if ((Shell 'sha256sum /data/local/tmp/recovery.img') -notmatch $recoveryHash) { Say 'It did not reach the phone whole, so nothing was written.' 'Red'; return }
    $null = Shell "dd if=/data/local/tmp/recovery.img of=$node bs=1048576; sync; rm -f /data/local/tmp/recovery.img"
    if ((Shell "sha256sum $node") -match $recoveryHash) { Say 'Recovery: LineageOS is back.' 'Green' } else { Say 'Recovery did not write correctly. Android is fine. Tell Claude.' 'Red' }
}

function Get-Root {
    $told = $false
    for ($i = 0; $i -lt 100; $i++) {
        & $adb root 2>&1 | ForEach-Object { Log "$_" }
        Start-Sleep -Seconds 3
        $null = Wait-State @('device') 30
        if ((Shell 'id -u') -eq '0') { return $true }
        if (-not $told) { Say 'Turn on Rooted debugging: Settings > System > Developer options. I will carry on once it is on.' 'Yellow'; $told = $true }
    }
    return $false
}

# Runs a zip's own script while Android is up. No recovery screen, no signature question.
function Invoke-Live($zip, $want) {
    & $adb push $zip /data/local/tmp/bramble.zip 2>&1 | ForEach-Object { Log "$_" }
    $ub = 'META-INF/com/google/android/update-binary'
    $o = Shell "cd /data/local/tmp && rm -rf bramble-run && mkdir bramble-run && unzip -o -q bramble.zip $ub -d bramble-run && sh bramble-run/$ub live 1 /data/local/tmp/bramble.zip; rm -rf bramble-run bramble.zip"
    foreach ($l in ($o -split "`r?`n")) { if ($l.Trim()) { Write-Host "    $l" } }
    return ($o -match [regex]::Escape($want))
}
function Restart-Phone { Say 'Restarting the phone...'; & $adb reboot 2>&1 | Out-Null; Start-Sleep -Seconds 12 }

# For a phone that won't start: LineageOS recovery from fastboot, straight into it.
function Open-Recovery {
    if ((State) -eq 'sideload') { return $true }
    $fb = Join-Path (Split-Path -Parent $adb) 'fastboot.exe'
    if (-not (Test-Path -LiteralPath $fb)) { $fb = 'fastboot.exe' }
    $img = Find-Recovery
    if (-not $img) { Say 'I need recovery.img from the LineageOS installer, in C:\titan\lineage.' 'Red'; return $false }
    Say 'On the phone: unplug it, hold Power 10 seconds, then hold Power + Volume up and pick Fastboot.' 'Yellow'
    Say 'Press Power if the warning screen shows, then plug it in.' 'Yellow'
    for ($i = 0; $i -lt 150; $i++) {
        if ((& $fb devices 2>$null | Out-String) -match '\sfastboot') {
            & $fb flash recovery $img 2>&1 | ForEach-Object { Log "$_" }
            if ($LASTEXITCODE -ne 0) { Say 'The recovery would not flash.' 'Red'; return $false }
            Say 'PRESS POWER at the warning screen.' 'Yellow'
            & $fb reboot recovery 2>&1 | Out-Null
            Say 'In recovery, pick Apply update, then Apply from ADB. Do it soon: this recovery restarts after 4 minutes.' 'Yellow'
            return $true
        }
        Start-Sleep -Seconds 2
    }
    Say 'The phone did not show up in fastboot.' 'Red'; return $false
}

# Sends a zip to the recovery. Works from Android, or from recovery if Android won't start.
function Send-Zip($zip) {
    if (-not (Open-Recovery)) { return $false }
    Say 'Waiting for recovery. If it shows a menu, pick Apply update, then Apply from ADB.'
    if (-not (Wait-State @('sideload') 420)) { Say 'Recovery did not answer. If the phone is in recovery, give it the "Android ADB Interface" driver in Device Manager and run this again.' 'Red'; return $false }
    Start-Sleep -Seconds 2
    Say 'Sending. When the phone says the signature could not be verified, choose Yes.' 'Yellow'
    & $adb sideload $zip 2>&1 | ForEach-Object { Log "$_" }
    return $true
}

function Wait-Boot {
    Say 'Waiting for Android. If recovery shows a menu, pick Reboot system now.'
    for ($i = 0; $i -lt 480; $i += 4) {
        if ((State) -eq 'device' -and (& $adb shell getprop sys.boot_completed 2>$null | Out-String).Trim() -eq '1') { return $true }
        Start-Sleep -Seconds 4
    }
    return $false
}

function Install-Bramble {
    Head 'Checking the phone'
    Say 'It should be on, unlocked and plugged in, with USB debugging on.'
    if (-not (Wait-State @('device') 180)) { Stop-Here 'The phone did not show up. Check the cable and USB debugging.'; return }
    $device = "$(Shell 'getprop ro.product.device') $(Shell 'getprop ro.product.name') $(Shell 'getprop ro.build.product')"
    $los = Shell 'getprop ro.lineage.version'
    if (-not $los) { Stop-Here 'This phone is not running LineageOS yet. Install that first with titan-lineage.bat.'; return }
    if ($device -notmatch 'titan_pocket') { Stop-Here "This is for the Titan Pocket. The phone says: $device"; return }
    if ((Shell 'getprop ro.build.version.sdk') -ne '36') { Stop-Here 'This version of Bramble is for Android 16.'; return }
    if ((Shell 'dumpsys battery') -match '\blevel:\s*(\d+)') { if ([int]$Matches[1] -lt 30) { Stop-Here "The battery is at $($Matches[1])%. Charge it to at least 30%."; return } }
    Say "Titan Pocket, LineageOS $los" 'Green'

    Head "Installing Bramble $version into the system"
    Say 'Your apps and files are kept. Leave the phone on and plugged in.'
    if (-not (Get-Root)) { Stop-Here 'Rooted debugging is still off.'; return }
    Repair-Recovery
    if (-not (Invoke-Live (Join-Path $work 'install.zip') 'Bramble is installed.')) { Stop-Here 'It did not install. The reason is above.'; return }
    Restart-Phone

    Head 'Starting up'
    if (-not (Wait-Boot)) {
        Stop-Here 'Android did not start within 8 minutes.'
        Say 'Run this again and choose 2. It takes Bramble out from recovery, without losing your files.' 'Yellow'
        return
    }
    Say 'Android is up. Unlock the phone.'
    $null = Read-Host '  Press Enter once it is unlocked'
    $where = Shell "pm path $pkg"
    $info  = Shell "dumpsys package $pkg"
    if ($info -notmatch 'MANAGE_ACTIVITY_TASKS: granted=true') {
        Stop-Here 'Bramble did not get its system access, so the install did not take.'
        Log $info
        Say 'Tell Claude, and keep the details file.' 'Yellow'
        return
    }

    Head 'Setting it up'
    $null = Shell "cmd notification allow_listener $pkg/$pkg.NotifService"
    $null = Shell "cmd role add-role-holder --user 0 android.app.role.HOME $pkg"
    $null = Shell "pm grant $pkg android.permission.BLUETOOTH_CONNECT"
    $null = Shell "pm grant $pkg android.permission.ACCESS_COARSE_LOCATION"
    $null = Shell "pm grant $pkg android.permission.ACCESS_FINE_LOCATION"
    $null = Shell "pm grant $pkg android.permission.READ_CONTACTS"
    $null = Shell "pm grant $pkg android.permission.CALL_PHONE"
    $null = Shell "cmd notification allow_dnd $pkg"
    $null = Shell "appops set $pkg RECEIVE_SENSITIVE_NOTIFICATIONS allow"
    $null = Shell "appops set $pkg WRITE_SETTINGS allow"
    $null = Shell 'input keyevent KEYCODE_HOME'
    Start-Sleep -Seconds 4
    Log (Shell 'logcat -d -t 300 -v brief BramblePowers:V Switcher:V Edges:V LauncherProxyService:V AndroidRuntime:E *:S')
    $bound = Shell "dumpsys activity services $pkg/.SwitcherService"
    if ($bound -match 'SwitcherService') { Say 'Bramble is now the launcher, the app switcher and the shade.' 'Green' }
    else { Say 'Installed, but Android has not connected to it yet. Restart the phone once.' 'Yellow' }
    Write-Host ''
    Say 'Try these:' 'White'
    Say '  App switch key: Active Frames. Press it again for the last app.'
    Say '  Pull down from the top, in any app: quick settings.'
    Say '  Lock it and wake it: the new lock screen. Swipe up to unlock.'
    Say '  In an app, swipe up from the bottom edge and across to the right: the Hub.'
    Say '  In an app, swipe straight up from the bottom edge: Active Frames.'
}

function Remove-Bramble {
    Head 'Taking Bramble out'
    Say 'Your other apps and files are kept.'
    $live = $false
    if ((State) -eq 'device') { if (Get-Root) { Repair-Recovery; $live = Invoke-Live (Join-Path $work 'remove.zip') 'Done.' } }
    if ($live) { Restart-Phone }
    else {
        Say 'Android is not available, so this goes through recovery.'
        if (-not (Send-Zip (Join-Path $work 'remove.zip'))) { return }
    }
    Head 'Starting up'
    if (-not (Wait-Boot)) { Stop-Here 'Android did not start within 8 minutes. Send Claude a photo of the phone.'; return }
    $null = Shell "pm uninstall $pkg"
    Say 'Done. Android has its own launcher, app switcher and shade back.' 'Green'
}

New-Item -ItemType Directory -Force -Path $work | Out-Null
[IO.File]::WriteAllText($log, "Bramble $version`r`n")
Write-Host ''
Write-Host "  BRAMBLE $version FOR THE TITAN POCKET" -ForegroundColor Cyan
Write-Host ''
Say '1  Install or update Bramble'
Say '2  Take Bramble out (also works if the phone will not start)'
Say '3  Quit'
Write-Host ''
$pick = (Read-Host '  Choose 1, 2 or 3').Trim()
if ($pick -eq '1' -or $pick -eq '2') {
    $adb = Find-Adb
    if (-not $adb) {
        Say 'Installing the Android tools from Google...'
        & winget install --id Google.PlatformTools -e --source winget
        $adb = Find-Adb
    }
    if (-not $adb) { Stop-Here 'adb is missing. Run: winget install Google.PlatformTools' }
    elseif (-not (Expand-Files)) { Stop-Here 'This installer is damaged. Download it again.' }
    elseif ($pick -eq '1') { Install-Bramble }
    else { Remove-Bramble }
}
