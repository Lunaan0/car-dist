package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * App 门店工作台聚合数据。
 *
 * <p>金额统一使用分返回，避免服务端在展示层提前格式化导致精度和本地化口径不一致。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppStoreDashboardVO {

    private String storeName;
    private Long storeId;
    private Overview overview;
    private List<TrendItem> trends;
    private Todo todo;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Overview {
        private Integer orderCount;
        private Integer dealCount;
        private Long commissionCents;
        private Integer visitorCount;
        private Integer referralDealCount;
        private Integer newCustomerCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendItem {
        private String date;
        private Integer orderCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Todo {
        private Integer abnormalOrderCount;
        private Integer pendingCustomerCount;
        private Integer pendingWorkOrderCount;
        private Integer pendingReconciliationCount;
    }
}
