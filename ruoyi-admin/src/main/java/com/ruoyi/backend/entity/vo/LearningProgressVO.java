package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** App 保存进度后的最新学习状态和分类汇总。 */
@Data
public class LearningProgressVO {

    private Long contentId;
    private Integer progressPercent;
    private BigDecimal lastPosition;
    private String learningStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastLearnTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedTime;

    private Long categoryContentCount;
    private Long categoryCompletedCount;
    private Integer categoryProgressPercent;
}

