package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 营销主管申请后台列表项；手机号仅返回脱敏展示值。 */
@Data
public class MarketingManagerAdminVO {

    private Long userId;
    private String realName;
    private String username;
    private String phone;
    private String baseRole;
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private Long companyId;
    private String companyName;
    private Long storeId;
    private String storeName;
    private LocalDateTime applyTime;
    private String status;
    private LocalDateTime approvedAt;
    private Long approverId;
    private String approverName;
    private String rejectReason;
    private Long contractRecordId;
    private String contractNo;
    private String contractStatus;
    private LocalDateTime contractSignedAt;
}
