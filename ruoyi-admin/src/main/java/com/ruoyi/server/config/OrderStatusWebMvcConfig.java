package com.ruoyi.server.config;

import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.OrderStatus;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

/**
 * App 查询参数中的订单状态使用数据库原始编码，而不是 Java 枚举名称。
 *
 * <p>例如 {@code accessoryOrderStatus=2} 会绑定为
 * {@link AccessoryOrderStatus#SHIPPED}。不同订单类型使用各自的状态枚举，
 * 避免配件订单复用旧通用枚举后将“已发货”误解为“已完成”。</p>
 */
@Configuration
public class OrderStatusWebMvcConfig implements WebMvcConfigurer {

    private final StoreContractAccessInterceptor storeContractAccessInterceptor;

    public OrderStatusWebMvcConfig(StoreContractAccessInterceptor storeContractAccessInterceptor) {
        this.storeContractAccessInterceptor = storeContractAccessInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(storeContractAccessInterceptor).addPathPatterns("/app/store/**");
    }

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(new OrderStatusConverter());
        registry.addConverter(new AccessoryOrderStatusConverter());
        registry.addConverter(new CarOrderStatusConverter());
    }

    /** 将配件订单的数值状态码转换为专用枚举，保证筛选语义与订单详情一致。 */
    private static final class AccessoryOrderStatusConverter implements Converter<String, AccessoryOrderStatus> {

        @Override
        public AccessoryOrderStatus convert(@NonNull String source) {
            try {
                AccessoryOrderStatus status = AccessoryOrderStatus.fromCode(Integer.valueOf(source.trim()));
                if (status != null) {
                    return status;
                }
            } catch (NumberFormatException ignored) {
                // 继续兼容内部调用传递的枚举名称。
            }
            return AccessoryOrderStatus.valueOf(source.trim().toUpperCase());
        }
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
