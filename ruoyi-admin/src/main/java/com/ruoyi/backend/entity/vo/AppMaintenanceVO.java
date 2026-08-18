package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * App 上门维保相关返回对象。
 * 这里只保留前端当前需要的原始业务字段，不返回后台实体里的管理字段，也不返回二次加工文案。
 */
public class AppMaintenanceVO {

    private AppMaintenanceVO() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "上门维保服务项")
    public static class ServiceItemVO {
        @Schema(description = "服务 ID", example = "5")
        private Long id;
        @Schema(description = "服务名称", example = "常规保养")
        private String serviceName;
        @Schema(description = "服务描述", example = "机油、滤芯、20项检查")
        private String serviceDesc;
        @Schema(description = "价格，单位元", example = "328.00")
        private BigDecimal price;
        @Schema(description = "预计时长，单位分钟", example = "90")
        private Integer estimatedDuration;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "维保下单结果")
    public static class OrderCreateVO {
        @Schema(description = "订单 ID", example = "1001")
        private Long id;
        @Schema(description = "订单编号", example = "MB20260710000001")
        private String orderNo;
        @Schema(description = "预约日期")
        private LocalDate appointmentDate;
        @Schema(description = "预约时段", example = "09:00-11:00")
        private String appointmentTime;
        @Schema(description = "预计时长，单位分钟", example = "90")
        private Integer estimatedDuration;
        @Schema(description = "服务费用，单位元", example = "328.00")
        private BigDecimal serviceFee;
        @Schema(description = "订单总金额，单位元", example = "328.00")
        private BigDecimal totalAmount;
        @Schema(description = "订单状态编码", example = "0")
        private String orderStatus;
        @Schema(description = "支付状态编码", example = "0")
        private String payStatus;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "维保订单列表项")
    public static class OrderListItemVO {
        @Schema(description = "订单 ID", example = "1001")
        private Long id;
        @Schema(description = "订单编号", example = "MB20260710000001")
        private String orderNo;
        @Schema(description = "预约日期")
        private LocalDate appointmentDate;
        @Schema(description = "预约时段", example = "09:00-11:00")
        private String appointmentTime;
        @Schema(description = "预计时长，单位分钟", example = "90")
        private Integer estimatedDuration;
        @Schema(description = "服务费用，单位元", example = "328.00")
        private BigDecimal serviceFee;
        @Schema(description = "订单总金额，单位元", example = "328.00")
        private BigDecimal totalAmount;
        @Schema(description = "订单状态编码", example = "0")
        private String orderStatus;
        @Schema(description = "已指派技师 ID；为空表示尚未派单", example = "12")
        private Long technicianId;
        @Schema(description = "支付状态编码", example = "0")
        private String payStatus;
        @Schema(description = "当前订单是否已评价", example = "false")
        private Boolean reviewed;
        @Schema(description = "订单评价原始数据，未评价时返回 null")
        private ServiceOrderReviewVO review;
        @Schema(description = "服务项原始明细")
        private List<OrderItemVO> items;
        @Schema(description = "当前待确认改期；不存在时返回 null")
        private MaintenanceAppointmentChangeVO pendingAppointmentChange;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "维保订单详情")
    public static class OrderDetailVO {
        @Schema(description = "订单 ID", example = "1001")
        private Long id;
        @Schema(description = "订单编号", example = "MB20260710000001")
        private String orderNo;
        @Schema(description = "联系人", example = "张三")
        private String contactName;
        @Schema(description = "联系电话", example = "13800138000")
        private String contactPhone;
        @Schema(description = "上门地址")
        private String fullAddress;
        @Schema(description = "预约日期")
        private LocalDate appointmentDate;
        @Schema(description = "预约时段", example = "09:00-11:00")
        private String appointmentTime;
        @Schema(description = "指派技师 ID", example = "12")
        private Long technicianId;
        @Schema(description = "接单技师信息；订单尚未接单时返回 null")
        private TechnicianVO technician;
        @Schema(description = "预计时长，单位分钟", example = "90")
        private Integer estimatedDuration;
        @Schema(description = "服务费用，单位元", example = "328.00")
        private BigDecimal serviceFee;
        @Schema(description = "订单总金额，单位元", example = "328.00")
        private BigDecimal totalAmount;
        @Schema(description = "订单状态编码", example = "0")
        private String orderStatus;
        @Schema(description = "支付状态编码", example = "0")
        private String payStatus;
        @Schema(description = "服务项明细")
        private List<OrderItemVO> items;
        @Schema(description = "当前订单是否已评价", example = "false")
        private Boolean reviewed;
        @Schema(description = "订单评价原始数据，未评价时返回 null")
        private ServiceOrderReviewVO review;
        @Schema(description = "当前待确认改期；不存在时返回 null")
        private MaintenanceAppointmentChangeVO pendingAppointmentChange;
        @Schema(description = "改期历史，按创建顺序倒序")
        private List<MaintenanceAppointmentChangeVO> appointmentChanges;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "接单维保技师信息")
    public static class TechnicianVO {
        private Long id;
        private String name;
        private String avatar;
        private String phone;
        private Integer workYears;
        private BigDecimal rating;
        private Integer serviceCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "维保预约资格")
    public static class AppointmentEligibilityVO {
        private Boolean eligible;
        private Long unpaidOrderCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "维保订单服务项")
    public static class OrderItemVO {
        @Schema(description = "服务 ID", example = "5")
        private Long serviceId;
        @Schema(description = "服务名称", example = "常规保养")
        private String serviceName;
        @Schema(description = "服务描述", example = "机油、滤芯、20项检查")
        private String serviceDesc;
        @Schema(description = "价格，单位元", example = "328.00")
        private BigDecimal price;
        @Schema(description = "数量", example = "1")
        private Integer quantity;
        @Schema(description = "预计时长，单位分钟", example = "90")
        private Integer estimatedDuration;
        @Schema(description = "小计，单位元", example = "328.00")
        private BigDecimal subtotal;
    }
}
