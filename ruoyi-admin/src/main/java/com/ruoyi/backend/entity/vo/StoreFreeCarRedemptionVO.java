package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** 门店端免费车申请列表数据，申请人主动提交的联系电话供门店回访。 */
@Data
@Builder
public class StoreFreeCarRedemptionVO {
    private Long id;
    private String applicationNo;
    private String applicantName;
    private String applicantPhone;
    private String status;
    private String statusText;
    private String reviewRemark;
    private Long subsidyCapCents;
    private Long orderId;
    private LocalDateTime createTime;
    private LocalDateTime auditTime;
    private LocalDateTime qualifiedTime;
    private LocalDateTime verifiedTime;
    private LocalDateTime deliveredTime;
    private Boolean canVerify;
    private Boolean canReview;
}
