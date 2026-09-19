package com.ruoyi.ai.entity.vo;

/** 小程序一次完整对话请求的原始回复数据。 */
public record AgentChatVO(String conversationId, String content, String answerType,
                          boolean needHuman, String humanSessionId) {

    public static AgentChatVO ai(String conversationId, String content) {
        return new AgentChatVO(conversationId, content, "AI", false, null);
    }

    public static AgentChatVO handoff(String conversationId, String content, String humanSessionId) {
        return new AgentChatVO(conversationId, content, "HUMAN_HANDOFF", true, humanSessionId);
    }
}
