package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 金融部审核月供抵扣或整车结清申请。 */
@Data
public class ReferralBenefitReviewDTO {
    @NotNull(message = "审核结果不能为空")
    private Boolean approved;

    @Size(max = 500, message = "驳回原因不能超过500个字符")
    private String rejectReason;
}
