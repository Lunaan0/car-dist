package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
@Getter
public enum UserRoleDistributorStatus implements BaseEnum<String>{
    INACTIVE("INACTIVE", "未启用"),
    PENDING("PENDING", "申请中"),
    EFFECTIVE("EFFECTIVE", "已生效"),
    FROZEN("FROZEN", "冻结"),
    EXPIRED("EXPIRED", "已失效");
    UserRoleDistributorStatus(String code, String message){
        this.code = code;
        this.message = message;
    }
    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

}
