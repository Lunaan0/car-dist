package com.ruoyi.server.enums;

/**
 * 出款执行状态；与 {@code auditStatus} 分离，避免“审核通过”被错误展示成“已到账”。
 */
public enum WithdrawalPayoutStatus {
    NOT_STARTED("not_started"),
    WAITING_USER_CONFIRM("waiting_user_confirm"),
    PROCESSING("processing"),
    QUEUED("queued"),
    SUBMITTING("submitting"),
    UNKNOWN("unknown"),
    CANCELING("canceling"),
    SUCCESS("success"),
    FAILED("failed"),
    CLOSED("closed");

    private final String value;

    WithdrawalPayoutStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static WithdrawalPayoutStatus fromValue(String value) {
        if (value == null || value.isBlank()) {
            return NOT_STARTED;
        }
        for (WithdrawalPayoutStatus status : values()) {
            if (status.value.equalsIgnoreCase(value.trim())) {
                return status;
            }
        }
        return NOT_STARTED;
    }
}
