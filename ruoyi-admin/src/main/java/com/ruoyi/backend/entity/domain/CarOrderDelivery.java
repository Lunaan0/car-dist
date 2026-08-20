package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 车辆交付确认档案。
 *
 * <p>门店提交资料与客户确认是两项不同事实：本记录保存门店提交的实际交车信息，
 * {@code customerConfirmedTime} 只记录客户确认动作时间。订单主表的交付时间必须等
 * 客户确认成功后才写入，避免门店单方提交即触发质保、佣金和上牌。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_order_delivery")
public class CarOrderDelivery extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long orderId;
    private Long vehicleId;
    private Integer revisionNo;
    private String status;
    private Long deliveryEmployeeUserId;
    private LocalDateTime deliveredTime;
    private LocalDateTime submittedTime;
    private String submittedActorType;
    private Long submittedActorId;
    private LocalDateTime customerConfirmedTime;
    private Boolean customerConfirmed;
    private LocalDateTime rejectedTime;
    private String rejectedReason;
    private String remark;
}
