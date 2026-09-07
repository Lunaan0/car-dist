package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 业务员营业数据的原始计算结果。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "业务员营业数据")
public class SalesmanBusinessDataVO {

    @Schema(description = "统计开始日期")
    private LocalDate startDate;

    @Schema(description = "统计结束日期")
    private LocalDate endDate;

    @Schema(description = "成交总金额，单位分")
    private Long transactionAmountCents;

    @Schema(description = "成交订单数")
    private Long transactionOrderCount;

    @Schema(description = "成交客户数，按客户用户 ID 去重")
    private Long transactionCustomerCount;

    @Schema(description = "已冻结佣金总额，单位分")
    private Long commissionAmountCents;

    @Schema(description = "按业务类型聚合的原始统计值")
    private List<BusinessTypeStatisticsVO> businessTypeStatistics;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "单一业务类型的成交统计")
    public static class BusinessTypeStatisticsVO {
        @Schema(description = "业务类型：new_car、insurance、accessory、customer_referral、charging 或 after_sale")
        private String businessType;

        @Schema(description = "成交金额，单位分")
        private Long transactionAmountCents;

        @Schema(description = "成交订单数")
        private Long transactionOrderCount;

        @Schema(description = "成交客户数，按客户用户 ID 去重")
        private Long transactionCustomerCount;

        @Schema(description = "已冻结佣金，单位分")
        private Long commissionAmountCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "业务员营业订单明细")
    public static class BusinessDetailVO {
        @Schema(description = "收益台账主键 ID，用于明细稳定分页和客户端列表唯一标识")
        private Long ledgerId;

        @Schema(description = "业务类型：new_car、insurance、accessory、customer_referral、charging 或 after_sale")
        private String businessType;

        @Schema(description = "业务主键 ID")
        private Long businessId;

        @Schema(description = "订单编号")
        private String orderNo;

        @Schema(description = "客户用户 ID")
        private Long customerUserId;

        @Schema(description = "业务金额，单位分；客户转介绍为已落账的固定奖励金额，不表示订单成交额")
        private Long transactionAmountCents;

        @Schema(description = "结算时按分佣比例计算并冻结的佣金，单位分")
        private Long commissionAmountCents;

        @Schema(description = "结算时冻结的分佣比例；客户转介绍固定奖励时为空")
        private String commissionRatePercent;

        @Schema(description = "原始收益台账状态值")
        private Object orderStatus;

        @Schema(description = "台账发生时间，即佣金或固定奖励被确认并写入台账的时间")
        private LocalDateTime transactionTime;
    }
}
