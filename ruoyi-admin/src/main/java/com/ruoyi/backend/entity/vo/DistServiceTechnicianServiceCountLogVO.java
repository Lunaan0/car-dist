package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/** 面向管理端展示的累计服务数人工调整记录。 */
@Data
public class DistServiceTechnicianServiceCountLogVO {
    private Long id;
    private Integer beforeServiceCount;
    private Integer afterServiceCount;
    private Integer completedFactCount;
    private Integer beforeAdjustmentOffset;
    private Integer afterAdjustmentOffset;
    private String reason;
    private String operatorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
