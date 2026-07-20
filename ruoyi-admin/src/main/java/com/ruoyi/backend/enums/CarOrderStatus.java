package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
@Getter
public enum CarOrderStatus implements BaseEnum<String>{
    PENDING("pending", "待处理"),
    PROCESSING("processing", "处理中"),
    COMPLETED("completed", "已完成"),
    CANCELED("canceled", "已取消"),
    SKIPPED("skipped", "跳过");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;
    CarOrderStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 按接口和数据库使用的业务编码解析状态。
     *
     * <p>例如前端传递 {@code processing} 时，解析结果为
     * {@link #PROCESSING}；不使用枚举常量名称作为接口契约。</p>
     *
     * @param code 原始购车订单状态编码
     * @return 对应状态，未定义编码返回 {@code null}
     */
    public static CarOrderStatus fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        for (CarOrderStatus status : values()) {
            if (status.code.equalsIgnoreCase(code.trim())) {
                return status;
            }
        }
        return null;
    }
}
