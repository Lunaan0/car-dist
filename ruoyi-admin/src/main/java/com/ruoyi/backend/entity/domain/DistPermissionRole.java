package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_permission_role")
public class DistPermissionRole extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String roleName;

    private String roleKey;

    private Integer roleSort;

    private String status;

    private String applicableLevels;

    private String applicableRoleTypes;

    private String dataScope;

    private Boolean strictLevel;

    private Boolean strictRegion;

    private String scopeRegionJson;

    private Boolean menuCheckStrictly;

    private Boolean scopeCheckStrictly;

    private String delFlag;
}
