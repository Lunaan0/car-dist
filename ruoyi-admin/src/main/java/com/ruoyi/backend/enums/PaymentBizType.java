package com.ruoyi.backend.enums;

import com.ruoyi.common.exception.ServiceException;

/**
 * 可向用户收款的业务单据类型。
 *
 * <p>提现、佣金结算等是平台出款，不属于本枚举，不能误走面向用户的微信支付通道。</p>
 */
public enum PaymentBizType {
    CAR_ORDER("CAR_ORDER", "购车款"),
    CAR_DEPOSIT("CAR_DEPOSIT", "购车定金"),
    CAR_FINAL_PAYMENT("CAR_FINAL_PAYMENT", "购车尾款或首付差额"),
    CAR_REPAYMENT("CAR_REPAYMENT", "车贷月供"),
    ACCESSORY_ORDER("ACCESSORY_ORDER", "配件订单"),
    CHARGING_ORDER("CHARGING_ORDER", "充电订单"),
    MAINTENANCE_ORDER("MAINTENANCE_ORDER", "上门维保"),
    RESCUE_ORDER("RESCUE_ORDER", "道路救援"),
    INSURANCE_POLICY("INSURANCE_POLICY", "保险保费");

    private final String code;
    private final String description;

    PaymentBizType(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public String getCode() { return code; }
    public String getDescription() { return description; }

    public static PaymentBizType fromCode(String code) {
        for (PaymentBizType type : values()) {
            if (type.code.equalsIgnoreCase(code == null ? "" : code.trim())) return type;
        }
        throw new ServiceException("不支持的支付业务类型");
    }
}
