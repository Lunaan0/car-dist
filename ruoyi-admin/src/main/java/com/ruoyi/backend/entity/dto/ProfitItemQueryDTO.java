package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ProfitItemQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private Long carOrderId;
    private Long vehicleId;
    private String sourceType;
    private Long sourceId;
    private String category;
    private String itemStatus;
    private LocalDateTime beginTime;
    private LocalDateTime endTime;
}
