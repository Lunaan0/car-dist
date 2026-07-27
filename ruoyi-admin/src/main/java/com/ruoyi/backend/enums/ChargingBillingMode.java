package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 充电费用的计费模式。
 *
 * <p>电费和服务费各自保存该枚举值，订单在创建时分别冻结两项配置。</p>
 */
@Getter
public enum ChargingBillingMode implements BaseEnum<Integer> {

    /** 按充电电量计费，单价单位为元/度。 */
    KWH(0, "按度计费"),

    /** 按充电时长计费，管理端显示元/时，订单按完整分钟折算。 */
    HOUR(1, "按时计费");

    @EnumValue
    @JsonValue
    private final Integer code;

    private final String message;

    ChargingBillingMode(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}
