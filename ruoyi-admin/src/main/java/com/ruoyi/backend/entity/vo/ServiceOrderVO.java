package com.ruoyi.backend.entity.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

/** 后台服务订单中心的统一行数据，保留各业务订单的原始状态编码。 */
@Data
public class ServiceOrderVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private Long userId;
    private String orderStatus;
    /** 后台可见性：0 显示，1 已隐藏；不影响用户端订单。 */
    private String adminDeleted;
    private String payStatus;
    private BigDecimal totalAmount;
    private Date createTime;
    private String contactName;
    private String contactPhone;
    private String summary;
    /** 配件订单安装方式快照；非配件订单为空。 */
    private String installationMethod;
    /** 配件订单配送方式快照；非配件订单为空。 */
    private String deliveryMethod;
    /** 取消订单时保留的业务原因；仅详情页展示。 */
    private String cancelReason;
    /** 配件订单的下单商品快照；列表接口不填充，避免分页查询产生额外明细查询。 */
    private List<ServiceOrderItemVO> accessoryItems;

    /** 订单归属门店、业务员和服务技师的历史快照。 */
    private Long storeId;
    private Long salesmanId;
    private Long technicianId;
    /** 详情页展示用的技师当前档案信息；订单未派单或技师档案不存在时为空。*/
    private String technicianName;
    private String technicianPhone;

    /** 配件订单结算及履约时间线。 */
    private Integer payType;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private LocalDateTime paymentExpireTime;
    private LocalDateTime canceledAt;
    private LocalDateTime paidAt;
    private LocalDateTime shippedAt;
    private LocalDateTime installedAt;
    private LocalDateTime completedAt;

    /** 充电订单的站桩、过程和结算快照。 */
    private Long stationId;
    private Long pileId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer durationMin;
    private BigDecimal electricityKwh;
    private Integer startSoc;
    private Integer endSoc;
    private String billingMode;
    private String electricityFeeBillingMode;
    private String serviceFeeBillingMode;
    private BigDecimal electricityFeeRate;
    private BigDecimal serviceFeeRate;
    private BigDecimal electricityFee;
    private BigDecimal serviceFee;
    private BigDecimal parkingFee;
    private String payWay;
    private LocalDateTime payTime;

    /** 维保预约与救援服务的业务详情。 */
    private LocalDate appointmentDate;
    private String appointmentTime;
    private String requiredSkillCodes;
    private Integer estimatedDuration;
    private LocalDateTime finishTime;
    private Long serviceId;
    private String serviceName;
    private String faultDesc;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private BigDecimal distance;
    private Integer estimatedArrivalMin;
    private LocalDateTime paidTime;
    /** 维保订单详情的冻结服务项；列表接口保持为空。 */
    private List<AppMaintenanceVO.OrderItemVO> maintenanceItems;
    /** 当前待确认改期及完整历史；仅维保详情接口填充。 */
    private MaintenanceAppointmentChangeVO pendingAppointmentChange;
    private List<MaintenanceAppointmentChangeVO> appointmentChanges;
    /** 服务完成后的用户评价原始内容；为空表示尚未评价。 */
    private String reviewed;
    private Integer reviewScore;
    private String reviewContent;
    private String reviewImages;
    private LocalDateTime reviewTime;
}
