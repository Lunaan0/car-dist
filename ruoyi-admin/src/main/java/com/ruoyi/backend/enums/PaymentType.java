package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum PaymentType {
    FULL("full"),
    LOAN("loan");
    @EnumValue
    private String value;
    PaymentType(String value) {
        this.value = value;
    }
    public String getValue() {
        return value;
    }
    public static PaymentType fromValue(String value) {
        for (PaymentType type : PaymentType.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }
    public static boolean isFullPayment(String value) {
        return FULL.getValue().equals(value);
    }
    public static boolean isLoanPayment(String value) {
        return LOAN.getValue().equals(value);
    }
    public static boolean isValidPaymentType(String value) {
        return isFullPayment(value) || isLoanPayment(value);
    }
    public static String getPaymentTypeName(String value) {
        PaymentType type = fromValue(value);
        return type != null ? type.name() : null;
    }

}
