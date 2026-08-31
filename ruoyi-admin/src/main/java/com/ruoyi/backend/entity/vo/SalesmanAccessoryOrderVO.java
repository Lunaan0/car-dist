package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** 业务员端配件订单业务字段，不返回个人归属和审计字段。 */
@Data
@Builder
public class SalesmanAccessoryOrderVO {
    private Long id;
    private String orderNo;
    private Integer orderStatus;
    private Integer payType;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private Long technicianId;
    private StoreServiceTechnicianRaw technician;
    /** 当前业务员从该订单实际取得的未冲正佣金合计，单位：分。 */
    private Long commissionAmountCents;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    private Date createTime;
    private LocalDateTime paidAt;
    private LocalDateTime shippedAt;
    private LocalDateTime installedAt;
    private LocalDateTime completedAt;

    /** 配送方式，来自 dist_accessory_order.delivery_method，如"快递配送"、"门店自提"。 */
    private String deliveryMethod;

    /** 客户姓名，来自 dist_user.real_name（通过 user_id 关联），仅详情接口返回。 */
    private String customerName;

    /** 客户手机号，来自 dist_user.phone，仅详情接口返回。 */
    private String customerPhone;

    /** 客户头像URL，来自 dist_user.avatar，仅详情接口返回。 */
    private String customerAvatar;

    @Builder.Default
    private List<DistAccessoryOrderItem> items = Collections.emptyList();
}
