package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistLoanSettlementCase;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.entity.vo.AppUserReminderSettingVO;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 贷款页面内提醒策略。外部通知不在本策略范围内；传入日期便于稳定测试边界状态。
 */
@Component
public class RepaymentReminderPolicy {

    static final int DEFAULT_REMINDER_DAYS = 5;

    public AppOrderRepaymentDetailVO.ReminderVO build(
            AppOrderRepaymentDetailVO.NextRepaymentVO next,
            AppUserReminderSettingVO setting,
            DistLoanSettlementCase settlementCase,
            LocalDate today,
            String repaymentRecipientType) {
        boolean enabled = setting == null || Integer.valueOf(1).equals(setting.getMonthlyPaymentEnabled());
        int daysBefore = setting != null && setting.getMonthlyPaymentDaysBefore() != null
            ? setting.getMonthlyPaymentDaysBefore() : DEFAULT_REMINDER_DAYS;

        // 结清和公司代还属于业务处理状态，即使用户关闭“到期提醒”也必须继续展示。
        if (settlementCase != null) {
            String message = "quoted".equals(settlementCase.getSettlementStatus())
                ? "金融部已录入银行结清报价，正在付款并登记结清凭证"
                : "已达到贷款结清里程碑，金融部正在获取银行结清报价";
            return reminder(enabled, daysBefore, null, false,
                "settlement_processing", "贷款结清处理中", message, "info");
        }
        if (next == null) {
            return reminder(enabled, daysBefore, null, false,
                "none", "暂无待还月供", "贷款已结清或暂未生成还款计划", "success");
        }
        if ("company_payment_processing".equals(next.getStatus())) {
            return reminder(enabled, daysBefore, null, false, "company_payment_processing", "公司代还处理中",
                "第" + next.getPeriodNo() + "期已由转介绍权益覆盖，等待金融部付款登记", "info");
        }
        LocalDate dueDate = next.getDueDate();
        long days = dueDate == null ? 0L : ChronoUnit.DAYS.between(today, dueDate);
        boolean manuallyOverdue = "overdue".equals(next.getStatus());
        if (!"company".equals(repaymentRecipientType)) {
            return reminder(false, daysBefore, dueDate == null ? null : days, false,
                "none", "银行还款", "请按贷款银行约定方式还款", "none");
        }
        // 人工逾期属于当前业务事实，不受客户关闭普通到期提示的个人设置影响。
        if (manuallyOverdue) {
            return reminder(true, daysBefore, dueDate == null ? null : days, true,
                "overdue", "月供已逾期", "请尽快联系金融部核对并处理", "danger");
        }
        if (!enabled) {
            return reminder(false, daysBefore, dueDate == null ? null : days, false,
                "off", "月供提醒已关闭", "可在提醒设置中重新开启页面内提醒", "none");
        }

        if (dueDate == null) {
            return reminder(true, daysBefore, null, false,
                "none", "还款日待录入", "请联系金融部确认公司还款计划", "info");
        }
        if (days < 0) {
            return reminder(true, daysBefore, days, false,
                "none", "等待还款确认", "该期次尚未被金融部确认逾期", "none");
        }
        if (days == 0) {
            return reminder(true, daysBefore, days, false,
                "due_today", "今日应还", "请按公司约定方式完成本期还款", "warning");
        }
        if (days <= daysBefore) {
            return reminder(true, daysBefore, days, false, "due_soon", "月供即将到期",
                days + "天后到期，请留意公司还款安排", "warning");
        }
        return reminder(true, daysBefore, days, false,
            "none", "本期无需提醒", "距离还款日还有" + days + "天", "none");
    }

    private AppOrderRepaymentDetailVO.ReminderVO reminder(boolean enabled, int daysBefore, Long daysUntilDue,
                                                           boolean manuallyMarkedOverdue,
                                                           String code, String title, String message, String tone) {
        return AppOrderRepaymentDetailVO.ReminderVO.builder()
            .enabled(enabled)
            .daysBefore(daysBefore)
            .daysUntilDue(daysUntilDue)
            .manuallyMarkedOverdue(manuallyMarkedOverdue)
            .code(code)
            .title(title)
            .message(message)
            .tone(tone)
            .build();
    }
}
