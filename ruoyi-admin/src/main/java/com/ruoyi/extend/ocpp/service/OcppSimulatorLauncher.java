package com.ruoyi.extend.ocpp.service;

import com.ruoyi.extend.config.OcppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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

    /**
     * 为新订单登记提交后回调。只有数据库提交成功才允许启动模拟器，避免回滚订单被桩端误认为有效交易。
     */
    public void launchAfterOrderCommitted(Long orderId, String pileNo) {
        OcppProperties.Simulator simulator = properties.getSimulator();
        if (!simulator.isEnabled() || !simulator.getPileNo().equals(pileNo)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    launch(orderId);
                }
            });
            return;
        }
        launch(orderId);
    }

    private void launch(Long orderId) {
        if (!isWindows()) {
            log.warn("已启用本地 SEM 自动模拟，但当前运行环境不是 Windows，orderId={}", orderId);
            return;
        }
        OcppProperties.Simulator simulator = properties.getSimulator();
        Path script = Path.of(simulator.getStartScript()).toAbsolutePath().normalize();
        if (!Files.isRegularFile(script)) {
            log.error("本地 SEM 自动模拟脚本不存在，orderId={}, script={}", orderId, script);
            return;
        }
        ProcessBuilder processBuilder = new ProcessBuilder(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
            "-OrderId", String.valueOf(orderId),
            "-DurationSeconds", String.valueOf(simulator.getDurationSeconds()),
            "-PowerWatts", String.valueOf(simulator.getPowerWatts()),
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
            log.info("已启动本地 SEM 自动模拟，orderId={}, pid={}", orderId, process.pid());
        } catch (IOException exception) {
            log.error("启动本地 SEM 自动模拟失败，orderId={}, script={}", orderId, script, exception);
        }
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
