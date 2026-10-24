# 动态充电桩 SEM 模拟使用教程

## 1. 功能说明

本目录用于本地模拟 App 当前订单所选的充电桩。后端会将订单桩的 OCPP 设备标识、额定功率、电压和最大电流传给启动脚本；脚本为每笔订单生成独立 SEM 配置。OCPP 1.6J 的状态、功率、电压、电流、SoC 和累计电量会写入实时表及充电订单快照。

开启自动模拟后，App 调用 `POST /app/charging/orders` 创建订单。数据库事务提交成功后，后端自动执行：

```text
sem/scripts/start-a2-auto-charge.ps1
  -> sem/scripts/auto-charge.mjs
  -> 生成 logs/sem/chargers/order-<订单ID>.json
  -> sem run --charger logs/sem/chargers/order-<订单ID>.json --env local
```

Node 工作进程会依次完成 `BootNotification`、`Authorize`、`StartTransaction`、`StatusNotification`、`MeterValues` 和 `StopTransaction`。无需再手工进入 `sem>` 输入命令。

> 此功能仅用于 Windows 本地联调。生产环境必须保持 `OCPP_SIMULATOR_ENABLED=false`，由真实充电桩主动连接 OCPP 服务端。

## 2. 前置条件

确认 Node.js 和 SEM 已安装：

```powershell
node --version
sem --version
```

当前项目已按以下参数配置：

```text
桩号：A2
OCPP 地址：ws://127.0.0.1:8080/ocpp/A2
协议：ocpp1.6
Basic Auth：A2 / test123
配置文件：sem/chargers/dc-a2-local.json
```

数据库 `dist_charging_pile` 中的订单桩必须处于可用状态，并具有桩号、额定功率、电压上限和电流上限；桩档案缺失电参时脚本会使用保底值启动。

## 3. App 点击开始充电时自动运行

推荐使用一键脚本启动本地后端、OCPP 服务和自动模拟开关：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File D:\Ideaproject\automobile-distribution\sem\scripts\start-local-ocpp-backend.ps1 -Background
```

使用 IntelliJ IDEA 启动时，在后端 Run Configuration 的环境变量中加入：

```text
OCPP_ENABLED=true;OCPP_ACCESS_TOKEN=test123;OCPP_REQUIRE_SECURE_TRANSPORT=false;OCPP_SIMULATOR_ENABLED=true
```

这三个接入参数必须由本地运行环境显式提供。项目默认关闭 OCPP、没有默认设备口令并要求 WSS，避免将本地测试口令或明文 WebSocket 配置误带到生产环境。

后端启动后，在 App 选择充电桩并点击“开始充电”即可。脚本会使用订单所属桩的 `ocpp_charge_point_id`、额定功率、电压和电流生成独立配置；同一用户或网络重试再次点击时返回原充电订单，订单级 PID 锁保证同一订单只运行一个 SEM 工作进程。

`pile_no` 是页面业务编号，可使用中文，也允许不同站点重复；`ocpp_charge_point_id` 才是 OCPP 的 `chargePointId`，必须使用 `A2`、`CP-001` 这类 ASCII 协议标识并全局唯一。运营端的充电桩编辑弹窗可配置该字段；已有中文桩号通过 `sql/20260801_charging_ocpp_charge_point_id.sql` 自动映射为 `CP-<桩ID>`。

## 4. 模拟参数配置

默认配置为 60 kW、持续 600 秒、每 60 秒上报一次，SoC 从 20% 增长到 80%。60 kW 持续一分钟理论增加约 1 kWh。

启动后端前可按需设置：

```powershell
$env:OCPP_SIMULATOR_DURATION_SECONDS = '600'
$env:OCPP_SIMULATOR_POWER_WATTS = '60000'
$env:OCPP_SIMULATOR_METER_INTERVAL_SECONDS = '60'
$env:OCPP_SIMULATOR_SOC_START = '20'
$env:OCPP_SIMULATOR_SOC_END = '80'
$env:OCPP_SIMULATOR_BATTERY_CAPACITY_WH = '60000'
```

参数含义：

| 环境变量 | 含义 | 约束 |
|---|---|---|
| `OCPP_SIMULATOR_DURATION_SECONDS` | 单次模拟时长（秒） | 大于 0 |
| `OCPP_SIMULATOR_POWER_WATTS` | 恒定功率（W） | 大于 0 |
| `OCPP_SIMULATOR_METER_INTERVAL_SECONDS` | 实时数据上报间隔（秒） | 大于 0 且不超过总时长 |
| `OCPP_SIMULATOR_SOC_START` | 初始 SoC | 0 到 100 |
| `OCPP_SIMULATOR_SOC_END` | 结束 SoC | 不小于初始 SoC，最大 100 |
| `OCPP_SIMULATOR_BATTERY_CAPACITY_WH` | 电池容量（Wh） | 大于 0 |

修改环境变量后需要重启后端，已有 Java 进程不会重新读取环境变量。

## 5. 查看实时运行状态

每笔订单生成三个文件，其中 `<订单ID>` 是数据库订单主键：

```text
logs/sem/order-<订单ID>.log
logs/sem/order-<订单ID>.status.json
logs/sem/order-<订单ID>.lock
logs/sem/chargers/order-<订单ID>.json
```

实时查看日志：

```powershell
Get-Content -Wait D:\Ideaproject\automobile-distribution\logs\sem\order-7.log
```

查看结构化状态：

```powershell
Get-Content -Raw D:\Ideaproject\automobile-distribution\logs\sem\order-7.status.json
```

状态依次为：`starting`、`connected`、`authorizing`、`charging`、`completed`；异常时为 `failed`。出现 `charging` 后，首条快照通常为 0 kWh，达到配置的上报间隔后才会看到正数电量。

设备交易完成并写入 `completed` 后，App 才允许点击“结束充电”进行订单结算。SEM 报告 `Available` 时，只要业务订单仍是充电中，后端会继续保持桩为占用状态，防止其他用户创建第二笔订单。

## 6. 断线与恢复

偶发断线不会破坏已写入的实时数据。先确认后端 8080 端口仍在运行，再在 App 重新点击“开始充电”；接口会返回原订单并重新触发脚本。

锁文件记录 Node PID。脚本正常结束会自动删除锁；进程崩溃留下的死锁会在下一次启动时自动识别和回收。刚创建但尚未写入 PID 的锁有 30 秒启动保护期，请稍后再重试，不要在工作进程仍运行时手工删除锁。

若日志出现 `Unexpected server response: 200`，说明请求命中了普通 HTTP 接口而不是 WebSocket 升级端点。请检查后端是否正常启动，并确认 JSON 中地址为 `ws://127.0.0.1:8080/ocpp`、`chargerId` 为 `A2`。

## 7. 手动联调命令

只验证 SEM 与 WebSocket 连接时，使用前台模式：

```powershell
sem run --charger D:\Ideaproject\automobile-distribution\sem\chargers\dc-a2-local.json --env local
```

出现 `Connected` 和 `sem>` 后输入：

```text
boot
status 1 Available
```

App 创建 A2 充电中订单后输入：

```text
charge 1 TOKEN001 600 60000 60 20 80 60000
```

参数依次为：枪口、标签、持续秒数、功率 W、上报间隔秒、初始 SoC、结束 SoC、电池容量 Wh。

Windows 下 SEM 0.1.0 的 `sem start` 依赖 Unix Socket，不适合作为本项目的后台启动方式；统一使用官方前台命令 `sem run`，由项目脚本隐藏窗口并管理生命周期。

## 8. 直接测试自动脚本

`OrderId` 必须是 A2 当前充电中订单的主键：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File D:\Ideaproject\automobile-distribution\sem\scripts\start-a2-auto-charge.ps1 `
  -OrderId 7 `
  -ChargePointId A2 `
  -DurationSeconds 600 `
  -PowerWatts 120000 `
  -Voltage 750 `
  -MaxCurrent 250 `
  -MeterIntervalSeconds 60 `
  -SocStart 20 `
  -SocEnd 80 `
  -BatteryCapacityWh 60000
```

停止自动功能时，将环境变量改为 `false` 并重启后端：

```powershell
$env:OCPP_SIMULATOR_ENABLED = 'false'
```
