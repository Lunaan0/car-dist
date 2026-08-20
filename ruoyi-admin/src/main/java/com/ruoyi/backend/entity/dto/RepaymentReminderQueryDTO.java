package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.time.LocalDate;

/** 金融部人工还款提醒列表查询条件。 */
@Data
public class RepaymentReminderQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String orderNo;
    private String customerName;

    @Pattern(regexp = "^(bank|company)?$", message = "还款对象仅支持 bank 或 company")
    private String repaymentRecipientType;

    @Pattern(regexp = "^(active|unpaid|overdue|paid|closed)?$", message = "期次状态不正确")
    private String status;

    private LocalDate dueDateStart;
    private LocalDate dueDateEnd;
}
