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

    @Schema(description = "Repayment bank or financial institution", example = "Suzhou Bank")
    private String repaymentBank;

    @Schema(description = "Loan amount in cents", example = "15184000")
    private Long loanAmountCents;

    @Schema(description = "Loan amount display text", example = "\u00a5151,840")
    private String loanAmountText;

    @Schema(description = "Monthly repayment amount in cents", example = "328000")
    private Long monthlyPaymentCents;

    @Schema(description = "Monthly repayment display text", example = "\u00a53,280")
    private String monthlyPaymentText;

    @Schema(description = "Total repayment periods", example = "36")
    private Integer totalPeriods;

    @Schema(description = "Paid periods", example = "4")
    private Integer paidPeriods;

    @Schema(description = "Remaining periods", example = "32")
    private Integer remainingPeriods;

    @Schema(description = "Remaining principal in cents", example = "10496000")
    private Long remainingPrincipalCents;

    @Schema(description = "Remaining principal display text", example = "\u00a5104,960")
    private String remainingPrincipalText;

    @Schema(description = "Repayment status", example = "repaying")
    private String repaymentStatus;

    @Schema(description = "Repayment status display text", example = "\u8fd8\u6b3e\u4e2d")
    private String repaymentStatusText;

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
        @Schema(description = "Total discount display text", example = "\u00a59,840")
        private String totalDiscountText;
        @Schema(description = "Discounted period count", example = "3")
        private Integer discountedPeriods;
        @Schema(description = "Optional tip text")
        private String tipText;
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
        @Schema(description = "Period status display text", example = "\u5df2\u8fd8\u6b3e")
        private String statusText;
        @Schema(description = "Whether this period has referral discount", example = "true")
        private Boolean discounted;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Recent repayment record")
    public static class RecentRecordVO {
        @Schema(description = "Period number", example = "1")
        private Integer periodNo;
        @Schema(description = "Due date")
        private LocalDate dueDate;
        @Schema(description = "Due date display text", example = "2024\u5e744\u670828\u65e5")
        private String dueDateText;
        @Schema(description = "Due amount in cents", example = "328000")
        private Long dueAmountCents;
        @Schema(description = "Due amount display text", example = "\u00a53,280")
        private String dueAmountText;
        @Schema(description = "Discount in cents", example = "328000")
        private Long discountCents;
        @Schema(description = "Discount display text", example = "\u00a53,280")
        private String discountText;
        @Schema(description = "Paid time")
        private LocalDateTime paidTime;
        @Schema(description = "Record status", example = "paid")
        private String status;
        @Schema(description = "Record status display text", example = "\u8f6c\u4ecb\u7ecd\u5956\u52b1\u62b5\u6263")
        private String statusText;
    }
}
