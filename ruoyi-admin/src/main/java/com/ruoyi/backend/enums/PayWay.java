package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum PayWay implements BaseEnum<Integer>{
    WECHAT(0,"微信"),
    ALIPAY(1,"支付宝");

    /**
     * 充电订单表存储的是 0/1 数值编码。没有该标记时 MyBatis 会把数据库值按枚举名称解析，
     * 例如尝试解析 PayWay.0 并导致所有读取充电订单的接口失败。
     */
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    PayWay(Integer code, String message) {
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
}
