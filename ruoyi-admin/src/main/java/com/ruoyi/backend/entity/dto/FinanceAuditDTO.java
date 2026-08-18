package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 财务单据审核参数。
 *
 * <p>结算单和提现单的审核入口都只接收“动作 + 备注”，字段含义和校验规则完全一致，
 * 因此共用一个请求对象，避免为每种财务单据复制无独立业务含义的 DTO。</p>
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
