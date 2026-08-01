package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** App 发起充电后返回的订单标识和下一步动作。 */
@Data
public class AppChargingOrderCreateVO {

    /** 本次请求创建了新订单，前端应进入充电详情。 */
    public static final String ACTION_CREATED = "CREATED";

    /** 用户已有进行中的订单，前端应继续进入原充电详情，不能创建第二单。 */
    public static final String ACTION_CONTINUE_CHARGING = "CONTINUE_CHARGING";

    /** 用户存在已完成但未支付的订单，前端必须先进入该订单的支付页面。 */
    public static final String ACTION_PAYMENT_REQUIRED = "PAYMENT_REQUIRED";

    private Long id;
    private String orderNo;

    /**
     * 前端下一步动作。该字段是稳定的接口协议值，前端不得依赖提示文案判断跳转。
     */
    private String nextAction;
}
