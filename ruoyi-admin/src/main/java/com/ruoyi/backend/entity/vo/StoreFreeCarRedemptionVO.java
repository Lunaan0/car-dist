package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** 门店端免费车申请列表数据，手机号只返回脱敏值。 */
@Data
@Builder
public class StoreFreeCarRedemptionVO {
    private Long id;
    private String applicationNo;
    private String applicantName;
    private String applicantPhone;
    private String status;
    private String statusText;
    private String approvedVehicleModel;
    private LocalDateTime createTime;
    private LocalDateTime auditTime;
    private LocalDateTime verifiedTime;
    private LocalDateTime deliveredTime;
    private Boolean canVerify;
    private Boolean canDeliver;
}
