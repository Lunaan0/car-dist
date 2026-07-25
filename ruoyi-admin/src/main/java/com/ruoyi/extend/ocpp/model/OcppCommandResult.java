package com.ruoyi.extend.ocpp.model;

import java.time.LocalDateTime;

/** 供调用方轮询远程控制协议回执的只读结果。 */
public record OcppCommandResult(
    String uniqueId,
    String chargePointId,
    String action,
    OcppCommandStatus status,
    String detail,
    LocalDateTime createdTime,
    LocalDateTime completedTime
) {
}
