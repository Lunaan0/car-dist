package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistPermissionRoleStatusDTO {

    @NotNull(message = "权限角色ID不能为空")
    private Long id;

    @NotBlank(message = "状态不能为空")
    private String status;
}
