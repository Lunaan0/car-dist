package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;

/** 总部权益发放台账管理视图。 */
@Data
public class DistEquityGrantVO {
    private Long id;
    private String grantNo;
    private String batchNo;
    private Long targetUserId;
    private Integer targetLevel;
    private String targetRoleType;
    private String targetName;
    private String targetUsername;
    private String targetPhone;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Long storeId;
    private String storeName;
    private BigDecimal equityAmount;
    private BigDecimal optionAmount;
    private BigDecimal shareQuantity;
    private LocalDate effectiveDate;
    private Integer lockMonths;
    private LocalDate unlockDate;
    private String payoutCondition;
    private String officialNotice;
    private String grantStatus;
    private String revokeReason;
    private String revokedBy;
    private LocalDateTime revokedTime;
    private String grantSubject;
    private String grantedBy;
    private String supplementaryRemark;
    private String remark;
    private Date createTime;
}
