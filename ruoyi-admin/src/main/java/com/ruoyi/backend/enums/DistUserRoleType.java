package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
@Getter
public enum DistUserRoleType implements BaseEnum<String>{
    OWNER("owner", "车主"),
    SALESMAN("salesman", "业务员"),
    STORE("store", "门店"),
    DISTRICT_AGENT("district_agent", "区级代理"),
    CITY_AGENT("city_agent", "市级代理"),
    PROVINCE_AGENT("province_agent", "省级代理"),
    ADMIN("admin", "管理员");
    @JsonValue
    @EnumValue
    private final String code;
    private final String message;
    DistUserRoleType(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
