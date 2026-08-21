package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 已生效营销主管名册行。 */
@Data
public class MarketingManagerRosterVO {
    private Long userId;
    private String realName;
    private String username;
    private String phone;
    private String baseRole;
    private Long companyId;
    private String companyName;
    private Long storeId;
    private String storeName;
    private LocalDateTime effectiveAt;
    private LocalDateTime employmentApprovedAt;
    private Long contractRecordId;
    private String contractNo;
    private String contractStatus;
    private LocalDateTime contractSignedAt;
    private Integer directTeamCount;
    private Integer teamTotalCount;
    private Long managerBonusTotalCents;
}
