package com.ruoyi.ai.entity.vo;

/** WebSocket 短期握手票据，避免把长期 App Token 暴露在连接地址中。 */
public record HumanCustomerWsTicketVO(String ticket, long expiresInSeconds) {
}
