package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum OrderStatus implements BaseEnum<Integer>{
    WAIT_PAY(0, "待支付"),
    CHARGING(1, "进行中"),
    COMPLETED(2, "已完成"),
    CANCELED(3, "已取消");
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    OrderStatus(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
    @Override
    public Integer getCode() {
        return code;
    }
    @Override
    public String getMessage() {
        return message;
    }

    /**
     * 按数据库和接口使用的原始状态编码解析枚举。
     *
     * <p>订单表中保留的是数值编码，接口也只传递该原始业务值；
     * 业务代码应通过此方法消除 0、1、2、3 等状态魔法数字。</p>
     *
     * @param code 原始订单状态编码
     * @return 对应状态；编码为空或不在定义范围内时返回 {@code null}
     */
    public static OrderStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (OrderStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
