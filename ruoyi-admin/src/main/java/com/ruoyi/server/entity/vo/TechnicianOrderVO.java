package com.ruoyi.server.entity.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 技师端可接或已完成订单的原始业务数据。 */
@Data
public class TechnicianOrderVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private String orderStatus;
    private String serviceName;
    private List<String> requiredSkillCodes;
    private List<AppMaintenanceVO.OrderItemVO> maintenanceItems;
    private MaintenanceAppointmentChangeVO pendingAppointmentChange;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String contactName;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String contactPhone;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String fullAddress;
    private BigDecimal totalAmount;
    private LocalDate appointmentDate;
    private String appointmentTime;
    private String installationMethod;
    private String deliveryMethod;
    private LocalDateTime completedAt;
    private LocalDateTime createTime;
}
