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
@Schema(description = "App 用户提醒设置")
public class AppUserReminderSettingVO {

    @Schema(description = "记录ID", example = "1")
    private Long id;

    @Schema(description = "用户ID", example = "8")
    private Long userId;

    @Schema(description = "月供还款提醒开关，0关闭，1开启", example = "1")
    private Integer monthlyPaymentEnabled;

    @Schema(description = "月供还款提醒状态文案", example = "已开启")
    private String monthlyPaymentStatusText;

    @Schema(description = "月供提前提醒天数", example = "5")
    private Integer monthlyPaymentDaysBefore;

    @Schema(description = "保养提醒开关，0关闭，1开启", example = "1")
    private Integer maintenanceEnabled;

    @Schema(description = "保养提醒状态文案", example = "已开启")
    private String maintenanceStatusText;

    @Schema(description = "保养提前提醒公里数", example = "500")
    private Integer maintenanceKmBefore;

    @Schema(description = "保险到期提醒开关，0关闭，1开启", example = "1")
    private Integer insuranceEnabled;

    @Schema(description = "保险到期提醒状态文案", example = "已开启")
    private String insuranceStatusText;

    @Schema(description = "保险提前提醒天数", example = "14")
    private Integer insuranceDaysBefore;

    @Schema(description = "微信订阅提醒授权状态，0未授权，1已授权", example = "0")
    private Integer wxSubscribeEnabled;

    @Schema(description = "微信订阅提醒授权状态文案", example = "未授权")
    private String wxSubscribeStatusText;

    @Schema(description = "微信订阅模板ID列表")
    private List<String> wxTemplateIds;

    @Schema(description = "最近一次订阅授权时间")
    private LocalDateTime lastSubscribeTime;
}
