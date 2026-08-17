package com.ruoyi.agent.model.vo;

/** WebSocket 短期握手票据，避免把长期 App Token 暴露在连接地址中。 */
public record HumanCustomerWsTicketVo(String ticket, long expiresInSeconds) {
}
