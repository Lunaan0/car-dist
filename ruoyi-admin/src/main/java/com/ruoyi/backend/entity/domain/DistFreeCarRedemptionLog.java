package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 免费车申请、审核、验码与交付的追加式审计日志。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_free_car_redemption_log")
public class DistFreeCarRedemptionLog extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long redemptionId;
    private String action;
    private String beforeStatus;
    private String afterStatus;
    private Long operatorUserId;
    private String operatorName;
    private String detail;
}
