package com.ruoyi.ai.service;

import com.ruoyi.ai.entity.domain.AgentContextMessage;
import com.ruoyi.ai.entity.domain.AgentUserProfile;
import com.ruoyi.ai.entity.vo.AgentTodayConversationVO;

import java.util.List;

/** 会话历史持久化与上下文缓存服务。 */
public interface IAgentConversationService {

    /** 创建或校验会话，并保存当前用户消息。 */
    ConversationTurn openTurn(Long userId, String conversationId, String message);

    /** 查询北京时间当天最后活跃的 AI 会话；当天尚未提问时返回 null，且不创建空会话。 */
    AgentTodayConversationVO getTodayConversation(Long userId);

    /** 按会话 ID 查询当前车主有权访问的已完成 AI 消息，支持跨天恢复。 */
    AgentTodayConversationVO getConversation(Long userId, String conversationId);

    /** 流式回答正常结束后持久化完整助手文本。 */
    void completeAssistant(String conversationId, Long userId, Long userMessageId, String content);

    /**
     * 按本轮预留的 assistant 消息 ID 完成回答，避免并发或重试时误更新其他轮次。
     * 默认实现保留旧调用方兼容性；新的请求链路应始终传递 assistantMessageId。
     */
    default void completeAssistant(String conversationId, Long userId, Long userMessageId,
                                   Long assistantMessageId, String content) {
        completeAssistant(conversationId, userId, userMessageId, content);
    }

    /** 流式回答异常时记录失败状态，不写入 Redis 上下文。 */
    void failAssistant(String conversationId, Long userId, Long userMessageId, String content);

    /** 按本轮预留的 assistant 消息 ID 记录失败状态。 */
    default void failAssistant(String conversationId, Long userId, Long userMessageId,
                               Long assistantMessageId, String content) {
        failAssistant(conversationId, userId, userMessageId, content);
    }

    /** 客户端主动断开流时，将本轮标记为取消，避免不完整问题进入后续上下文。 */
    void cancelAssistant(String conversationId, Long userId, Long userMessageId, String content);

    /** 按本轮预留的 assistant 消息 ID 记录取消状态。 */
    default void cancelAssistant(String conversationId, Long userId, Long userMessageId,
                                 Long assistantMessageId, String content) {
        cancelAssistant(conversationId, userId, userMessageId, content);
    }

    record ConversationTurn(String conversationId,
                            List<AgentContextMessage> context,
                            AgentUserProfile profile,
                            String memorySummary,
                            Long userMessageId,
                            Long assistantMessageId) {
    }
}
