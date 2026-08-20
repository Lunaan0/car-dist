package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 营销主管申请驳回参数。 */
@Data
public class MarketingManagerAdminReviewDTO {

    @NotBlank(message = "请填写驳回原因")
    @Size(max = 500, message = "驳回原因不能超过500个字符")
    private String reason;
}
