package com.ruoyi.agent.model.vo;

/** 小程序一次完整对话请求的原始回复数据。 */
public record AgentChatResponse(String conversationId, String content, String answerType,
                                boolean needHuman, String humanSessionId) {

    public static AgentChatResponse ai(String conversationId, String content) {
        return new AgentChatResponse(conversationId, content, "AI", false, null);
    }

    public static AgentChatResponse handoff(String conversationId, String content, String humanSessionId) {
        return new AgentChatResponse(conversationId, content, "HUMAN_HANDOFF", true, humanSessionId);
    }
}
