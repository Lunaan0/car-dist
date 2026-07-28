package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 用户提醒设置表
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_user_reminder_setting")
public class DistUserReminderSetting implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * dist_user.id
     */
    private Long userId;

    /**
     * 月供还款提醒开关:0关,1开
     */
    private Integer monthlyPaymentEnabled;

    /**
     * 月供提前提醒天数
     */
    private Integer monthlyPaymentDaysBefore;

    /**
     * 保养里程提醒开关:0关,1开
     */
    private Integer maintenanceEnabled;

    /**
     * 保养提前提醒公里数
     */
    private Integer maintenanceKmBefore;

    /**
     * 车险到期提醒开关:0关,1开
     */
    private Integer insuranceEnabled;

    /**
     * 车险提前提醒天数
     */
    private Integer insuranceDaysBefore;

    /**
     * 微信订阅提醒授权状态:0未授权,1已授权
     */
    private Integer wxSubscribeEnabled;

    /**
     * 微信订阅消息模板ID，多个逗号分隔
     */
    private String wxTemplateIds;

    /**
     * 订阅授权产生时的发送模式。mock 授权只能用于开发演练，切换到 wechat 后必须重新取得用户真实授权。
     */
    private String wxSubscribeMode;

    /**
     * 最近订阅授权时间
     */
    private LocalDateTime lastSubscribeTime;

    /** 业务员订单进度通知开关:0关,1开 */
    private Integer orderProgressNotificationEnabled;

    /** 业务员线索提醒开关:0关,1开 */
    private Integer leadReminderEnabled;

    /** 业务员售后提醒开关:0关,1开 */
    private Integer afterSaleReminderEnabled;

    /** 业务员佣金结算通知开关:0关,1开 */
    private Integer commissionSettlementNotificationEnabled;

    /** 业务员业绩更新通知开关:0关,1开 */
    private Integer performanceUpdateNotificationEnabled;

    /** 系统公告通知开关:0关,1开 */
    private Integer systemAnnouncementEnabled;

    /** 权益通知开关:0关,1开 */
    private Integer benefitNotificationEnabled;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.UPDATE)
    private LocalDateTime updateTime;


}
