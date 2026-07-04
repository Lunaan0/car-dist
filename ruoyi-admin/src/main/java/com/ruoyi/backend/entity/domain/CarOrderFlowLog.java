package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 购车订单流程操作日志表
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_order_flow_log")
public class CarOrderFlowLog implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 关联dist_order.id
     */
    private Long orderId;

    /**
     * 步骤编码 0-9
     */
    private CarOrderCurrentStep stepCode;

    /**
     * 步骤描述
     */
    private String stepDesc;

    /**
     * completed/pending/skipped,复用别的状态
     */
    private CarOrderStatus stepStatus;

    /**
     * 完成时间
     */
    private LocalDateTime completedTime;

    /**
     * 操作人ID(dist_user.id)
     */
    private Long operatorId;

    /**
     * 操作人姓名
     */
    private String operatorName;

    /**
     * 备注
     */
    private String remark;

    @TableField(fill = FieldFill.INSERT)

    /**
     * 创建者
     */
    private String createBy;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;


}
