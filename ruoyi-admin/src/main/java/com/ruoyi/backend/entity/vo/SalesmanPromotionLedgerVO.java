package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 业务员拓客成交台账原始查询结果，金额单位均为分。 */
@Data
public class SalesmanPromotionLedgerVO {

    private Long transactionOrderCount;
    private Long transactionCustomerCount;
    private Long transactionAmountCents;
    private Long directRewardCents;
    private Long pendingRewardCents;
    private Long withdrawableRewardCents;
    private Long settledRewardCents;
    private long total;
    private long pages;
    private long current;
    private long size;
    private List<String> carModelOptions;
    private List<Record> records;

    @Data
    public static class Record {
        private Long leadId;
        private Long orderId;
        private String customerName;
        private String customerPhone;
        private String carModelName;
        private String orderNo;
        private Long transactionAmountCents;
        private Long directRewardCents;
        private Long pendingRewardCents;
        private Long withdrawableRewardCents;
        private Long settledRewardCents;
        private String rewardSettleStatus;
        private LocalDateTime transactionTime;
        private Long attributionSalesmanId;
        private String attributionSalesmanName;
        private String attributionChannel;
        private LocalDateTime attributionTime;
    }

    @Data
    public static class Detail {
        private Record record;
        private List<FollowLog> followLogs;
    }

    @Data
    public static class FollowLog {
        private Long id;
        private Long leadId;
        private String followMethod;
        private String followContent;
        private String followResult;
        private LocalDateTime followedAt;
    }
}
