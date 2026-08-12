package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 成交车主生命周期展示数据。
 *
 * <p>这个 VO 只返回展示所需的快照字段，不把订单内部归属 ID、身份证号或 VIN
 * 暴露给业务员端。各类记录按客户一次性聚合，前端可以在同一个页面切换查看。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesmanCustomerLifecycleVO {

    private CustomerVO customer;
    private VehicleVO vehicle;
    private SummaryVO summary;
    private ReferralSummaryVO referrals;
    private List<PurchaseRecordVO> purchases;
    private List<MaintenanceRecordVO> maintenance;
    private List<InsuranceRecordVO> insurance;
    private List<OrderRecordVO> accessories;
    private List<AfterSaleRecordVO> afterSale;
    private List<ChargingRecordVO> charging;
    private List<AppOrderRepaymentDetailVO> loans;
    private List<TimelineItemVO> timeline;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CustomerVO {
        private Long leadId;
        private Long userId;
        private Long storeId;
        private String name;
        private String phone;
        private String avatar;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VehicleVO {
        private Long orderId;
        private String orderNo;
        private String modelName;
        private String variantName;
        private String brand;
        private String image;
        private String orderStatus;
        private LocalDate purchaseDate;
        private LocalDateTime paidTime;
        private LocalDateTime deliveredTime;
        private Long totalAmountCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryVO {
        private Integer purchaseCount;
        private Integer maintenanceCount;
        private Integer insuranceCount;
        private Integer accessoryCount;
        private Integer afterSaleCount;
        private Integer chargingCount;
        private Integer loanCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReferralSummaryVO {
        private Integer customerCount;
        private Integer orderCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PurchaseRecordVO {
        private Long orderId;
        private String orderNo;
        private String modelName;
        private String variantName;
        private String orderStatus;
        private String paymentType;
        private LocalDate purchaseDate;
        private LocalDateTime paidTime;
        private LocalDateTime deliveredTime;
        private Long totalAmountCents;
        private LocalDateTime occurredAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MaintenanceRecordVO {
        private Long id;
        private String orderNo;
        private String orderStatus;
        private String payStatus;
        private LocalDate appointmentDate;
        private String appointmentTime;
        private LocalDateTime finishTime;
        private BigDecimal totalAmount;
        private LocalDateTime occurredAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InsuranceRecordVO {
        private Long id;
        private Long orderId;
        private String policyNo;
        private String insurerName;
        private String productName;
        private String insuranceType;
        private String status;
        private LocalDate effectiveDate;
        private LocalDate expiryDate;
        private Long premiumCents;
        private String payStatus;
        private LocalDateTime paidTime;
        private LocalDateTime occurredAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderRecordVO {
        private Long id;
        private String orderNo;
        private String orderStatus;
        private BigDecimal totalAmount;
        private LocalDateTime paidAt;
        private LocalDateTime completedAt;
        private LocalDateTime occurredAt;
        private String title;
        private String detail;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AfterSaleRecordVO {
        private Long id;
        private String type;
        private String orderNo;
        private String caseNo;
        private String title;
        private String status;
        private String priority;
        private BigDecimal totalAmount;
        private LocalDateTime occurredAt;
        private LocalDateTime closedTime;
        private String detail;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChargingRecordVO {
        private Long id;
        private String orderNo;
        private String orderStatus;
        private String payStatus;
        private Long stationId;
        private Long pileId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer durationMin;
        private BigDecimal electricityKwh;
        private BigDecimal totalAmount;
        private LocalDateTime occurredAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimelineItemVO {
        private String type;
        private String title;
        private String subtitle;
        private String status;
        private LocalDateTime occurredAt;
    }
}
