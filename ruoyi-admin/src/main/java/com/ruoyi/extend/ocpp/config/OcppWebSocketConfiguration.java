package com.ruoyi.extend.ocpp.config;

import com.ruoyi.extend.ocpp.interceptor.OcppHandshakeInterceptor;
import com.ruoyi.extend.ocpp.handler.OcppWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

/** OCPP WebSocket 端点注册配置。 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class OcppWebSocketConfiguration implements WebSocketConfigurer {

    /**
     * OCPP 1.6J 标准 WebSocket 子协议。充电桩会在 Upgrade 请求中声明该协议，
     * 服务端必须在响应中协商并回显，否则符合规范的客户端会在握手完成后主动断开。
     */
    private static final String OCPP_16_SUB_PROTOCOL = "ocpp1.6";

    private final OcppWebSocketHandler handler;
    private final OcppHandshakeInterceptor handshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ocpp/*")
            .addInterceptors(handshakeInterceptor)
            .setHandshakeHandler(ocppHandshakeHandler())
            // 设备依赖令牌认证，不依赖浏览器 Origin；允许无 Origin 的物联网客户端完成握手。
            .setAllowedOriginPatterns("*");
    }

    private DefaultHandshakeHandler ocppHandshakeHandler() {
        DefaultHandshakeHandler handshakeHandler = new DefaultHandshakeHandler();
        handshakeHandler.setSupportedProtocols(OCPP_16_SUB_PROTOCOL);
        return handshakeHandler;
    }
}
