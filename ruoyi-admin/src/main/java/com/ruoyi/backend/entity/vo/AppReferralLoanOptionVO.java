package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@Data
@Builder
@Schema(description = "车主推荐权益可选贷款车辆原始数据")
public class AppReferralLoanOptionVO {
    private Long orderId;
    private String orderNo;
    private String vehicleName;
    private String institutionName;
    private Long monthlyPaymentCents;
    private Integer remainingPeriods;
    private LocalDate nextDueDate;
    private Long remainingPrincipalCents;
}
