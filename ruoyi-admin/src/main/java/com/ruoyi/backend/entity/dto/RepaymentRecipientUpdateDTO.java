package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** 修改贷款档案的实际月供收款方。 */
@Data
public class RepaymentRecipientUpdateDTO {
    @NotBlank(message = "还款对象不能为空")
    @Pattern(regexp = "^(bank|company)$", message = "还款对象仅支持 bank 或 company")
    private String repaymentRecipientType;
}
