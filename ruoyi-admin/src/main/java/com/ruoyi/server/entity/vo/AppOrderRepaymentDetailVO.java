package com.ruoyi.server.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App monthly repayment detail")
public class AppOrderRepaymentDetailVO {

    @Schema(description = "Order ID", example = "103")
    private Long orderId;

    @Schema(description = "Order number", example = "DD20260703000001")
    private String orderNo;

    @Schema(description = "Vehicle model name", example = "星澜 S7")
    private String modelName;

    @Schema(description = "Vehicle variant name", example = "智驾 Pro")
    private String variantName;

    @Schema(description = "Payment type code", example = "loan")
    private String paymentType;

    @Schema(description = "Raw repayment recipient type: bank/company", example = "company")
    private String repaymentRecipientType;

    @Schema(description = "Repayment bank or financial institution", example = "Suzhou Bank")
    private String repaymentBank;

    @Schema(description = "Loan amount in cents", example = "15184000")
    private Long loanAmountCents;

    @Schema(description = "Monthly repayment amount in cents", example = "328000")
    private Long monthlyPaymentCents;

    @Schema(description = "Total repayment periods", example = "36")
    private Integer totalPeriods;

    @Schema(description = "Paid periods", example = "4")
    private Integer paidPeriods;

    @Schema(description = "Remaining periods", example = "32")
    private Integer remainingPeriods;

    @Schema(description = "Remaining principal in cents", example = "10496000")
    private Long remainingPrincipalCents;

    @Schema(description = "Repayment status", example = "repaying")
    private String repaymentStatus;

    @Schema(description = "Next unpaid repayment")
    private NextRepaymentVO nextRepayment;

    @Schema(description = "In-app repayment reminder; never represents SMS, WeChat or system push")
    private ReminderVO reminder;

    @Schema(description = "Bank repayment guidance")
    private RepaymentGuideVO repaymentGuide;

    @Schema(description = "Discount summary")
    private DiscountSummaryVO discountSummary;

    @ArraySchema(schema = @Schema(description = "Period progress item", implementation = ProgressItemVO.class))
    private List<ProgressItemVO> progressList;

    /** 兼容既有接口字段名；页面现在展示该贷款的全部期次记录，不再只保留最近十二期。 */
    @ArraySchema(schema = @Schema(description = "全部还款期次记录", implementation = RecentRecordVO.class))
    private List<RecentRecordVO> recentRecords;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Monthly repayment discount summary")
    public static class DiscountSummaryVO {
        @Schema(description = "Total discount in cents", example = "984000")
        private Long totalDiscountCents;
        @Schema(description = "Discounted period count", example = "3")
        private Integer discountedPeriods;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Monthly repayment progress item")
    public static class ProgressItemVO {
        @Schema(description = "Period number", example = "1")
        private Integer periodNo;
        @Schema(description = "Period status", example = "paid")
        private String status;
        @Schema(description = "Whether this period has referral discount", example = "true")
        private Boolean discounted;
        private LocalDate dueDate;
        private Long dueAmountCents;
        private Long companyPaymentCents;
        private Long ownerPaymentCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "还款期次记录")
    public static class RecentRecordVO {
        @Schema(description = "Repayment record ID, used by finance reconciliation; the App does not initiate repayment", example = "1001")
        private Long id;
        @Schema(description = "Period number", example = "1")
        private Integer periodNo;
        @Schema(description = "Due date")
        private LocalDate dueDate;
        @Schema(description = "Due amount in cents", example = "328000")
        private Long dueAmountCents;
        @Schema(description = "Discount in cents", example = "328000")
        private Long discountCents;
        @Schema(description = "Actual amount confirmed from the bank receipt, in cents", example = "328000")
        private Long actualPaidCents;
        @Schema(description = "Paid time")
        private LocalDateTime paidTime;
        @Schema(description = "Record status", example = "paid")
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NextRepaymentVO {
        private Long repaymentRecordId;
        private Integer periodNo;
        private LocalDate dueDate;
        private Long dueAmountCents;
        private Long companyPaymentCents;
        private Long ownerPaymentCents;
        @Schema(description = "unpaid/due_soon/due_today/overdue/company_payment_processing/paid")
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReminderVO {
        private Boolean enabled;
        private Integer daysBefore;
        @Schema(description = "Signed days from today to the next due date")
        private Long daysUntilDue;
        @Schema(description = "Whether overdue was explicitly confirmed by finance staff")
        private Boolean manuallyMarkedOverdue;
        @Schema(description = "none/off/due_soon/due_today/overdue/company_payment_processing/settlement_processing")
        private String code;
        private String title;
        private String message;
        @Schema(description = "none/warning/danger/info/success")
        private String tone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RepaymentGuideVO {
        @Schema(description = "Raw repayment recipient mode: BANK/COMPANY")
        private String mode;
        private Boolean canPayInApp;
        private String institutionName;
        private String financeContactName;
        private String financeContactPhone;
        private String description;
    }
}
