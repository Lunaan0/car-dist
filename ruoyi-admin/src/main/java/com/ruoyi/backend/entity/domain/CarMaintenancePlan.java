package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 已交付车辆当前生效的保养周期。当前里程仍以 car_order_info 为唯一事实来源。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_maintenance_plan")
public class CarMaintenancePlan extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private Long vehicleId;
    private Long userId;
    private Long ruleId;
    private Integer ruleVersion;
    private Integer firstMaintenanceMileageKm;
    private Integer regularIntervalKm;
    private Integer cycleNo;
    private Integer targetMileageKm;
    private Integer customTargetMileageKm;
    private String planStatus;
    private Integer autoRemindedCycle;
    private LocalDateTime lastAutoReminderTime;
    private LocalDateTime lastManualReminderTime;
    @Version
    private Integer version;
}
