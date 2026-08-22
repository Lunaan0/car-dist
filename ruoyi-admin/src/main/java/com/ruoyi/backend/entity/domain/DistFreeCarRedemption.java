package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 免费全款车申请、审核、核销和交付的完整审计记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_free_car_redemption")
public class DistFreeCarRedemption extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String applicationNo;
    private Long programId;
    private Long applicantUserId;
    private Long qualificationOrderId;
    /** 审核通过后创建的零金额赠车订单，不能复用车主取得资格时的购车订单。 */
    private Long giftOrderId;
    private Long selectedStoreId;
    private String selectedStoreName;
    private Integer targetCountSnapshot;
    private Long priceLimitCents;
    private String approvedVehicleModel;
    private String redemptionStatus;
    private String auditBy;
    private LocalDateTime auditTime;
    private String auditRemark;
    private String codeHash;
    private LocalDateTime codeExpireTime;
    private Long verifiedByUserId;
    private LocalDateTime verifiedTime;
    private String vin;
    private String deliveryProofObjectKey;
    private LocalDateTime deliveredTime;
}
