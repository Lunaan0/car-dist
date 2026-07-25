package com.ruoyi.extend.ocpp.model;

/** 平台向桩端下发 OCPP 指令后的协议层状态，不等同于实际充电业务是否完成。 */
public enum OcppCommandStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    ERROR
}
