package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 财务冲正必须明确记录原因，不能通过删除台账规避历史追溯。 */
@Data
public class FinanceLedgerReverseDTO {

    @NotBlank(message = "冲正原因不能为空")
    @Size(max = 500, message = "冲正原因不能超过500个字符")
    private String reason;
}
