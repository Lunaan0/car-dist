package com.ruoyi.extend.ocpp.service;

import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.extend.config.OcppProperties;
import com.ruoyi.extend.ocpp.support.OcppChargePointId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * 本地 SEM 自动模拟进程启动器。
 *
 * <p>该能力只服务于当前 Windows 本地联调：App 创建订单并提交后，启动项目内固定脚本模拟 A2 的
 * OCPP 充电过程。脚本路径、桩号和所有电参均来自服务端配置，不接受 HTTP 参数，避免业务接口成为
 * 任意系统命令执行入口。生产环境应保持 {@code ocpp.simulator.enabled=false}，由真实桩主动接入。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OcppSimulatorLauncher {

    private final OcppProperties properties;

    /** 当前充电桩是否由本地 SEM 模拟器托管，用于限定仅本地联调可使用的离线结算兜底。 */
    public boolean isEnabledFor(DistChargingPile pile) {
        OcppProperties.Simulator simulator = properties.getSimulator();
        return simulator.isEnabled() && pile != null
            && !isFilteredOut(simulator.getPileNo(), pile.getPileNo());
    }

    /**
     * 为新订单登记提交后回调。只有数据库提交成功才允许启动模拟器，避免回滚订单被桩端误认为有效交易。
     */
    public void launchAfterOrderCommitted(Long orderId, DistChargingPile pile) {
        OcppProperties.Simulator simulator = properties.getSimulator();
        if (!isEnabledFor(pile)) {
            return;
        }
        if (!isValidConfiguration(simulator) || !OcppChargePointId.isValid(pile.getOcppChargePointId())) {
            log.error("本地 SEM 自动模拟配置无效，已拒绝启动，orderId={}", orderId);
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    launch(orderId, pile);
                }
            });
            return;
        }
        launch(orderId, pile);
    }

    private void launch(Long orderId, DistChargingPile pile) {
        if (!isWindows()) {
            log.warn("已启用本地 SEM 自动模拟，但当前运行环境不是 Windows，orderId={}", orderId);
            return;
        }
        OcppProperties.Simulator simulator = properties.getSimulator();
        Path script = resolveScript(simulator.getStartScript());
        if (!Files.isRegularFile(script)) {
            log.error("本地 SEM 自动模拟脚本不存在，orderId={}, script={}", orderId, script);
            return;
        }
        ProcessBuilder processBuilder = new ProcessBuilder(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
            "-OrderId", String.valueOf(orderId),
            "-ChargePointId", pile.getOcppChargePointId(),
            "-DurationSeconds", String.valueOf(simulator.getDurationSeconds()),
            "-PowerWatts", String.valueOf(resolvePowerWatts(pile, simulator)),
            "-Voltage", String.valueOf(resolveVoltage(pile)),
            "-MaxCurrent", String.valueOf(resolveMaxCurrent(pile)),
            "-MeterIntervalSeconds", String.valueOf(simulator.getMeterIntervalSeconds()),
            "-SocStart", String.valueOf(simulator.getSocStart()),
            "-SocEnd", String.valueOf(simulator.getSocEnd()),
            "-BatteryCapacityWh", String.valueOf(simulator.getBatteryCapacityWh())
        );
        processBuilder.directory(script.getParent().getParent().getParent().toFile());
        processBuilder.redirectErrorStream(true);
        processBuilder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        try {
            Process process = processBuilder.start();
            /*
             * PowerShell 会等待 Node 认领订单锁后再退出，因此短暂等待可以识别 node/sem 不在 PATH、
             * 配置文件缺失等立即失败。超时只表示启动器仍在确认，不终止已经创建的工作进程。
             */
            if (process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() != 0) {
                log.error("本地 SEM 自动模拟启动器执行失败，orderId={}, exitCode={}",
                    orderId, process.exitValue());
                return;
            }
            log.info("已提交本地 SEM 自动模拟，orderId={}, launcherPid={}", orderId, process.pid());
        } catch (IOException exception) {
            log.error("启动本地 SEM 自动模拟失败，orderId={}, script={}", orderId, script, exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("等待本地 SEM 自动模拟启动结果时线程被中断，orderId={}", orderId);
        }
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private boolean isFilteredOut(String configuredPileNo, String actualPileNo) {
        return configuredPileNo != null && !configuredPileNo.isBlank() && !configuredPileNo.equals(actualPileNo);
    }

    /**
     * 模拟功率优先使用订单桩档案的额定功率，使 App 展示的桩规格、OCPP 遥测功率和累计电量保持一致。
     * 档案缺失时才使用本地模拟的保底值，避免演示数据不完整时无法启动。
     */
    private int resolvePowerWatts(DistChargingPile pile, OcppProperties.Simulator simulator) {
        BigDecimal powerKw = pile.getPowerKw();
        if (powerKw == null || powerKw.signum() <= 0) {
            return simulator.getPowerWatts();
        }
        return powerKw.multiply(BigDecimal.valueOf(1000L)).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private int resolveVoltage(DistChargingPile pile) {
        BigDecimal voltage = pile.getVoltageMax();
        return voltage == null || voltage.signum() <= 0 ? 500 : voltage.setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private int resolveMaxCurrent(DistChargingPile pile) {
        BigDecimal current = pile.getCurrentMax();
        return current == null || current.signum() <= 0 ? 120 : current.setScale(0, RoundingMode.CEILING).intValueExact();
    }

    /**
     * 相对脚本路径从当前运行目录逐级向上查找，使 Maven 从 ruoyi-admin 启动和 IDE 从项目根目录启动
     * 使用同一份配置；绝对路径仍按部署配置原样使用。
     */
    private Path resolveScript(String configuredPath) {
        Path configured = Path.of(configuredPath);
        if (configured.isAbsolute()) {
            return configured.normalize();
        }
        Path current = Path.of("").toAbsolutePath().normalize();
        for (Path directory = current; directory != null; directory = directory.getParent()) {
            Path candidate = directory.resolve(configured).normalize();
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return current.resolve(configured).normalize();
    }

    private boolean isValidConfiguration(OcppProperties.Simulator simulator) {
        return simulator.getStartScript() != null && !simulator.getStartScript().isBlank()
            && simulator.getDurationSeconds() > 0
            // 当前项目的 A2 配置是 60kW 直流桩，启动前拦截超额功率，避免桩端遥测被后端额定功率校验拒绝。
            && simulator.getPowerWatts() > 0 && simulator.getPowerWatts() <= 500000
            && simulator.getMeterIntervalSeconds() > 0
            && simulator.getMeterIntervalSeconds() <= simulator.getDurationSeconds()
            && simulator.getSocStart() >= 0 && simulator.getSocStart() <= 100
            && simulator.getSocEnd() >= simulator.getSocStart() && simulator.getSocEnd() <= 100
            && simulator.getBatteryCapacityWh() > 0;
    }
}
