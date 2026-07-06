package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 充电接口标准 —— 数据库存 TINYINT 数字
 */
@Getter
public enum ChargingInterfaceType implements BaseEnum<Integer> {

    GB_T_AC(0, "国标交流"),
    GB_T_DC(1, "国标直流"),
    CCS1(2, "CCS1（美标）"),
    CCS2(3, "CCS2（欧标）"),
    CHADEMO(4, "CHAdeMO（日标）"),
    TESLA_NACS(5, "特斯拉 NACS"),
    GB_T_2015(6, "GB/T 2015");

    @EnumValue
    private final Integer code;

    @JsonValue
    private final String message;

    ChargingInterfaceType(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    public static ChargingInterfaceType getByCode(Integer code) {
        for (ChargingInterfaceType value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}