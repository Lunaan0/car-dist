package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 服务技师人工评分调整审计记录。
 *
 * <p>用户订单评价不可由后台篡改；后台仅能通过本表所记录的操作重设技师当前评分基准。</p>
 */
@Data
@Accessors(chain = true)
@TableName("dist_service_technician_rating_log")
public class DistServiceTechnicianRatingLog {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long technicianId;
    private BigDecimal beforeRating;
    private BigDecimal afterRating;
    private Integer beforeWeightCount;
    private Integer afterWeightCount;
    private String reason;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
}
