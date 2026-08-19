package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDate;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 车辆月供还款明细
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_order_repayment_record")
public class CarOrderRepaymentRecord extends BaseEntity {
    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单ID
     */
    private Long orderId;

    /**
     * 期数，从1开始
     */
    private Integer periodNo;

    /**
     * 应还日期
     */
    private LocalDate dueDate;

    /**
     * 应还金额，单位分
     */
    private Long dueAmountCents;

    /**
     * 抵扣金额，单位分
     */
    private Long discountCents;

    /**
     * 银行回单确认的本期实际付款金额，单位分。
     * 该值保存到账事实，不从应还金额或抵扣金额反推。
     */
    private Long actualPaidCents;

    /**
     * 实际完成时间
     */
    private LocalDateTime paidTime;

    /**
     * 状态：unpaid/paid/overdue
     */
    private String status;

    /** 人工确认逾期时填写的内部原因；解除逾期或登记到账后清空。 */
    private String overdueReason;

    /** 人工确认逾期的后台 sys_user.user_id。 */
    private Long overdueMarkedBy;

    /** 人工确认逾期时间。日期超过应还日不会自动写入该字段。 */
    private LocalDateTime overdueMarkedTime;

    /** 已提交的人工提醒次数，包括首次标记逾期时提交的通知。 */
    private Integer reminderCount;

    /** 最近一次人工提交提醒的时间，不代表外部短信一定发送成功。 */
    private LocalDateTime lastReminderTime;

    /** 最近一次人工状态操作的请求键，用于网络重试幂等。 */
    private String lastActionRequestId;

    /** 后台人工操作使用的乐观锁版本。 */
    private Integer version;

}
