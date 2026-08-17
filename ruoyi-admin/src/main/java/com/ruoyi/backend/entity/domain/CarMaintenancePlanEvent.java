package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 保养计划的不可变操作审计事件。 */
@Data
@TableName("car_maintenance_plan_event")
public class CarMaintenancePlanEvent {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long planId;
    private Integer cycleNo;
    private String eventType;
    private String requestId;
    private Integer beforeMileageKm;
    private Integer afterMileageKm;
    private Integer beforeTargetMileageKm;
    private Integer afterTargetMileageKm;
    private String reason;
    private String operatorType;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
}
