package com.ruoyi.agent.service;

import com.ruoyi.agent.model.AgentContextMessage;

import java.util.List;

/**
 * 会话长期记忆摘要服务。
 *
 * <p>该服务只压缩已经离开短期上下文窗口的历史消息，避免聊天模型在每一轮都重复接收完整历史。</p>
 */
public interface IAgentConversationSummaryService {

    /**
     * 将新增的历史消息合并到已有摘要中。
     *
     * @param existingSummary 已持久化的会话摘要，可为空
     * @param messages 本次需要归档的连续历史消息
     * @return 更新后的摘要；调用失败时由实现抛出异常，调用方保留旧摘要
     */
    String summarize(String existingSummary, List<AgentContextMessage> messages);
}
