package com.ruoyi.common.exception;

import lombok.Getter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 合同配置或合同快照不满足签署前置条件时抛出的可识别业务异常。
 * 错误码供 App 和后台稳定分流，context 只携带合同定位信息和缺失项。
 */
@Getter
public class ContractConfigurationException extends RuntimeException {
    private final String errorCode;
    private final Map<String, Object> context;

    public ContractConfigurationException(String errorCode, String message) {
        this(errorCode, message, null);
    }

    public ContractConfigurationException(String errorCode, String message, Map<String, Object> context) {
        super(message);
        this.errorCode = errorCode;
        this.context = context == null ? new LinkedHashMap<>() : new LinkedHashMap<>(context);
    }
}
