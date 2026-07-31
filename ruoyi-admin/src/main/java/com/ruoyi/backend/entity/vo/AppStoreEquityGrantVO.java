package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;

/**
 * 门店负责人在 App 端可查看的权益发放记录。
 *
 * <p>发放记录只展示权益业务本身的快照与状态，不暴露目标账号、手机号、门店主键、
 * 撤销操作人等内部关联和审计字段。</p>
 */
@Data
@Builder
public class AppStoreEquityGrantVO {

    private Long id;
    private String grantNo;
    private String batchNo;
    private Integer targetLevel;
    private String targetRoleType;
    private String targetName;
    private String provinceName;
    private String cityName;
    private String districtName;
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
    private String grantSubject;
    private String supplementaryRemark;
    private Date createTime;
}
