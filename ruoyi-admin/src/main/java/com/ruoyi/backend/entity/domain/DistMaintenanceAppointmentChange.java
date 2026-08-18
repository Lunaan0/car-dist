package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 上门维保预约改期记录。 */
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = false)
@TableName("dist_maintenance_appointment_change")
public class DistMaintenanceAppointmentChange extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private String proposerRole;
    private Long proposerUserId;
    private LocalDate originalAppointmentDate;
    private String originalAppointmentTime;
    private LocalDate proposedAppointmentDate;
    private String proposedAppointmentTime;
    private String changeReason;
    private String changeStatus;
    private Long responderUserId;
    private String responseReason;
    private LocalDateTime expireTime;
    private LocalDateTime responseTime;

    /**
     * 仅 PENDING 记录保存 1，其余状态保存 null。MySQL 唯一索引允许多个 null，
     * 因而可以在保留完整历史的同时，从数据库层保证每个订单最多一条待确认申请。
     */
    private Integer activeMarker;
}
