package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistMaintenanceAppointmentChange;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 维保预约改期原始数据，不包含状态文案或展示时间拼接。 */
@Data
@Builder
@Schema(description = "维保预约改期原始数据")
public class MaintenanceAppointmentChangeVO {
    private Long id;
    private Long orderId;
    private String proposerRole;
    private Long proposerUserId;
    private LocalDate originalAppointmentDate;
    private String originalAppointmentTime;
    private LocalDate proposedAppointmentDate;
    private String proposedAppointmentTime;
    private String reason;
    private String status;
    private Long responderUserId;
    private String responseReason;
    private LocalDateTime expireTime;
    private LocalDateTime responseTime;
    private LocalDateTime createTime;

    public static MaintenanceAppointmentChangeVO from(DistMaintenanceAppointmentChange value) {
        if (value == null) {
            return null;
        }
        return MaintenanceAppointmentChangeVO.builder()
            .id(value.getId()).orderId(value.getOrderId())
            .proposerRole(value.getProposerRole()).proposerUserId(value.getProposerUserId())
            .originalAppointmentDate(value.getOriginalAppointmentDate())
            .originalAppointmentTime(value.getOriginalAppointmentTime())
            .proposedAppointmentDate(value.getProposedAppointmentDate())
            .proposedAppointmentTime(value.getProposedAppointmentTime())
            .reason(value.getChangeReason()).status(value.getChangeStatus())
            .responderUserId(value.getResponderUserId()).responseReason(value.getResponseReason())
            .expireTime(value.getExpireTime()).responseTime(value.getResponseTime())
            .createTime(value.getCreateTime() == null ? null
                : LocalDateTime.ofInstant(value.getCreateTime().toInstant(), java.time.ZoneId.systemDefault()))
            .build();
    }
}
