package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 财务确认、冲正等高风险动作的统一原因参数。 */
@Data
public class FinanceReasonDTO {
    @NotBlank(message = "操作原因不能为空")
    @Size(max = 500, message = "操作原因不能超过500个字符")
    private String reason;
}
