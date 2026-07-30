package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

/**
 * App 道路救援相关返回对象。
 * 这里只保留页面实际需要的原始字段，不返回后台管理字段，也不加工显示文案。
 */
public class AppRescueVO {

    private AppRescueVO() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "道路救援服务项")
    public static class ServiceItemVO {
        @Schema(description = "服务 ID", example = "1")
        private Long id;
        @Schema(description = "服务名称", example = "搭电救援")
        private String serviceName;
        @Schema(description = "服务说明", example = "上门应急搭电服务")
        private String serviceDesc;
        @Schema(description = "图标地址")
        private String icon;
        @Schema(description = "起步价，单位元", example = "50.00")
        private BigDecimal startPrice;
        @Schema(description = "附加单价，单位元", example = "5.00")
        private BigDecimal unitPrice;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "救援下单结果")
    public static class OrderCreateVO {
        @Schema(description = "订单 ID", example = "2001")
        private Long id;
        @Schema(description = "订单编号", example = "RO20260710000001")
        private String orderNo;
        @Schema(description = "救援服务 ID", example = "1")
        private Long serviceId;
        @Schema(description = "救援服务名称", example = "搭电救援")
        private String serviceName;
        @Schema(description = "救援地址")
        private String fullAddress;
        @Schema(description = "预计到达时长，单位分钟", example = "30")
        private Integer estimatedArrivalMin;
        @Schema(description = "订单金额，单位元", example = "50.00")
        private BigDecimal totalAmount;
        @Schema(description = "订单状态编码", example = "0")
        private String orderStatus;
        @Schema(description = "当前订单是否已评价", example = "false")
        private Boolean reviewed;
        @Schema(description = "订单评价原始数据，未评价时返回 null")
        private ServiceOrderReviewVO review;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "救援订单列表项")
    public static class OrderListItemVO {
        @Schema(description = "订单 ID", example = "2001")
        private Long id;
        @Schema(description = "订单编号", example = "RO20260710000001")
        private String orderNo;
        @Schema(description = "救援服务 ID", example = "1")
        private Long serviceId;
        @Schema(description = "救援服务名称", example = "搭电救援")
        private String serviceName;
        @Schema(description = "故障描述")
        private String faultDesc;
        @Schema(description = "救援地址")
        private String fullAddress;
        @Schema(description = "下单时间")
        private Date createTime;
        @Schema(description = "预计到达时长，单位分钟", example = "30")
        private Integer estimatedArrivalMin;
        @Schema(description = "订单金额，单位元", example = "50.00")
        private BigDecimal totalAmount;
        @Schema(description = "订单状态编码", example = "0")
        private String orderStatus;
        private Boolean reviewed;
        private ServiceOrderReviewVO review;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "救援订单详情")
    public static class OrderDetailVO {
        @Schema(description = "订单 ID", example = "2001")
        private Long id;
        @Schema(description = "订单编号", example = "RO20260710000001")
        private String orderNo;
        @Schema(description = "救援服务 ID", example = "1")
        private Long serviceId;
        @Schema(description = "救援服务名称", example = "搭电救援")
        private String serviceName;
        @Schema(description = "故障描述")
        private String faultDesc;
        @Schema(description = "经度", example = "121.4737")
        private BigDecimal longitude;
        @Schema(description = "纬度", example = "31.2304")
        private BigDecimal latitude;
        @Schema(description = "救援地址")
        private String fullAddress;
        @Schema(description = "联系人", example = "张三")
        private String contactName;
        @Schema(description = "联系电话", example = "13800138000")
        private String contactPhone;
        @Schema(description = "指派技师 ID", example = "6")
        private Long technicianId;
        @Schema(description = "接单救援技师信息；订单尚未接单时返回 null")
        private TechnicianVO technician;
        @Schema(description = "技师距离，单位 km", example = "3.2")
        private BigDecimal distance;
        @Schema(description = "预计到达时长，单位分钟", example = "30")
        private Integer estimatedArrivalMin;
        @Schema(description = "订单金额，单位元", example = "50.00")
        private BigDecimal totalAmount;
        @Schema(description = "订单状态编码", example = "0")
        private String orderStatus;
        @Schema(description = "Payment status: 0 unpaid, 1 paid", example = "0")
        private String payStatus;
        @Schema(description = "取消原因")
        private String cancelReason;
        @Schema(description = "完成时间")
        private LocalDateTime finishTime;
        @Schema(description = "救援进度")
        private List<ProgressVO> progressList;
        @Schema(description = "当前订单是否已评价", example = "false")
        private Boolean reviewed;
        @Schema(description = "订单评价原始数据，未评价时返回 null")
        private ServiceOrderReviewVO review;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "接单救援技师信息")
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
    @Schema(description = "救援进度项")
    public static class ProgressVO {
        @Schema(description = "进度状态编码", example = "1")
        private String progressStatus;
        @Schema(description = "进度说明")
        private String progressDesc;
        @Schema(description = "操作人名称")
        private String operatorName;
        @Schema(description = "记录时间")
        private LocalDateTime createTime;
    }
}
