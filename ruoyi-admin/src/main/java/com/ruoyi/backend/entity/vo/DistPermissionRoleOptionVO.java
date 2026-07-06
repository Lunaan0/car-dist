package com.ruoyi.backend.entity.vo;

import lombok.Data;

@Data
public class DistPermissionRoleOptionVO {

    private Long id;

    private String roleName;

    private String roleKey;

    private String dataScope;

    private String applicableLevels;

    private String applicableRoleTypes;

    private String label;
}
