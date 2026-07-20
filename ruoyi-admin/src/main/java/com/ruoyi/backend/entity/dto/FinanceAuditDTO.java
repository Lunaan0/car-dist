package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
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

    private String remark;
}
