package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/** 业务员端购车订单列表与详情共用的业务字段。 */
@Data
@Builder
public class SalesmanCarOrderVO {
    private Long id;
    private String orderNo;
    private String customerName;
    private String customerPhone;
    private Long variantId;
    private String variantName;
    private CarOrderStatus orderStatus;
    private CarOrderCurrentStep currentStep;
    private Long totalAmount;
    private String purchaseStage;
    private Long depositAmountCents;
    private Long upfrontPaymentCents;
    private LocalDateTime depositPaidTime;
    private Date createTime;
    private LocalDateTime orderPaidTime;
    /** 合同和尾款时间均为订单原始事实，供页面兼容尚未写入流程日志的历史订单。 */
    private LocalDateTime contractSignedTime;
    private LocalDateTime finalPaymentPaidTime;
    private LocalDateTime deliveredTime;

    /** 交付门店名称，来自 dist_store.store_name，仅详情接口返回。 */
    private String storeName;

    /** 销售顾问姓名，来自 car_order_info.follower_name，仅详情接口返回。 */
    private String followerName;

    /** 销售顾问手机号，通过 car_order_info.follower_id 关联 dist_user.phone，仅详情接口返回。 */
    private String followerPhone;

    /** 支付方式：full-全款，loan-贷款，来自 car_order.payment_type，仅详情接口返回。 */
    private PaymentType paymentType;

    /** 车型品牌名称，来自 car_model.name（通过 variant.modelId 关联），仅详情接口返回。 */
    private String modelName;
}
