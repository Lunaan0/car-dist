package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DistMaterialPublishDTO {

    @NotNull(message = "素材ID不能为空")
    private Long id;

    private LocalDateTime publishStartTime;

    private LocalDateTime publishEndTime;
}
