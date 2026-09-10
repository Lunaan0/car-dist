package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 财务单据审核参数。
 *
 * <p>结算单和提现单共用动作、备注等基础字段；付款凭证字段仅用于提现登记付款，
 * 税额调整字段仅用于结算核税确认，避免两条资金流程混用同一业务语义。</p>
 */
@Data
public class FinanceAuditDTO {

    @NotBlank(message = "审核操作不能为空")
    private String action;

    @Size(max = 500, message = "审核备注不能超过500个字符")
    private String remark;

    @Size(max = 64, message = "付款凭证号不能超过64个字符")
    private String paymentVoucherNo;

    @Size(max = 32, message = "付款渠道不能超过32个字符")
    private String paymentChannel;

    /** 税额人工修正值，单位分；正数补扣、负数减扣，仅在确认结算时生效。 */
    private Long taxAdjustmentCents;

    @Size(max = 500, message = "税额调整原因不能超过500个字符")
    private String taxAdjustmentReason;
}
