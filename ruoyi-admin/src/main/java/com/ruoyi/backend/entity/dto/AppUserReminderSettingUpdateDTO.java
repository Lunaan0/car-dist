package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "App 用户提醒设置更新参数")
public class AppUserReminderSettingUpdateDTO {

    @Min(value = 0, message = "月供提醒开关只能为0或1")
    @Max(value = 1, message = "月供提醒开关只能为0或1")
    @Schema(description = "月供还款提醒开关，0关闭，1开启", example = "1")
    private Integer monthlyPaymentEnabled;

    @Min(value = 0, message = "月供提前提醒天数不能小于0")
    @Max(value = 365, message = "月供提前提醒天数不能大于365")
    @Schema(description = "月供提前提醒天数", example = "5")
    private Integer monthlyPaymentDaysBefore;

    @Min(value = 0, message = "保养提醒开关只能为0或1")
    @Max(value = 1, message = "保养提醒开关只能为0或1")
    @Schema(description = "保养提醒开关，0关闭，1开启", example = "1")
    private Integer maintenanceEnabled;

    @Min(value = 0, message = "保养提前提醒公里数不能小于0")
    @Max(value = 100000, message = "保养提前提醒公里数不能大于100000")
    @Schema(description = "保养提前提醒公里数", example = "500")
    private Integer maintenanceKmBefore;

    @Min(value = 0, message = "保险提醒开关只能为0或1")
    @Max(value = 1, message = "保险提醒开关只能为0或1")
    @Schema(description = "保险到期提醒开关，0关闭，1开启", example = "1")
    private Integer insuranceEnabled;

    @Min(value = 0, message = "保险提前提醒天数不能小于0")
    @Max(value = 365, message = "保险提前提醒天数不能大于365")
    @Schema(description = "保险提前提醒天数", example = "14")
    private Integer insuranceDaysBefore;

    @Min(value = 0, message = "微信订阅提醒授权状态只能为0或1")
    @Max(value = 1, message = "微信订阅提醒授权状态只能为0或1")
    @Schema(description = "微信订阅提醒授权状态，0未授权，1已授权", example = "0")
    private Integer wxSubscribeEnabled;

    @Schema(description = "微信订阅模板ID列表")
    private List<String> wxTemplateIds;

    @Min(value = 0, message = "订单进度通知开关只能为0或1")
    @Max(value = 1, message = "订单进度通知开关只能为0或1")
    private Integer orderProgressNotificationEnabled;

    @Min(value = 0, message = "线索提醒开关只能为0或1")
    @Max(value = 1, message = "线索提醒开关只能为0或1")
    private Integer leadReminderEnabled;

    @Min(value = 0, message = "售后提醒开关只能为0或1")
    @Max(value = 1, message = "售后提醒开关只能为0或1")
    private Integer afterSaleReminderEnabled;

    @Min(value = 0, message = "佣金结算通知开关只能为0或1")
    @Max(value = 1, message = "佣金结算通知开关只能为0或1")
    private Integer commissionSettlementNotificationEnabled;

    @Min(value = 0, message = "业绩更新通知开关只能为0或1")
    @Max(value = 1, message = "业绩更新通知开关只能为0或1")
    private Integer performanceUpdateNotificationEnabled;

    @Min(value = 0, message = "系统公告开关只能为0或1")
    @Max(value = 1, message = "系统公告开关只能为0或1")
    private Integer systemAnnouncementEnabled;

    @Min(value = 0, message = "权益通知开关只能为0或1")
    @Max(value = 1, message = "权益通知开关只能为0或1")
    private Integer benefitNotificationEnabled;
}
