package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;

/** App 门店和区域代理共用的组织仪表盘。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppOrganizationDashboardVO {

    private String roleType;
    private String scopeName;
    private OverviewVO overview;
    private List<OrganizationItemVO> organizations;
    private List<OrderItemVO> recentOrders;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverviewVO {
        private Integer memberCount;
        private Integer storeCount;
        private Integer orderCount;
        private Integer completedOrderCount;
        private Long salesAmountCents;
        private Long incomeAmountCents;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationItemVO {
        private Long userId;
        private String name;
        private String roleType;
        private String regionName;
        private Boolean disabled;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemVO {
        private Long orderId;
        private String orderNo;
        private String status;
        private Long amountCents;
        private Date createTime;
    }
}
