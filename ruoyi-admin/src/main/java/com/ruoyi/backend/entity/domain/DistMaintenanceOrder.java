package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDate;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 上门维保预约订单
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_maintenance_order")
public class DistMaintenanceOrder extends BaseEntity {


    /**
     * 订单ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 联系人
     */
    private String contactName;

    /**
     * 联系人电话
     */
    private String contactPhone;

    /**
     * 完整上门地址
     */
    private String fullAddress;

    /**
     * 预约日期
     */
    private LocalDate appointmentDate;

    /**
     * 预约时段，如 09:00
     */
    private String appointmentTime;

    /**
     * 指派技师ID
     */
    private Long technicianId;

    /**
     * 预计时长（分钟）
     */
    private Integer estimatedDuration;

    /**
     * 服务费用
     */
    private BigDecimal serviceFee;

    /**
     * 订单总金额
     */
    private BigDecimal totalAmount;

    /**
     * 0待接单 1已接单 2服务中 3已完成 4已取消
     */
    private String orderStatus;

    /**
     * 0未支付 1已支付
     */
    private String payStatus;

    private String delFlag;

}
