package com.ruoyi.extend.ocpp.service;

import com.ruoyi.extend.ocpp.model.OcppCallError;
import com.ruoyi.extend.ocpp.model.OcppCallResult;
import com.ruoyi.extend.ocpp.model.OcppCommandResult;
import com.ruoyi.extend.ocpp.model.OcppCommandStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 当前 JVM 内的远程指令回执关联表。
 *
 * <p>它解决单实例部署下 "已发送" 与 "设备已响应" 的语义差异。记录只用于短时轮询，
 * 进程重启或多实例部署时不保留；生产多实例场景应替换为带唯一索引的持久化命令表。</p>
 */
@Component
public class OcppCommandTracker {

    private static final int MAX_COMMANDS = 2000;
    private static final Duration RETENTION = Duration.ofMinutes(15);

    private final Map<String, OcppCommandResult> commands = new ConcurrentHashMap<>();

    public void register(String uniqueId, String chargePointId, String action) {
        cleanupExpired();
        if (commands.size() >= MAX_COMMANDS) {
            throw new IllegalStateException("OCPP 待跟踪指令数量已达到上限，请稍后重试");
        }
        commands.put(uniqueId, new OcppCommandResult(uniqueId, chargePointId, action, OcppCommandStatus.PENDING,
            null, LocalDateTime.now(), null));
    }

    public void remove(String uniqueId) {
        commands.remove(uniqueId);
    }

    public Optional<OcppCommandResult> get(String uniqueId) {
        return Optional.ofNullable(commands.get(uniqueId));
    }

    public void completeResult(String chargePointId, OcppCallResult response) {
        commands.computeIfPresent(response.uniqueId(), (ignored, command) -> {
            if (!command.chargePointId().equals(chargePointId)) {
                return command;
            }
            String status = response.payload().path("status").asText();
            OcppCommandStatus commandStatus = "Accepted".equalsIgnoreCase(status)
                ? OcppCommandStatus.ACCEPTED : OcppCommandStatus.REJECTED;
            String detail = status.isBlank() ? "设备返回成功帧但未提供 status" : status;
            return new OcppCommandResult(command.uniqueId(), command.chargePointId(), command.action(), commandStatus,
                detail, command.createdTime(), LocalDateTime.now());
        });
    }

    public void completeError(String chargePointId, OcppCallError response) {
        commands.computeIfPresent(response.uniqueId(), (ignored, command) -> {
            if (!command.chargePointId().equals(chargePointId)) {
                return command;
            }
            String detail = response.errorCode() + ": " + response.errorDescription();
            return new OcppCommandResult(command.uniqueId(), command.chargePointId(), command.action(),
                OcppCommandStatus.ERROR, detail, command.createdTime(), LocalDateTime.now());
        });
    }

    private void cleanupExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minus(RETENTION);
        commands.entrySet().removeIf(entry -> entry.getValue().createdTime().isBefore(cutoff));
    }
}
