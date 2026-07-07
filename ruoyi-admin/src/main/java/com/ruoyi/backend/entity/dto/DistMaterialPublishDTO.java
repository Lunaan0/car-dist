package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DistMaterialPublishDTO {

    private Long id;

    private LocalDateTime publishStartTime;

    private LocalDateTime publishEndTime;
}
