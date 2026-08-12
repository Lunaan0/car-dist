package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 业务员推广码页面所需的原始统计数据，金额统一使用分。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 业务员推广码与渠道统计数据")
public class AppPromotionOverviewVO {
    private String promotionCode;
    private List<PromotionLinkVO> links;
    private Long promotionVisits;
    private Long boundCustomerCount;
    private Long completedOrders;
    private Long expectedCommissionCents;
    private List<ChannelStatVO> channels;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PromotionLinkVO {
        private Long id;
        private String channel;
        private String linkToken;
        private String shareUrl;
        /** App 根据运行环境将 token 组装为小程序 scene 或 H5 分享链接。 */
        private String promotionCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChannelStatVO {
        private String channel;
        private Long visitCount;
        private Long completedOrderCount;
        private Long expectedCommissionCents;
    }
}
