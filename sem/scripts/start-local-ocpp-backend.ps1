[CmdletBinding()]
param(
    [switch] $Background,
    [switch] $Rebuild,
    [ValidateNotNullOrEmpty()] [string] $AccessToken = 'test123'
)

$ErrorActionPreference = 'Stop'

$semDirectory = Split-Path -Parent $PSScriptRoot
$projectRoot = Split-Path -Parent $semDirectory
$adminDirectory = Join-Path $projectRoot 'ruoyi-admin'
$jarFile = Join-Path $adminDirectory 'target\ruoyi-admin.jar'
$logDirectory = Join-Path $projectRoot 'logs\ocpp'
$stdoutFile = Join-Path $logDirectory 'backend.out.log'
$stderrFile = Join-Path $logDirectory 'backend.err.log'

function Get-ListeningProcessId {
    $connection = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($null -ne $connection) {
        return $connection.OwningProcess
    }

    $netstatLine = netstat -ano | Select-String '127\.0\.0\.1:8080\s+.*LISTENING|0\.0\.0\.0:8080\s+.*LISTENING|\[::\]:8080\s+.*LISTENING' |
        Select-Object -First 1
    if ($null -ne $netstatLine) {
        $parts = $netstatLine.Line -split '\s+'
        return [int] $parts[$parts.Length - 1]
    }
    return $null
}

if ($Rebuild) {
    & mvn -pl ruoyi-admin -am -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        throw "Maven package failed with exit code $LASTEXITCODE."
    }
}

if (-not (Test-Path -LiteralPath $jarFile -PathType Leaf)) {
    throw "Backend jar was not found: $jarFile. Run this script with -Rebuild."
}

$existingProcessId = Get-ListeningProcessId
if ($null -ne $existingProcessId) {
    $existingProcess = Get-Process -Id $existingProcessId -ErrorAction SilentlyContinue
    $name = if ($null -ne $existingProcess) { $existingProcess.ProcessName } else { 'unknown' }
    throw "Port 8080 is already used by PID $existingProcessId ($name). Stop or verify that process before starting another backend."
}

# Local-only settings: SEM uses Basic Auth with chargerId:test123 over ws://127.0.0.1:8080.
$ocppEnvironment = @{
    OCPP_ENABLED = 'true'
    OCPP_ACCESS_TOKEN = $AccessToken
    OCPP_REQUIRE_SECURE_TRANSPORT = 'false'
    OCPP_SIMULATOR_ENABLED = 'true'
    OCPP_SIMULATOR_PILE_NO = ''
}

$java = (Get-Command java.exe -ErrorAction Stop).Source

if (-not $Background) {
    foreach ($entry in $ocppEnvironment.GetEnumerator()) {
        Set-Item -Path ("Env:{0}" -f $entry.Key) -Value $entry.Value
    }
    Push-Location $projectRoot
    try {
        & $java -jar $jarFile
    } finally {
        Pop-Location
    }
    exit $LASTEXITCODE
}

New-Item -ItemType Directory -Force -Path $logDirectory | Out-Null
# Some IDE terminals export both PATH and Path. Start-Process rejects that environment,
# while ProcessStartInfo can inherit it without rebuilding the environment dictionary.
foreach ($entry in $ocppEnvironment.GetEnumerator()) {
    Set-Item -Path ("Env:{0}" -f $entry.Key) -Value $entry.Value
}
$startInfo = New-Object System.Diagnostics.ProcessStartInfo
$startInfo.FileName = $env:ComSpec
$startInfo.Arguments = ('/d /c ""{0}" -jar "{1}" 1>>"{2}" 2>>"{3}""' -f $java, $jarFile, $stdoutFile, $stderrFile)
$startInfo.WorkingDirectory = $projectRoot
$startInfo.UseShellExecute = $false
$startInfo.CreateNoWindow = $true

$process = New-Object System.Diagnostics.Process
$process.StartInfo = $startInfo
if (-not $process.Start()) {
    throw 'Failed to start the local OCPP backend process.'
}

Write-Output "Local OCPP backend started. PID=$($process.Id)"
Write-Output "After it is ready, tap Start Charging in the App; the matching order pile will start SEM automatically."
Write-Output "Logs: $stdoutFile"
