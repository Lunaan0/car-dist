package com.ruoyi.extend.ocpp.interceptor;

import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.OcppProperties;
import com.ruoyi.extend.ocpp.support.OcppChargePointId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * OCPP WebSocket 握手校验。
 *
 * <p>安全框架仅放行握手地址，让设备能够升级 WebSocket；是否真正接纳设备仍由这里的
 * 独立设备令牌和后续的 chargePointId 登记校验共同决定。</p>
 */
@Component
@RequiredArgsConstructor
public class OcppHandshakeInterceptor implements HandshakeInterceptor {

    private final OcppProperties properties;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler webSocketHandler, Map<String, Object> attributes) {
        if (!properties.isEnabled() || (StringUtils.isBlank(properties.getAccessToken())
            && properties.getChargePointTokens().isEmpty())) {
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return false;
        }
        if (properties.isRequireSecureTransport() && !isSecureTransport(request)) {
            response.setStatusCode(HttpStatus.UPGRADE_REQUIRED);
            return false;
        }
        String chargePointId = resolveChargePointId(request);
        if (!OcppChargePointId.isValid(chargePointId)) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (!isAuthorized(chargePointId, authorization)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler webSocketHandler, Exception exception) {
        // 设备身份由 WebSocket 路径和业务桩登记信息在连接建立后再次校验。
    }

    private boolean isAuthorized(String chargePointId, String authorization) {
        String token = properties.resolveAccessToken(chargePointId);
        if (StringUtils.isBlank(token)) {
            return false;
        }
        if (constantTimeEquals("Bearer " + token, authorization)) {
            return true;
        }
        if (authorization == null || !authorization.startsWith("Basic ")) {
            return false;
        }
        try {
            String credential = new String(Base64.getDecoder().decode(authorization.substring(6)), StandardCharsets.UTF_8);
            int delimiter = credential.indexOf(':');
            if (delimiter <= 0 || delimiter == credential.length() - 1) {
                return false;
            }
            String username = credential.substring(0, delimiter);
            String password = credential.substring(delimiter + 1);
            return chargePointId.equals(username) && constantTimeEquals(token, password);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private String resolveChargePointId(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        int separator = path.lastIndexOf('/');
        return separator >= 0 && separator < path.length() - 1 ? path.substring(separator + 1) : "";
    }

    private boolean isSecureTransport(ServerHttpRequest request) {
        String scheme = request.getURI().getScheme();
        if ("https".equalsIgnoreCase(scheme) || "wss".equalsIgnoreCase(scheme)) {
            return true;
        }
        return properties.isTrustForwardedHeaders()
            && "https".equalsIgnoreCase(request.getHeaders().getFirst("X-Forwarded-Proto"));
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return actual != null && java.security.MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }
}
