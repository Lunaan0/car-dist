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
 * 鏂拌溅璁㈠崟绠椾环淇℃伅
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
     * 鍏宠仈dist_order.id
     */
    @TableId(value = "order_id", type = IdType.INPUT)
    private Long orderId;

    /**
     * 瀹㈡埛濮撳悕
     */
    private String customerName;

    /**
     * 瀹㈡埛鎵嬫満鍙?
     */
    private String customerPhone;

    /**
     * 杞﹀瀷閰嶇疆鐗堟湰ID
     */
    private Long variantId;

    /**
     * 杞﹁締鍞环锛堝垎锛?
     */
    private Long carPriceCents;

    /**
     * 棣栦粯閲戦锛堝垎锛?
     */
    private Long downPaymentCents;

    /**
     * 璐锋閲戦锛堝垎锛?
     */
    private Long loanAmountCents;

    /**
     * 鏈堜緵閲戦锛堝垎锛?
     */
    private Long monthlyPaymentCents;

    /**
     * 钀藉湴鎬讳环锛堝垎锛?
     */
    private Long totalCents;

    /**
     * 棣栦粯姣斾緥(%)
     */
    private Integer downPaymentRatio;

    /**
     * 璐锋骞撮檺
     */
    private Integer loanYears;


}
