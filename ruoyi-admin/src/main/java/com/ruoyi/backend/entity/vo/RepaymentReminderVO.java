package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 金融后台还款提醒列表的原始业务数据。 */
@Data
public class RepaymentReminderVO {
    private Long repaymentRecordId;
    private Long financeCaseId;
    private Long orderId;
    private String orderNo;
    private Long customerUserId;
    private String customerName;
    private String modelName;
    private String variantName;
    private Integer carStatusCode;
    private String repaymentRecipientType;
    private String financeCaseStatus;
    private Integer periodNo;
    private LocalDate dueDate;
    private Long dueAmountCents;
    private Long actualPaidCents;
    private String status;
    private String overdueReason;
    private Long overdueMarkedBy;
    private LocalDateTime overdueMarkedTime;
    private Integer reminderCount;
    private LocalDateTime lastReminderTime;
    private Integer version;
    private String lastDispatchStatus;
    private Boolean lastSmsAttempted;
    private Boolean lastSmsSuccess;

    /**
     * 应还日与当前日期的自然日差。正数表示尚未到期，0 表示今日应还，负数表示已过应还日；
     * 页面据此展示剩余天数，后端不返回拼接后的提示文案。
     */
    private Integer daysUntilDue;

    /** 最近一次人工提醒使用的通知场景编码，用于区分到期提醒和逾期提醒。 */
    private String lastReminderSceneCode;

    /**
     * 当前工作台应优先关注该期次的原始分类。前端据此决定标签、禁用说明和汇总文案，
     * 后端不拼接展示文案，避免不同终端出现不一致的业务解释。
     */
    private String attentionType;

    /** 该订单已被人工确认逾期但尚未结清的期次数。 */
    private Integer overduePeriodCount;

    /** 该订单应还日已过但仍待人工确认逾期的期次数。 */
    private Integer pendingOverduePeriodCount;

    /** 该订单所有待还或已逾期期次的数量。 */
    private Integer remainingUnpaidPeriodCount;

    /**
     * 应还日已过且尚未结清的累计应还金额，单位分。显式逾期和待人工确认逾期都计入，
     * 以便金融人员在只展示一个当前期次时仍能了解整体欠款规模。
     */
    private Long pastDueOutstandingAmountCents;
}
