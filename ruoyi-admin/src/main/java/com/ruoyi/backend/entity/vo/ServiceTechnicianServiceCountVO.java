package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/** 服务技师累计服务数调整后的摘要。 */
@Data
public class ServiceTechnicianServiceCountVO {
    private Integer serviceCount;
    private Integer completedFactCount;
    private Integer adjustmentOffset;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime adjustmentTime;
}
