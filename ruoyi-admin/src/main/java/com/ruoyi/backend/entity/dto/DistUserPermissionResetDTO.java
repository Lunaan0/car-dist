package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistUserPermissionResetDTO {

    @NotNull(message = "用户ID不能为空")
    private Long id;

    private String remark;
}
