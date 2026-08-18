package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 贷款订单的金融业务档案。
 *
 * <p>订单价格快照仍归 {@code car_order_info} 所有；本表只维护审批、放款和经办过程，
 * 防止金融操作覆盖下单时的交易快照。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_finance_case")
public class CarFinanceCase extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private String status;
    private String institutionName;
    private String productName;
    /** 车主首次提交贷款申请时冻结的申请金额。 */
    private Long applicationAmountCents;
    private Long approvedAmountCents;
    private String reductionReason;
    private Double annualRate;
    private Integer totalPeriods;
    private Long monthlyPaymentCents;
    private LocalDate firstRepaymentDate;
    private LocalDateTime submittedTime;
    private LocalDateTime approvedTime;
    private String rejectionReason;
    private LocalDate expectedFundingDate;
    private LocalDate actualFundingDate;
    private LocalDateTime fundedTime;
    private Long fundedAmountCents;
    private Long actualMonthlyPaymentCents;
    private Integer actualTotalPeriods;
    private LocalDate actualFirstRepaymentDate;
    private Long handlerSysUserId;

    /** 冻结实际承接申请的银行通道及外部申请号，供回调、轮询和对账使用。 */
    private String bankProviderCode;
    private String bankApplicationNo;
    private String bankProviderStatus;
    private LocalDateTime bankLastSyncTime;
}
