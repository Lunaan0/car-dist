package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 救援订单
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_rescue_order")
public class DistRescueOrder extends BaseEntity {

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
     * 救援服务ID
     */
    private Long serviceId;

    /**
     * 服务名称快照
     */
    private String serviceName;

    /**
     * 故障描述
     */
    private String faultDesc;

    /**
     * 经度
     */
    private BigDecimal longitude;

    /**
     * 纬度
     */
    private BigDecimal latitude;

    /**
     * 完整地址
     */
    private String fullAddress;

    /**
     * 联系人
     */
    private String contactName;

    /**
     * 联系人电话
     */
    private String contactPhone;

    /**
     * 指派救援师ID
     */
    private Long technicianId;

    /**
     * 技师距用户距离（km）
     */
    private BigDecimal distance;

    /**
     * 预计到达分钟数
     */
    private Integer estimatedArrivalMin;

    /**
     * 订单金额
     */
    private BigDecimal totalAmount;

    /**
     * 0已确认 1赶来中 2救援中 3已完成 4已取消
     */
    private String orderStatus;

    private String cancelReason;

    private LocalDateTime finishTime;

    private String delFlag;
}
