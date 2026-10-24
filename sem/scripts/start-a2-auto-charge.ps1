[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [long] $OrderId,
    [Parameter(Mandatory = $true)] [ValidateNotNullOrEmpty()] [string] $ChargePointId,
    [Parameter(Mandatory = $true)] [ValidateRange(1, 86400)] [int] $DurationSeconds,
    [Parameter(Mandatory = $true)] [ValidateRange(1, 500000)] [int] $PowerWatts,
    [Parameter(Mandatory = $true)] [ValidateRange(1, 2000)] [int] $Voltage,
    [Parameter(Mandatory = $true)] [ValidateRange(1, 2000)] [int] $MaxCurrent,
    [Parameter(Mandatory = $true)] [ValidateRange(1, 3600)] [int] $MeterIntervalSeconds,
    [Parameter(Mandatory = $true)] [ValidateRange(0, 100)] [int] $SocStart,
    [Parameter(Mandatory = $true)] [ValidateRange(0, 100)] [int] $SocEnd,
    [Parameter(Mandatory = $true)] [ValidateRange(1, 2000000)] [int] $BatteryCapacityWh
)

$ErrorActionPreference = 'Stop'
if ($SocEnd -lt $SocStart) {
    throw 'SocEnd must be greater than or equal to SocStart.'
}
if ($MeterIntervalSeconds -gt $DurationSeconds) {
    throw 'MeterIntervalSeconds must not exceed DurationSeconds.'
}

$semDirectory = Split-Path -Parent $PSScriptRoot
$projectRoot = Split-Path -Parent $semDirectory
$chargerTemplateFile = Join-Path $semDirectory 'chargers\dc-a2-local.json'
$chargerDirectory = Join-Path $projectRoot 'logs\sem\chargers'
$chargerFile = Join-Path $chargerDirectory ("order-{0}.json" -f $OrderId)
$workerFile = Join-Path $PSScriptRoot 'auto-charge.mjs'
$logDirectory = Join-Path $projectRoot 'logs\sem'
$logFile = Join-Path $logDirectory ("order-{0}.log" -f $OrderId)
$lockFile = Join-Path $logDirectory ("order-{0}.lock" -f $OrderId)
$statusFile = Join-Path $logDirectory ("order-{0}.status.json" -f $OrderId)
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
New-Item -ItemType Directory -Path $chargerDirectory -Force | Out-Null

function Write-LauncherStatus {
    param(
        [Parameter(Mandatory = $true)] [string] $State,
        [Parameter(Mandatory = $true)] [string] $Detail
    )

    $status = @{
        orderId = $OrderId
        chargerId = $ChargePointId
        state = $State
        detail = $Detail
        updatedAt = [DateTime]::UtcNow.ToString('o')
    } | ConvertTo-Json
    [System.IO.File]::WriteAllText($statusFile, $status + [Environment]::NewLine, $utf8NoBom)
}

function Resolve-SemCommand {
    $command = Get-Command sem.cmd -ErrorAction SilentlyContinue
    if ($null -ne $command) {
        return $command.Source
    }

    # IntelliJ 或 Windows 服务启动的后端经常没有继承用户级 npm 目录；优先使用 npm 的权威全局前缀。
    $npm = Get-Command npm.cmd -ErrorAction SilentlyContinue
    if ($null -ne $npm) {
        $globalPrefix = (& $npm.Source prefix -g 2>$null | Select-Object -First 1).Trim()
        if ($globalPrefix) {
            $candidate = Join-Path $globalPrefix 'sem.cmd'
            if (Test-Path -LiteralPath $candidate -PathType Leaf) {
                return $candidate
            }
        }
    }

    $candidate = Join-Path $env:APPDATA 'npm\sem.cmd'
    if (Test-Path -LiteralPath $candidate -PathType Leaf) {
        return $candidate
    }
    throw 'Unable to locate sem.cmd. Install it with: npm install -g @xingu-charging/sem'
}

try {
    if (-not (Test-Path -LiteralPath $chargerTemplateFile -PathType Leaf)) {
        throw "Charger configuration template not found: $chargerTemplateFile"
    }
    if (-not (Test-Path -LiteralPath $workerFile -PathType Leaf)) {
        throw "Node worker not found: $workerFile"
    }
    $nodeCommand = (Get-Command node.exe -ErrorAction Stop).Source
    $semCommand = Resolve-SemCommand
} catch {
    Write-LauncherStatus -State 'failed' -Detail $_.Exception.Message
    throw
}

# 每笔订单生成独立 SEM 配置，桩号与电参完全来自后端桩档案，避免固定 A2 身份写入其他桩订单。
try {
    $charger = Get-Content -Raw -LiteralPath $chargerTemplateFile | ConvertFrom-Json
    $charger.name = ("Order {0} Simulator ({1})" -f $OrderId, $ChargePointId)
    $charger.identity.serialNumber = $ChargePointId
    $charger.connection.chargerId = $ChargePointId
    $charger.connection.username = $ChargePointId
    $charger.capabilities.maxPower = $PowerWatts
    $charger.capabilities.voltage = $Voltage
    $charger.capabilities.maxCurrent = $MaxCurrent
    $charger.connectors[0].maxPower = $PowerWatts
    $charger.connectors[0].maxVoltage = $Voltage
    $charger.connectors[0].maxAmperage = $MaxCurrent
    [System.IO.File]::WriteAllText($chargerFile, ($charger | ConvertTo-Json -Depth 10) + [Environment]::NewLine, $utf8NoBom)
} catch {
    Write-LauncherStatus -State 'failed' -Detail $_.Exception.Message
    throw
}

function Test-LockOwnerAlive {
    param([Parameter(Mandatory = $true)] [string] $Path)

    try {
        $lock = Get-Content -Raw -LiteralPath $Path | ConvertFrom-Json
        if ($lock.pid) {
            $process = Get-Process -Id ([int] $lock.pid) -ErrorAction SilentlyContinue
            if ($null -ne $process -and $process.ProcessName -like 'node*') {
                if (-not $lock.startedAt) {
                    return $true
                }
                $lockedStart = [DateTime]::Parse($lock.startedAt).ToUniversalTime()
                $actualStart = $process.StartTime.ToUniversalTime()
                return [Math]::Abs(($actualStart - $lockedStart).TotalSeconds) -lt 5
            }
        }
    } catch {
        # 启动进程正在原子认领锁时可能短暂读到不完整内容，下面通过文件年龄给予启动宽限期。
    }
    $lockAgeSeconds = ((Get-Date) - (Get-Item -LiteralPath $Path).LastWriteTime).TotalSeconds
    return $lockAgeSeconds -lt 30
}

if (Test-Path -LiteralPath $lockFile) {
    if (Test-LockOwnerAlive -Path $lockFile) {
        # App 请求重试只返回已有订单；同一订单已有工作进程时不得建立第二个 OCPP 会话。
        exit 0
    }
    # 工作进程异常退出时 PID 锁会残留。确认 PID 已不存在后自动回收，允许用户再次点击恢复模拟。
    Remove-Item -LiteralPath $lockFile -Force -ErrorAction SilentlyContinue
}

$lockToken = [Guid]::NewGuid().ToString('N')
$lock = @{
    orderId = $OrderId
    token = $lockToken
    state = 'starting'
    createdAt = [DateTime]::UtcNow.ToString('o')
} | ConvertTo-Json -Compress

try {
    # New-Item 提供跨并发 PowerShell 进程的排他创建；竞争失败的一方直接视为已有工作进程。
    New-Item -ItemType File -Path $lockFile -ErrorAction Stop | Out-Null
} catch {
    if (Test-Path -LiteralPath $lockFile) {
        exit 0
    }
    throw
}
[System.IO.File]::WriteAllText($lockFile, $lock + [Environment]::NewLine, $utf8NoBom)

function Remove-OwnedLock {
    try {
        $currentLock = Get-Content -Raw -LiteralPath $lockFile | ConvertFrom-Json
        if ($currentLock.token -eq $lockToken) {
            Remove-Item -LiteralPath $lockFile -Force -ErrorAction SilentlyContinue
        }
    } catch {
        # 锁内容不可读时不盲目删除，避免误删另一个重试进程刚创建的新锁。
    }
}

$workerArguments = @(
    '"' + $workerFile + '"',
    '--order-id', $OrderId,
    '--charger-id', ('"{0}"' -f $ChargePointId),
    '--workspace', '"' + $projectRoot + '"',
    '--charger', '"' + $chargerFile + '"',
    '--sem-command', '"' + $semCommand + '"',
    '--id-tag', ('"SIM-ORDER-{0}"' -f $OrderId),
    '--duration', $DurationSeconds,
    '--power', $PowerWatts,
    '--interval', $MeterIntervalSeconds,
    '--soc-start', $SocStart,
    '--soc-end', $SocEnd,
    '--battery', $BatteryCapacityWh,
    '--log', '"' + $logFile + '"',
    '--lock', '"' + $lockFile + '"',
    '--lock-token', $lockToken,
    '--status', '"' + $statusFile + '"'
)

try {
    $worker = Start-Process -FilePath $nodeCommand -ArgumentList ($workerArguments -join ' ') `
        -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        $worker.Refresh()
        if ($worker.HasExited) {
            throw "SEM worker exited during startup with code $($worker.ExitCode)."
        }
        try {
            $claimedLock = Get-Content -Raw -LiteralPath $lockFile | ConvertFrom-Json
            if ($claimedLock.token -eq $lockToken -and $claimedLock.state -eq 'running' -and
                [int] $claimedLock.pid -eq $worker.Id) {
                exit 0
            }
        } catch {
            # Node 正在原子认领锁时可能短暂读取失败，继续等待即可。
        }
        Start-Sleep -Milliseconds 100
    }
    # 只有 Node 进程完成锁认领才算启动成功；否则后端不能把一次未确认的拉起当作已运行。
    throw 'SEM worker did not confirm lock ownership within 3 seconds.'
} catch {
    Write-LauncherStatus -State 'failed' -Detail $_.Exception.Message
    Remove-OwnedLock
    throw
}
