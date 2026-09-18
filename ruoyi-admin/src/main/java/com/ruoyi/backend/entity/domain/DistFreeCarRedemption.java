package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 免费全款车申请、门店审核、核销资格和购车订单绑定记录。 */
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
    /** 用户取得资格后自主创建的免费全款车订单。 */
    private Long giftOrderId;
    private Long selectedStoreId;
    private String selectedStoreName;
    private Integer targetCountSnapshot;
    /** 门店核销成功时冻结的补贴上限；申请、审核阶段保持为空。 */
    private Long priceLimitCents;
    private String applicantName;
    private String applicantPhone;
    private String redemptionStatus;
    /** 门店审核人，关联 dist_user.id。 */
    private Long storeReviewByUserId;
    private LocalDateTime storeReviewTime;
    private String storeReviewRemark;
    private String auditBy;
    private LocalDateTime auditTime;
    private String auditRemark;
    private String codeHash;
    private LocalDateTime codeExpireTime;
    private Long verifiedByUserId;
    private LocalDateTime verifiedTime;
    /** 资格核销成功并可下单的时间。 */
    private LocalDateTime qualifiedTime;
    /** 企宗购车合同签署后资格正式消耗。 */
    private LocalDateTime consumedTime;
    /** 状态条件更新之外的显式业务版本，供前端刷新判断。 */
    private Integer revision;
    private String vin;
    private String deliveryProofObjectKey;
    private LocalDateTime deliveredTime;
}
