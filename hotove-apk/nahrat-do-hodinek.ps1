# Interaktivni instalator Ciferniku 24 a 24h grafu pocasi pro Samsung Galaxy Watch (Watch6 Classic / Watch8)
$ErrorActionPreference = "Stop"

$adbCmd = Get-Command adb -ErrorAction SilentlyContinue
if ($adbCmd) {
    $adb = $adbCmd.Source
} else {
    $adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
}
if (-not (Test-Path $adb)) {
    throw "Nenalezen nastroj adb. Nainstalujte Android SDK Platform-Tools a pridejte je do PATH."
}

$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$apkProvider = Join-Path $dir "1-pocasi-graf.apk"
$apkWatchface = Join-Path $dir "2-cifernik-24.apk"

Write-Host ""
Write-Host "==========================================================" -ForegroundColor Green
Write-Host "  Instalace Ciferniku 24 na Samsung Galaxy Watch" -ForegroundColor Green
Write-Host "==========================================================" -ForegroundColor Green
Write-Host ""
Write-Host "Na hodinkach zapnete: Nastaveni -> Moznosti pro vyvojare -> Ladeni ADB -> Bezdratove ladeni"
Write-Host "(Hodinky a PC musi byt na stejne Wi-Fi siti.)"
Write-Host ""

$needPair = Read-Host "Parujete tyto hodinky s timto PC poprve? (a/n)"
if ($needPair -match "^[aAyY]") {
    Write-Host "Na hodinkach klepnete na 'Sparovat nove zarizeni'." -ForegroundColor Yellow
    $pairAddr = Read-Host "Zadejte IP:PORT pro parovani (napr. 192.168.1.50:37123)"
    $pairCode = Read-Host "Zadejte 6mistny parovaci kod"
    & $adb pair $pairAddr $pairCode
}

Write-Host ""
Write-Host "Na hodinkach na obrazovce 'Bezdratove ladeni' prectete 'IP adresa a port' (horni cast)." -ForegroundColor Yellow
$connAddr = Read-Host "Zadejte IP:PORT pro pripojeni (napr. 192.168.1.50:41234)"

Write-Host "Pripojuji se k hodinkam..." -ForegroundColor Cyan
& $adb connect $connAddr

Write-Host "1/2 Instaluji 24h Graf pocasi (doprovodna sluzba)..." -ForegroundColor Cyan
& $adb -s $connAddr install -r $apkProvider

Write-Host "2/2 Instaluji Cifernik 24..." -ForegroundColor Cyan
& $adb -s $connAddr install -r $apkWatchface

Write-Host ""
Write-Host "HOTOVO! Oba balicky jsou nainstalovane v hodinkach." -ForegroundColor Green
Write-Host "Ted na hodinkach podrzte prst na ciferniku -> pridejte 'Cifernik 24'" -ForegroundColor Green
Write-Host "a v Galaxy Wearable si muzete upravit barvu i vsechny komplikace." -ForegroundColor Green
Write-Host ""
Read-Host "Stisknete Enter pro ukonceni"
