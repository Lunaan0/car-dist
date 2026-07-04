package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
@Getter
public enum DistUserLevel implements BaseEnum<Integer> {
    OWNER(0, "车主"),
    SALESMAN(1, "业务员"),
    STORE(2, "门店"),
    DISTRICT_AGENT(3, "区代"),
    CITY_AGENT(4, "市级代理"),
    PROVINCE_AGENT(5, "省级代理"),
    ADMIN(6, "管理员");
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    DistUserLevel(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}
