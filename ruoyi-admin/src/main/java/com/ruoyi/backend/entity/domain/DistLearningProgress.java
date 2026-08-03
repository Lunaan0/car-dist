package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 车主在单节学习内容上的可续学进度。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_learning_progress")
public class DistLearningProgress extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private Long contentId;
    private Integer progressPercent;
    /** 视频表示秒数，图文表示滚动比例；PDF 完成前保持 0。 */
    private BigDecimal lastPosition;
    private String learningStatus;
    private LocalDateTime firstLearnTime;
    private LocalDateTime lastLearnTime;
    private LocalDateTime completedTime;
}

