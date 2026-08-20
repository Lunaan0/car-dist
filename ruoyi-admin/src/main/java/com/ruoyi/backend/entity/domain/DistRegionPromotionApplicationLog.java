package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 区域公司资格申请状态和人工审批留痕。 */
@Data
@TableName("dist_region_promotion_application_log")
public class DistRegionPromotionApplicationLog {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long applicationId;
    private String fromStatus;
    private String toStatus;
    private String operatorType;
    private Long operatorUserId;
    private String reason;
    private String snapshotJson;
    private LocalDateTime createTime;
}
