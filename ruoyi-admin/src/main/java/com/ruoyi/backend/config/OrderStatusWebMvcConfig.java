package com.ruoyi.backend.config;

import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.OrderStatus;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * App 查询参数中的订单状态使用数据库原始编码，而不是 Java 枚举名称。
 *
 * <p>例如 {@code accessoryOrderStatus=1} 会绑定为
 * {@link OrderStatus#CHARGING}。这样 DTO 可以复用枚举，同时保持既有
 * GET 接口的参数契约不变。</p>
 */
@Configuration
public class OrderStatusWebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(new OrderStatusConverter());
        registry.addConverter(new CarOrderStatusConverter());
    }

    private static final class OrderStatusConverter implements Converter<String, OrderStatus> {

        @Override
        public OrderStatus convert(@NonNull String source) {
            try {
                OrderStatus status = OrderStatus.fromCode(Integer.valueOf(source.trim()));
                if (status != null) {
                    return status;
                }
            } catch (NumberFormatException ignored) {
                // 继续按枚举名称兼容解析，便于已有内部调用逐步迁移。
            }
            return OrderStatus.valueOf(source.trim().toUpperCase());
        }
    }

    /** 将 {@code processing} 等购车订单业务编码绑定为对应枚举。 */
    private static final class CarOrderStatusConverter implements Converter<String, CarOrderStatus> {

        @Override
        public CarOrderStatus convert(@NonNull String source) {
            CarOrderStatus status = CarOrderStatus.fromCode(source);
            if (status != null) {
                return status;
            }
            // 同时兼容内部调用传递枚举常量名，未知值由 Spring 返回参数绑定错误。
            return CarOrderStatus.valueOf(source.trim().toUpperCase());
        }
    }
}
