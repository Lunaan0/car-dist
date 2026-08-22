package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "车主转介绍奖励有效金额")
public class OwnerReferralRewardRuleVO {

    @Schema(description = "后台配置开关是否启用")
    private Boolean ownerReferralEnabled;

    @Schema(description = "是否正在使用后台配置金额")
    private Boolean configApplied;

    @Schema(description = "下单奖励，单位分")
    private Long referralOrderRewardCents;

    @Schema(description = "交付奖励，单位分")
    private Long referralDeliveryRewardCents;

    @Schema(description = "单车总奖励，单位分")
    private Long referralSingleTotalRewardCents;

    @Schema(description = "推荐门店奖励，单位分")
    private Long referralStoreRewardCents;

    /** 免费车达标台数。 */
    private Integer freeCarTargetCount;

    /** 免费车补贴上限，单位分。 */
    private Long freeCarPriceLimitCents;

    /** 最低提现金额，单位分。 */
    private Long withdrawThresholdCents;
}
