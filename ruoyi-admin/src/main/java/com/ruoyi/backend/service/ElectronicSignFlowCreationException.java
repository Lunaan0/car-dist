package com.ruoyi.backend.service;

/**
 * 第三方电子签流程创建结果异常。
 *
 * <p>providerFlowId 非空表示供应商已经创建流程，只是后续制文、启动或本地响应阶段失败；
 * 调用方必须保存该编号并转人工核查，不能把异常当成“未创建”后自动重试。</p>
 */
public class ElectronicSignFlowCreationException extends RuntimeException {
    private final String providerFlowId;

    public ElectronicSignFlowCreationException(String message, String providerFlowId, Throwable cause) {
        super(message, cause);
        this.providerFlowId = providerFlowId;
    }

    public String getProviderFlowId() {
        return providerFlowId;
    }
}
