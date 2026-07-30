package com.ruoyi.backend.enums;

import java.util.Arrays;

/** 上门维保订单状态。编码保持与现有数据库字段兼容。 */
public enum MaintenanceOrderStatus {
    WAITING("0", "待接单"),
    ACCEPTED("1", "待处理"),
    SERVICING("2", "服务中"),
    COMPLETED("3", "已完成"),
    CANCELLED("4", "已取消");

    private final String code;
    private final String text;

    MaintenanceOrderStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }

    public String getCode() {
        return code;
    }

    public String getText() {
        return text;
    }

    public static MaintenanceOrderStatus fromCode(String code) {
        return Arrays.stream(values()).filter(status -> status.code.equals(code)).findFirst().orElse(null);
    }
}
