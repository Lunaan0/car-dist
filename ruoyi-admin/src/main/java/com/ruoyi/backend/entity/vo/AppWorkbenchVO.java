package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 业务员工作台首页聚合数据")
public class AppWorkbenchVO {

    @Schema(description = "数据刷新时间")
    private LocalDateTime refreshTime;

    @Schema(description = "今日业务总览")
    private OverviewVO overview;

    @Schema(description = "待办提醒")
    private ReminderSectionVO reminderSection;

    @Schema(description = "快捷入口")
    private List<ShortcutVO> shortcuts;

    @Schema(description = "最新动态")
    private List<ActivityVO> latestActivities;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "今日业务总览")
    public static class OverviewVO {
        @Schema(description = "今日业绩，单位分", example = "12860000")
        private Long todayPerformanceCents;

        @Schema(description = "今日业绩展示文案", example = "128600.00")
        private String todayPerformanceText;

        @Schema(description = "今日目标金额，单位分，可为空")
        private Long targetPerformanceCents;

        @Schema(description = "待跟进线索数", example = "23")
        private Integer pendingLeadCount;

        @Schema(description = "待处理订单数", example = "18")
        private Integer pendingOrderCount;

        @Schema(description = "售后待办数", example = "7")
        private Integer afterSaleTodoCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "待办提醒区域")
    public static class ReminderSectionVO {
        @Schema(description = "全部待办数量", example = "16")
        private Integer totalCount;

        @Schema(description = "提醒卡片列表")
        private List<ReminderCardVO> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "提醒卡片")
    public static class ReminderCardVO {
        @Schema(description = "提醒编码", example = "monthly_payment")
        private String code;

        @Schema(description = "标题", example = "月供即将到期")
        private String title;

        @Schema(description = "数量", example = "5")
        private Integer count;

        @Schema(description = "阈值说明", example = "7日内到期")
        private String windowText;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "快捷入口")
    public static class ShortcutVO {
        @Schema(description = "入口编码", example = "lead_manage")
        private String code;

        @Schema(description = "入口标题", example = "线索管理")
        private String title;

        @Schema(description = "入口副标题", example = "线索跟进")
        private String subtitle;

        @Schema(description = "角标数量", example = "23")
        private Integer badgeCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "最新动态项")
    public static class ActivityVO {
        @Schema(description = "动态类型", example = "car_order")
        private String type;

        @Schema(description = "标题", example = "新订单已创建")
        private String title;

        @Schema(description = "副标题", example = "客户张先生的订单")
        private String subtitle;

        @Schema(description = "状态编码", example = "pending")
        private String status;

        @Schema(description = "状态文案", example = "待处理")
        private String statusText;

        @Schema(description = "业务主键ID", example = "10001")
        private Long businessId;

        @Schema(description = "发生时间")
        private LocalDateTime actionTime;

        @Schema(description = "发生时间文案", example = "10:28")
        private String actionTimeText;
    }
}
