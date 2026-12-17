$version = '@VERSION@'
$pkg  = 'ca.itsraiden.bramble'
$work = Join-Path $env:LOCALAPPDATA 'BrambleInstaller'
$log  = Join-Path $work 'last-rom-run.txt'

#HELPERS

# What each choice writes. The hashes for going back are those of the LineageOS release the phone came from.
$backHash = @{ 'system.img' = 'CD737252A153211725CFB9FC8D8D96475C6C3543A8283E88A12BFB4C93118725'; 'product.img' = 'D01E3732F436263C447936F36B1EC59BD402E8502183F4F66A3DA9091C964A25' }

function Find-Rom {
    $here = Split-Path -Parent $env:BRAMBLE_SELF
    foreach ($d in @($here, (Join-Path $env:USERPROFILE 'Downloads'), (Join-Path $env:SystemDrive 'titan'))) {
        foreach ($n in @('BrambleOS-*titan_pocket*.zip', 'Bramble-ROM-*.zip')) {
            $f = Get-ChildItem -Path (Join-Path $d $n) -File -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if ($f) { return $f.FullName }
        }
    }
    return $null
}

# Unpacks our two images and checks them against the list made with them.
function Open-Rom($zip) {
    $to = Join-Path $work 'rom'
    if (Test-Path -LiteralPath $to) { Remove-Item -LiteralPath $to -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $to | Out-Null
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $z = [IO.Compression.ZipFile]::OpenRead($zip)
    try {
        $need = ($z.Entries | Measure-Object -Property Length -Sum).Sum
        $free = (New-Object IO.DriveInfo ([IO.Path]::GetPathRoot($to))).AvailableFreeSpace
        if ($free -lt $need + 3GB) { Say ("Needs {0:N0} GB free on this drive. There is {1:N0} GB." -f (($need + 3GB) / 1GB), ($free / 1GB)) 'Red'; return $null }
        foreach ($n in @('system.img', 'product.img', 'SHA256SUMS')) {
            $e = $z.GetEntry($n)
            if (-not $e) { Say "$n is missing from the ROM file." 'Red'; return $null }
            [IO.Compression.ZipFileExtensions]::ExtractToFile($e, (Join-Path $to $n), $true)
        }
    } finally { $z.Dispose() }
    $sums = [IO.File]::ReadAllText((Join-Path $to 'SHA256SUMS'))
    foreach ($n in @('system.img', 'product.img')) {
        if ($sums -notmatch ('(?m)^([0-9a-fA-F]{64})\s+\*?' + [regex]::Escape($n) + '\s*$')) { Say "No checksum for $n." 'Red'; return $null }
        $want = $Matches[1]
        if ((Get-FileHash -LiteralPath (Join-Path $to $n) -Algorithm SHA256).Hash -ne $want) { Say "$n is damaged. Download the ROM again." 'Red'; return $null }
    }
    # BrambleOS 1.1 and later have their own recovery. If the phone already has the one this ROM comes with, that's fine too.
    $script:ourRecovery = if ($sums -match '(?m)^([0-9a-fA-F]{64})\s+\*?recovery\.img\s*$') { $Matches[1] } else { $null }
    return $to
}

# LineageOS's recovery or ours: both can write the images. Anything else gets LineageOS's put back first.
function Good-Recovery {
    $now = Shell 'sha256sum /dev/block/by-name/recovery'
    if ($ourRecovery -and $now -match $ourRecovery) { Say 'Recovery: Bramble. Good.' 'Green'; return $true }
    # Bramble would see LineageOS's as a swap and undo it at the next start, so ask it to wait until the new system is on.
    $null = Shell 'setprop persist.bramble.keep_recovery 0'
    Repair-Recovery
    return [bool]((Shell 'sha256sum /dev/block/by-name/recovery') -match $recoveryHash)
}

# The release's own system and product, from the LineageOS installer folder.
function Find-Back {
    $lin = Join-Path $env:SystemDrive 'titan\lineage'
    if (-not (Test-Path -LiteralPath $lin)) { return $null }
    foreach ($s in Get-ChildItem -LiteralPath $lin -Recurse -File -Filter system.img -ErrorAction SilentlyContinue) {
        $p = Join-Path $s.DirectoryName 'product.img'
        if (-not (Test-Path -LiteralPath $p)) { continue }
        if ((Get-FileHash -LiteralPath $s.FullName -Algorithm SHA256).Hash -eq $backHash['system.img'] -and
            (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash -eq $backHash['product.img']) { return $s.DirectoryName }
    }
    return $null
}

function Fast { $o = (& $fb -s $script:serial @args 2>&1 | Out-String).Trim(); Log "fastboot $args`r`n$o"; $script:fastOk = ($LASTEXITCODE -eq 0); return $o }

# Fastboot that runs inside recovery. The bootloader's own fastboot can't write these two.
function Wait-Fastbootd($seconds) {
    for ($i = 0; $i -lt $seconds; $i += 2) {
        if ((& $fb devices 2>$null | Out-String) -match ('(?m)^' + [regex]::Escape($script:serial) + '\s')) {
            if ((Fast getvar is-userspace) -match 'is-userspace:\s*yes') { return $true }
        }
        Start-Sleep -Seconds 2
    }
    return $false
}

# This recovery restarts itself after 4 minutes, so each image gets a fresh start, and one more try if it is cut off.
function Write-Image($name, $file) {
    for ($try = 1; $try -le 3; $try++) {
        if (-not (Wait-Fastbootd 240)) { Say 'The phone did not come back to fastboot.' 'Red'; return $false }
        if ((Fast getvar "is-logical:$name") -notmatch "is-logical:${name}:\s*yes") { Say "The phone does not list $name the way it should. Nothing more was written." 'Red'; return $false }
        Say "Writing $name. Do not unplug it."
        # Empty both first, the way the LineageOS installer does, so a bigger system has room.
        if ($name -eq 'system') { $null = Fast resize-logical-partition product 0 }
        $null = Fast resize-logical-partition $name 0
        $null = Fast flash $name $file
        if ($fastOk) { Say "$name is written." 'Green'; return $true }
        Say "That was cut off (try $try of 3)." 'Yellow'
        Start-Sleep -Seconds 5
    }
    return $false
}

function Write-Rom($dir, $title, $ours) {
    Head 'Checking the phone'
    $s = State
    if ($s -eq 'unauthorized' -or $s -eq 'offline') { $s = Wait-State @('device') 120 }
    if ($s -eq 'device') {
        $device = "$(Shell 'getprop ro.product.device') $(Shell 'getprop ro.product.name') $(Shell 'getprop ro.build.product')"
        if ($device -notmatch 'titan_pocket') { Stop-Here "This is for the Titan Pocket. The phone says: $device"; return }
        if (-not (Shell 'getprop ro.lineage.version')) { Stop-Here 'This phone is not running LineageOS yet. Install that first with titan-lineage.bat.'; return }
        if ((Shell 'dumpsys battery') -match '\blevel:\s*(\d+)') { if ([int]$Matches[1] -lt 50) { Stop-Here "The battery is at $($Matches[1])%. Charge it to at least 50%."; return } }
        $script:serial = (& $adb get-serialno 2>$null | Out-String).Trim()
        Say 'Titan Pocket' 'Green'
    } else {
        Say 'Android is not answering. If an earlier run stopped part way, put the phone in recovery: Advanced, Enter fastboot.' 'Yellow'
        $script:serial = $null
        for ($i = 0; $i -lt 180 -and -not $script:serial; $i += 2) {
            $found = @(& $fb devices 2>$null | Select-String -Pattern '^(\S+)\s+fastboot' | ForEach-Object { $_.Matches[0].Groups[1].Value })
            if ($found.Count -gt 1) { Stop-Here 'More than one phone is plugged in. Leave only the Titan.'; return }
            if ($found.Count -eq 1) { $script:serial = $found[0] } else { Start-Sleep -Seconds 2 }
        }
        if (-not $script:serial) { Stop-Here 'The phone did not show up.'; return }
        if (-not (Wait-Fastbootd 10)) { Stop-Here 'The phone is in the bootloader, not in recovery''s fastboot. Pick Advanced, Enter fastboot in recovery.'; return }
        if ((Read-Host '  I cannot check the model from here. Type TITAN if this is the Titan Pocket') -cne 'TITAN') { Say 'Stopped. Nothing was changed.'; return }
    }

    Write-Host ''
    Say "THIS ERASES THE PHONE and puts $title on it." 'Red'
    Say 'Apps, photos, messages and accounts on it are gone for good. Copy off anything you want first.' 'Yellow'
    Say 'The SD card, the modem and the phone''s own numbers are not touched.'
    if ((Read-Host '  Type ERASE to go on') -cne 'ERASE') { Say 'Stopped. Nothing was changed.'; return }

    if ($s -eq 'device') {
        if (-not (Get-Root)) { Stop-Here 'Rooted debugging is still off. Nothing was changed.'; return }
        if (-not (Good-Recovery)) { Stop-Here 'I will not go on without a good recovery. Nothing was changed.'; return }
        Head "Writing $title"
        Say 'PRESS POWER each time the phone shows its warning screen.' 'Yellow'
        & $adb reboot fastboot 2>&1 | Out-Null
    } else { Head "Writing $title" }

    foreach ($n in @('system', 'product')) {
        if (-not (Write-Image $n (Join-Path $dir "$n.img"))) {
            Stop-Here "$n was not written, so Android will not start yet."
            Say 'Nothing is broken for good. In recovery pick Advanced, Enter fastboot, then run this again.' 'Yellow'
            return
        }
        if ($n -eq 'system') { Say 'Restarting. PRESS POWER at the warning screen.' 'Yellow'; $null = Fast reboot fastboot; Start-Sleep -Seconds 8 }
    }
    $null = Fast reboot recovery

    Head 'Erasing the old data'
    Say 'PRESS POWER at the warning screen. Then, in recovery on the phone:' 'Yellow'
    Say '  1. Factory reset' 'White'
    Say '  2. Format data/factory reset, then Format data' 'White'
    Say '  3. Go back, then Reboot system now' 'White'
    Say 'It will not start properly without this step.'
    $null = Read-Host '  Press Enter once you have picked Reboot system now'

    Head 'Starting up'
    Say 'The first start takes several minutes. Tap Allow if the phone asks about this computer.'
    if (-not (Wait-Boot)) { Stop-Here 'Android did not answer within 8 minutes.'; Say 'If it is on and working, turn on USB debugging and you are done. If not, run this again and choose 2 to go back.' 'Yellow'; return }
    if (-not $ours) { Say "$title is back on the phone." 'Green'; return }
    $info = Shell "dumpsys package $pkg"
    if ($info -notmatch 'MANAGE_ACTIVITY_TASKS: granted=true') { Log $info; Stop-Here 'It started, but Bramble does not have its system access. Tell Claude, and keep the details file.'; return }
    $null = Shell "cmd role add-role-holder --user 0 android.app.role.HOME $pkg"
    $null = Shell "cmd notification allow_listener $pkg/$pkg.NotifService"
    $null = Shell "cmd notification allow_dnd $pkg"
    Say 'BrambleOS is on the phone.' 'Green'
}

New-Item -ItemType Directory -Force -Path $work | Out-Null
[IO.File]::WriteAllText($log, "BrambleOS installer $version`r`n")
Write-Host ''
Write-Host '  BRAMBLEOS FOR THE TITAN POCKET' -ForegroundColor Cyan
Write-Host ''
Say '1  Install BrambleOS (erases the phone)'
Say '2  Go back to LineageOS (erases the phone)'
Say '3  Quit'
Write-Host ''
$pick = (Read-Host '  Choose 1, 2 or 3').Trim()
if ($pick -eq '1' -or $pick -eq '2') {
    $adb = Find-Adb
    if (-not $adb) { & winget install --id Google.PlatformTools -e --source winget; $adb = Find-Adb }
    if (-not $adb) { Stop-Here 'adb is missing. Run: winget install Google.PlatformTools' }
    else {
        $fb = Join-Path (Split-Path -Parent $adb) 'fastboot.exe'
        if (-not (Test-Path -LiteralPath $fb)) { $fb = 'fastboot.exe' }
        if ($pick -eq '1') {
            $zip = Find-Rom
            if (-not $zip) { Stop-Here 'Put the BrambleOS zip next to this file, or in Downloads.' }
            else { Say "Checking $(Split-Path -Leaf $zip)..."; $dir = Open-Rom $zip; if ($dir) { Write-Rom $dir 'BrambleOS' $true } }
        } else {
            Say 'Looking for the LineageOS files in C:\titan\lineage...'
            $dir = Find-Back
            if (-not $dir) { Stop-Here 'I could not find LineageOS''s system.img and product.img in C:\titan\lineage.' } else { Write-Rom $dir 'LineageOS' $false }
        }
    }
}
