package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 创建结算单/提现申请的幂等解析结果。 */
@Data
public class FinanceRecordResolutionVO {
    private String action;
    private String recordType;
    private Long recordId;
    private String recordNo;
    private String status;
    private List<Long> ledgerIds;
}
