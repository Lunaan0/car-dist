package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.dto.DistPermissionRegionDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class DistPermissionRoleDetailVO extends DistPermissionRoleVO {

    private List<Integer> applicableLevelList;

    private List<String> applicableRoleTypeList;

    private Boolean menuCheckStrictly;

    private Boolean scopeCheckStrictly;

    private Long[] menuIds;

    private Long[] scopeUserIds;

    private List<DistPermissionRegionDTO> scopeRegions;
}
