package com.ruoyi.agent.websocket;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** 注册人工客服独立实时消息端点，不能复用充电桩 OCPP 端点。 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class HumanCustomerWebSocketConfiguration implements WebSocketConfigurer {

    private final HumanCustomerWebSocketHandler handler;
    private final HumanCustomerHandshakeInterceptor handshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/customer-service")
            .addInterceptors(handshakeInterceptor)
            // 小程序和 App 连接可能没有传统浏览器 Origin，实际鉴权由一次性短票据完成。
            .setAllowedOriginPatterns("*");
    }
}
