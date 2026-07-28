package com.ruoyi.backend.entity.vo;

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

    @Schema(description = "Discount summary")
    private DiscountSummaryVO discountSummary;

    @ArraySchema(schema = @Schema(description = "Period progress item", implementation = ProgressItemVO.class))
    private List<ProgressItemVO> progressList;

    @ArraySchema(schema = @Schema(description = "Recent repayment record", implementation = RecentRecordVO.class))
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
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Recent repayment record")
    public static class RecentRecordVO {
        @Schema(description = "Repayment record ID, used to initiate payment", example = "1001")
        private Long id;
        @Schema(description = "Period number", example = "1")
        private Integer periodNo;
        @Schema(description = "Due date")
        private LocalDate dueDate;
        @Schema(description = "Due amount in cents", example = "328000")
        private Long dueAmountCents;
        @Schema(description = "Discount in cents", example = "328000")
        private Long discountCents;
        @Schema(description = "Paid time")
        private LocalDateTime paidTime;
        @Schema(description = "Record status", example = "paid")
        private String status;
    }
}
