package com.ruoyi.backend.enums;

import java.util.Arrays;

/** 道路救援订单状态。0 明确表示待平台确认，不再与“已确认”文案混用。 */
public enum RescueOrderStatus {
    PENDING("0", "待确认"),
    ON_THE_WAY("1", "赶来中"),
    RESCUING("2", "救援中"),
    COMPLETED("3", "已完成"),
    CANCELLED("4", "已取消");

    private final String code;
    private final String text;

    RescueOrderStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }

    public String getCode() {
        return code;
    }

    public String getText() {
        return text;
    }

    public static RescueOrderStatus fromCode(String code) {
        return Arrays.stream(values()).filter(status -> status.code.equals(code)).findFirst().orElse(null);
    }
}
