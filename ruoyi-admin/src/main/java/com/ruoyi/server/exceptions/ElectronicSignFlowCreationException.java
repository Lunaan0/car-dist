package com.ruoyi.server.exceptions;

/**
 * 第三方电子签流程创建结果异常。
 *
 * <p>providerFlowId 非空表示供应商已经创建流程，只是后续制文、启动或本地响应阶段失败；
 * 调用方必须保存该编号并转人工核查，不能把异常当成“未创建”后自动重试。</p>
 */
public class ElectronicSignFlowCreationException extends RuntimeException {
    private final String providerFlowId;
    private final String providerRequestId;
    private final boolean reconciliationRequired;

    public ElectronicSignFlowCreationException(String message, String providerFlowId, Throwable cause) {
        this(message, providerFlowId, null, providerFlowId != null, cause);
    }

    public ElectronicSignFlowCreationException(String message, String providerFlowId,
                                               String providerRequestId,
                                               boolean reconciliationRequired,
                                               Throwable cause) {
        super(message, cause);
        this.providerFlowId = providerFlowId;
        this.providerRequestId = providerRequestId;
        this.reconciliationRequired = reconciliationRequired;
    }

    public String getProviderFlowId() {
        return providerFlowId;
    }

    public String getProviderRequestId() {
        return providerRequestId;
    }

    /**
     * true 表示不能证明企宗没有创建流程，调用方必须保存最小核对信息并禁止自动重试。
     */
    public boolean isReconciliationRequired() {
        return reconciliationRequired;
    }
}
