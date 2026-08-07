package com.ruoyi.backend.enums;

/**
 * 配件订单状态。
 *
 * <p>配件订单的履约过程包含“已发货”这一独立节点，不能复用充电订单的四段
 * {@link OrderStatus}。状态编码与 App 订单页保持一致：待付款、已付款、已发货、
 * 已完成、已取消分别为 0 至 4。</p>
 */
public enum AccessoryOrderStatus implements BaseEnum<Integer> {
    WAIT_PAY(0, "待付款"),
    PAID(1, "已付款"),
    SHIPPED(2, "已发货"),
    COMPLETED(3, "已完成"),
    CANCELED(4, "已取消");

    private final Integer code;
    private final String message;

    AccessoryOrderStatus(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    public static AccessoryOrderStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AccessoryOrderStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
