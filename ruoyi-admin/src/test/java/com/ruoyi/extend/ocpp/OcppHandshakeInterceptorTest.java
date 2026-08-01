package com.ruoyi.extend.ocpp;

import com.ruoyi.extend.config.OcppProperties;
import com.ruoyi.extend.ocpp.interceptor.OcppHandshakeInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 验证设备握手只接受启用状态下的独立凭证。 */
@ExtendWith(MockitoExtension.class)
class OcppHandshakeInterceptorTest {

    @Mock private ServerHttpRequest request;
    @Mock private ServerHttpResponse response;
    @Mock private WebSocketHandler webSocketHandler;

    private OcppHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        OcppProperties properties = new OcppProperties();
        properties.setEnabled(true);
        properties.setAccessToken("device-secret");
        properties.setRequireSecureTransport(false);
        interceptor = new OcppHandshakeInterceptor(properties);
        when(request.getURI()).thenReturn(URI.create("ws://localhost/ocpp/CP-001"));
    }

    @Test
    void shouldAcceptBearerToken() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("device-secret");
        when(request.getHeaders()).thenReturn(headers);

        assertTrue(interceptor.beforeHandshake(request, response, webSocketHandler, new HashMap<>()));
    }

    @Test
    void shouldAcceptOcppBasicAuthentication() {
        HttpHeaders headers = new HttpHeaders();
        String basic = Base64.getEncoder().encodeToString("CP-001:device-secret".getBytes(StandardCharsets.UTF_8));
        headers.set(HttpHeaders.AUTHORIZATION, "Basic " + basic);
        when(request.getHeaders()).thenReturn(headers);
        when(request.getURI()).thenReturn(URI.create("ws://localhost/ocpp/CP-001"));

        assertTrue(interceptor.beforeHandshake(request, response, webSocketHandler, new HashMap<>()));
    }

    @Test
    void shouldRejectMissingCredential() {
        when(request.getHeaders()).thenReturn(new HttpHeaders());

        assertFalse(interceptor.beforeHandshake(request, response, webSocketHandler, new HashMap<>()));
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
    }
}
