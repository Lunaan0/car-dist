package com.ruoyi.server.entity.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 按当前订单阶段授权后的技师订单详情白名单。 */
@Data
public class TechnicianOrderDetailVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private String orderStatus;
    private String serviceName;
    private List<String> requiredSkillCodes;
    private List<MaintenanceItemVO> maintenanceItems;
    private List<AccessoryItemVO> accessoryItems;
    private BigDecimal totalAmount;
    private LocalDate appointmentDate;
    private String appointmentTime;
    private String installationMethod;
    private String deliveryMethod;
    private LocalDateTime completedAt;
    private LocalDateTime createTime;
    private LocalDateTime paidAt;
    private String accessStage;
    /** AVAILABLE_PREVIEW 与 ASSIGNED_ACTIVE 阶段展示订单服务地点；OWNED_HISTORY 不返回。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String serviceAddress;
    /** 仅 ASSIGNED_ACTIVE 阶段返回；页面展示时仍需脱敏。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String fulfilmentPhone;

    @Data
    public static class MaintenanceItemVO {
        private Long serviceId;
        private String serviceName;
        private BigDecimal price;
        private Integer quantity;
        private Integer estimatedDuration;
        private BigDecimal subtotal;
    }

    @Data
    public static class AccessoryItemVO {
        private Long accessoryId;
        private String accessoryName;
        private String categoryName;
        private BigDecimal price;
        private Integer quantity;
        private BigDecimal totalAmount;
    }
}
