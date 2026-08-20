package com.ruoyi.agent.model.vo;

/**
 * 人工客服待办原始统计。
 *
 * <p>未读消息和待接入客户是两种不同的业务事实。客户端需要按照当前页面的展示规则决定是否相加，
 * 因此服务端分别返回，不能将展示口径固化为单一字段。</p>
 */
public record HumanCustomerUnreadCountVo(long unreadCount, long pendingCustomerCount) {
}
