package com.ruoyi.extend.ocpp.config;

import com.ruoyi.extend.ocpp.interceptor.OcppHandshakeInterceptor;
import com.ruoyi.extend.ocpp.handler.OcppWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** OCPP WebSocket 端点注册配置。 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class OcppWebSocketConfiguration implements WebSocketConfigurer {

    private final OcppWebSocketHandler handler;
    private final OcppHandshakeInterceptor handshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ocpp/*")
            .addInterceptors(handshakeInterceptor)
            // 设备依赖令牌认证，不依赖浏览器 Origin；允许无 Origin 的物联网客户端完成握手。
            .setAllowedOriginPatterns("*");
    }
}
