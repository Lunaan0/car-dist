package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 服务技师人工评分/服务量调整审计记录。
 *
 * <p>用户订单评价不可由后台篡改；后台人工调整统一通过本表记录，并由 adjustmentType 区分业务。</p>
 */
@Data
@Accessors(chain = true)
@TableName("dist_service_technician_rating_log")
public class DistServiceTechnicianRatingLog {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long technicianId;
    /** RATING 或 SERVICE_COUNT。历史记录默认为 RATING。 */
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
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
}
