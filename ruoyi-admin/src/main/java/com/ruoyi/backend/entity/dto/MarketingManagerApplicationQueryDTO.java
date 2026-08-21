package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 营销主管申请历史台账查询条件。 */
@Data
public class MarketingManagerApplicationQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String keyword;
    private Long companyId;
    private Long storeId;
    private String status;
    private Long approverId;
    /** 审核人姓名或系统账号，用于后台审计检索。 */
    private String approverKeyword;
    private String sourceType;
    private String appliedBegin;
    private String appliedEnd;
    private String reviewedBegin;
    private String reviewedEnd;
}
