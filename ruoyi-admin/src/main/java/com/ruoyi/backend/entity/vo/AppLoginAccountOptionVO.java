package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "同手机号登录账号候选")
public class AppLoginAccountOptionVO {
    private Long userId;
    private String displayName;
    private String roleType;
    private String roleName;
    private String phone;
    private String storeName;
    @Schema(description = "代理所属区域，按省/市/区县层级拼接")
    private String regionName;
}
