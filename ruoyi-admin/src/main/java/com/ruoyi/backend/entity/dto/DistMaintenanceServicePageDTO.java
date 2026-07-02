package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistMaintenanceServicePageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String serviceName;

    private String status;
}