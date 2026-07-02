package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 新车订单算价信息
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_order_info")
public class CarOrderInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 关联dist_order.id
     */
    @TableId(value = "order_id", type = IdType.INPUT)
    private Long orderId;

    /**
     * 客户姓名
     */
    private String customerName;

    /**
     * 客户手机号
     */
    private String customerPhone;

    /**
     * 车型配置版本ID
     */
    private Long variantId;

    /**
     * 车辆售价（分）
     */
    private Long carPriceCents;

    /**
     * 首付金额（分）
     */
    private Long downPaymentCents;

    /**
     * 贷款金额（分）
     */
    private Long loanAmountCents;

    /**
     * 月供金额（分）
     */
    private Long monthlyPaymentCents;

    /**
     * 落地总价（分）
     */
    private Long totalCents;

    /**
     * 首付比例(%)
     */
    private Integer downPaymentRatio;

    /**
     * 贷款年限
     */
    private Integer loanYears;

}
