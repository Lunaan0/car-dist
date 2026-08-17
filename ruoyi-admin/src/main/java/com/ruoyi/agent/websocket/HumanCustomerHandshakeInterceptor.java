package com.ruoyi.agent.websocket;

import com.ruoyi.agent.service.IHumanCustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/** 人工客服 WebSocket 的一次性短票据鉴权。 */
@Component
@RequiredArgsConstructor
public class HumanCustomerHandshakeInterceptor implements HandshakeInterceptor {

    static final String USER_ID_ATTRIBUTE = "humanCustomerUserId";
    static final String PARTICIPANT_TYPE_ATTRIBUTE = "humanCustomerParticipantType";

    private final IHumanCustomerService humanCustomerService;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler webSocketHandler, Map<String, Object> attributes) {
        String ticket = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams().getFirst("ticket");
        IHumanCustomerService.WsPrincipal principal = humanCustomerService.consumeWsTicket(ticket);
        if (principal == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        attributes.put(USER_ID_ATTRIBUTE, principal.userId());
        attributes.put(PARTICIPANT_TYPE_ATTRIBUTE, principal.participantType());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler webSocketHandler, Exception exception) {
        // 身份已在握手前写入连接 attributes，消息处理阶段不再解析任何客户端身份字段。
    }
}
