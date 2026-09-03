package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 面向管理端展示的技师人工调整记录。 */
@Data
public class DistServiceTechnicianRatingLogVO {
    private Long id;
    private String adjustmentType;
    private BigDecimal beforeRating;
    private BigDecimal afterRating;
    private Integer beforeWeightCount;
    private Integer afterWeightCount;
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
