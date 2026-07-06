package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class DistPermissionRoleSaveDTO {

    private Long id;

    @NotBlank(message = "权限角色名称不能为空")
    private String roleName;

    @NotBlank(message = "权限角色标识不能为空")
    private String roleKey;

    @NotNull(message = "显示顺序不能为空")
    private Integer roleSort;

    @NotBlank(message = "状态不能为空")
    private String status;

    @NotBlank(message = "数据范围不能为空")
    private String dataScope;

    private List<Integer> applicableLevels;

    private List<String> applicableRoleTypes;

    private Boolean strictLevel;

    private Boolean strictRegion;

    private Boolean menuCheckStrictly;

    private Boolean scopeCheckStrictly;

    private Long[] menuIds;

    private Long[] scopeUserIds;

    private List<DistPermissionRegionDTO> scopeRegions;

    private String remark;
}
