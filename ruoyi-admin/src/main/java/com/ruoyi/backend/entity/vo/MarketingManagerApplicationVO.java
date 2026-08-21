package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 管理端营销主管申请台账行及详情事实。 */
@Data
public class MarketingManagerApplicationVO {
    private Long id;
    private Long userId;
    private String applicantName;
    private String username;
    private String phone;
    private String baseRole;
    private Long companyId;
    private String companyName;
    private Long storeId;
    private String storeName;
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private String applicationStatus;
    private Long approverId;
    private String approverName;
    private LocalDateTime appliedAt;
    private LocalDateTime reviewedAt;
    private String rejectReason;
    private Long contractRecordId;
    private String contractNo;
    private String contractStatus;
    private LocalDateTime contractSignedAt;
    private LocalDateTime effectiveAt;
    private String sourceType;
}
