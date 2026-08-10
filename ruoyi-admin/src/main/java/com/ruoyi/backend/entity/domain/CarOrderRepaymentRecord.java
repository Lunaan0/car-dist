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

}
