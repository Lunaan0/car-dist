package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 牌证工单时间线事件。 */
@Data
public class CarOrderLicenseEventVO {
    private Long id;
    private String eventType;
    private String fromStatus;
    private String toStatus;
    private String eventContent;
    private String operatorName;
    private LocalDateTime createTime;
}
