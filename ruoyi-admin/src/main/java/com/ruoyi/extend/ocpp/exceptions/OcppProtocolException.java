package com.ruoyi.extend.ocpp.exceptions;

/**
 * OCPP 报文不符合约定时抛出的协议异常。
 *
 * <p>异常中的错误码直接映射到 OCPP CALLERROR，调用方应返回协议错误而不是让
 * WebSocket 连接因单条坏报文中断。</p>
 */
public class OcppProtocolException extends RuntimeException {

    private final String errorCode;

    public OcppProtocolException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
