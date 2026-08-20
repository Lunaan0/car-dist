package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 面向管理端展示的人工评分调整记录。 */
@Data
public class DistServiceTechnicianRatingLogVO {
    private Long id;
    private BigDecimal beforeRating;
    private BigDecimal afterRating;
    private Integer beforeWeightCount;
    private Integer afterWeightCount;
    private String reason;
    private String operatorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
