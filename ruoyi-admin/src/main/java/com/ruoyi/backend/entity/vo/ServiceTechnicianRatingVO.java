package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 人工评分调整成功后返回的当前评分摘要。 */
@Data
public class ServiceTechnicianRatingVO {
    private BigDecimal rating;
    private Integer reviewCount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime ratingBaselineTime;
}
