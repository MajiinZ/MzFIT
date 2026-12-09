param([string]$DeviceSerial)

$ErrorActionPreference = 'Stop'
$buildPath = Join-Path $PSScriptRoot '..\composeApp\build'
$appPath = @('trainer-linked\compose', 'compose') | ForEach-Object {
    Join-Path $buildPath "$_\binaries\main\app\MzFit\MzFit.exe"
} | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $appPath) { throw 'Build the MzFit Windows app before starting trainer sync.' }
$app = Get-Item -LiteralPath $appPath
$node = (Get-Command node -CommandType Application | Select-Object -First 1).Source
$serverScript = Join-Path $PSScriptRoot 'run.mjs'
$dataPath = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'MzFit\TrainerSync'
New-Item -ItemType Directory -Path $dataPath -Force | Out-Null
$tokenPath = Join-Path $dataPath 'trainer-token.txt'
$database = Join-Path $dataPath 'trainer.sqlite'

$previousDatabase = $env:MZFIT_SYNC_DB
$previousToken = $env:MZFIT_TRAINER_TOKEN
try {
    $env:MZFIT_SYNC_DB = $database
    if (-not (Test-Path -LiteralPath $tokenPath)) {
        $token = & $node $serverScript --new-trainer
        if ($LASTEXITCODE -ne 0 -or $token -cnotmatch '^[A-Za-z0-9_-]{43}$') {
            throw 'Could not create trainer access.'
        }
        Set-Content -LiteralPath $tokenPath -Value $token -NoNewline
    }
    $token = (Get-Content -LiteralPath $tokenPath -Raw).Trim()
    if ($token -cnotmatch '^[A-Za-z0-9_-]{43}$') { throw 'Could not read trainer access.' }

    if (-not (Get-NetTCPConnection -LocalPort 8787 -State Listen -ErrorAction SilentlyContinue)) {
        Start-Process -FilePath $node -ArgumentList ('"' + $serverScript + '"') -WindowStyle Hidden
    }
    $connected = $false
    for ($attempt = 0; $attempt -lt 12 -and -not $connected; $attempt++) {
        try {
            $null = Invoke-RestMethod -Uri 'http://127.0.0.1:8787/clients' -Headers @{
                Authorization = 'Bearer ' + $token
            } -TimeoutSec 2 -MaximumRedirection 0
            $connected = $true
        } catch {
            Start-Sleep -Milliseconds 250
        }
    }
    if (-not $connected) { throw 'Could not connect to the local MzFit trainer service on port 8787.' }

    $adb = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'Android\Sdk\platform-tools\adb.exe'
    if ($DeviceSerial) {
        & $adb -s $DeviceSerial reverse tcp:8787 tcp:8787 | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Could not connect the selected Android device.' }
    } elseif (Test-Path -LiteralPath $adb) {
        $devices = @(& $adb devices | Where-Object { $_ -match '^[^\s]+\s+device$' -and $_ -notmatch '^emulator-' })
        if ($devices.Count -eq 1) {
            $serial = ($devices[0] -split '\s+')[0]
            & $adb -s $serial reverse tcp:8787 tcp:8787 | Out-Null
        }
    }
    $env:MZFIT_TRAINER_TOKEN = $token
    Start-Process -FilePath $app.FullName -WorkingDirectory $app.DirectoryName
} finally {
    $env:MZFIT_TRAINER_TOKEN = $previousToken
    $env:MZFIT_SYNC_DB = $previousDatabase
}
