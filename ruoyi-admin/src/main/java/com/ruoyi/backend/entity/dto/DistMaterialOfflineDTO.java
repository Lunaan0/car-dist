package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistMaterialOfflineDTO {

    @NotNull(message = "素材ID不能为空")
    private Long id;

    @NotBlank(message = "下架原因不能为空")
    private String offlineReason;
}
