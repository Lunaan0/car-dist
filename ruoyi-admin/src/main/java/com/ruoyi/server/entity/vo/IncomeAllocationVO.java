package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

@Data
public class IncomeAllocationVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private String sourceType;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private Long storeId;
    private String roleLevel;
    private String benefitType;
    private Long defaultAmountCents;
    private Long adjustedAmountCents;
    private String allocationStatus;
    private String visibilityScope;
    private String settlementMode;
    private LocalDateTime eligibleTime;
    private Long batchId;
    private Long ledgerId;
    private String ruleVersion;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
    private Date createTime;
    /** 待生效归属的阻塞原因编码，由前端按当前语言转换为展示文案。 */
    private List<String> activationBlockerCodes;
    /** 当前来源事实是否允许发起一次安全的重新校验。 */
    private Boolean canActivateImmediately;
}
