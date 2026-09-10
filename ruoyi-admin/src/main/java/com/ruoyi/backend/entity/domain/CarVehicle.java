package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.backend.enums.CarVehicleInventoryStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 实车库存表。
 *
 * <p>一条记录代表一台具体车辆。车型配置归属使用 {@code variantId}，VIN、颜色、当前门店和库存状态
 * 都是单台实车属性；订单锁车后再把车辆快照回写到 {@code car_order_info}。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_vehicle")
public class CarVehicle extends BaseEntity {

    /**
     * 实车ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 车型配置版本ID，关联 car_variant.id
     */
    private Long variantId;

    /**
     * 车辆VIN码，一车一VIN；未录入时可为空
     */
    private String vin;

    /**
     * 车辆颜色
     */
    private String vehicleColor;

    /**
     * 当前归属门店ID，关联 dist_store.id；总部库存、在途或未分配门店时为空
     */
    private Long storeId;

    /**
     * 库存状态
     */
    private CarVehicleInventoryStatus inventoryStatus;

    /** 支付单或待签合同暂时预占该车的订单ID。仅 RESERVED 状态使用。 */
    private Long reservedOrderId;

    /** 车辆预占时间。 */
    private LocalDateTime reservedTime;

    /**
     * 锁定该车的订单ID，关联 car_order.id。
     * RESERVED 阶段使用 reservedOrderId，正式锁车后才写入本字段。
     */
    private Long lockedOrderId;

    /**
     * 锁定时间
     */
    private LocalDateTime lockedTime;

    /** 预占释放时间。 */
    private LocalDateTime reservationReleaseTime;

    /** 预占释放原因。 */
    private String reservationReleaseReason;

    /**
     * 售出时间
     */
    private LocalDateTime soldTime;

    /**
     * 交付时间
     */
    private LocalDateTime deliveredTime;

    /**
     * 生产日期
     */
    private LocalDate productionDate;

    /**
     * 入库/到店时间
     */
    private LocalDateTime arrivalTime;
}
