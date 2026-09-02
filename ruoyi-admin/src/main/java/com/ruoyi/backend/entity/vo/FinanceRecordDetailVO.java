package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 财务结算/提现详情，包含完整台账关联，避免依赖当前列表分页。 */
@Data
public class FinanceRecordDetailVO {
    private String recordType;
    private Long recordId;
    private String recordNo;
    private String status;
    private String applicantName;
    private Long grossAmountCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private Long applyAmountCents;
    private String paymentVoucherNo;
    private FinanceSettlementVO settlement;
    private FinanceWithdrawalVO withdrawal;
    private List<FinanceLedgerVO> ledgers;
}
