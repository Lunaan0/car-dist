package com.ruoyi.ai.entity.vo;

/**
 * 智能客服 SSE 流事件的统一数据结构。
 *
 * <p>SSE 协议的 event 字段只描述传输事件；data 中使用该 VO，避免前端依赖裸字符串，
 * 后续增加会话 ID、引用知识或耗时等字段时也不会破坏既有消息解析。</p>
 */
public record AgentStreamResponseVO(String type, String content, boolean completed, String conversationId,
                                    String humanSessionId, Long messageId, Long sequence, String finishReason) {

    /** 兼容旧调用方；新增事件字段均按空值处理。 */
    public AgentStreamResponseVO(String type, String content, boolean completed, String conversationId,
                                 String humanSessionId) {
        this(type, content, completed, conversationId, humanSessionId, null, null, null);
    }

    /** 模型增量输出的文本片段。 */
    public static AgentStreamResponseVO delta(String content, String conversationId) {
        return delta(content, conversationId, null, null);
    }

    /** 模型增量输出；sequence 用于客户端丢包或乱序诊断。 */
    public static AgentStreamResponseVO delta(String content, String conversationId,
                                              Long messageId, Long sequence) {
        return new AgentStreamResponseVO("delta", content, false, conversationId, null,
            messageId, sequence, null);
    }

    /** 模型正常结束，携带完整正文，客户端不必依赖已收到的所有增量片段。 */
    public static AgentStreamResponseVO complete(String conversationId) {
        return complete("", conversationId, null);
    }

    public static AgentStreamResponseVO complete(String content, String conversationId, Long messageId) {
        return new AgentStreamResponseVO("completed", content, true, conversationId, null,
            messageId, null, "stop");
    }

    /**
     * 流式调用异常时返回统一错误事件。
     * 为防止向客户端泄露模型地址、密钥或内部堆栈，只传递可展示的通用提示。
     */
    public static AgentStreamResponseVO error(String content, String conversationId) {
        return error(content, conversationId, null);
    }

    public static AgentStreamResponseVO error(String content, String conversationId, Long messageId) {
        return new AgentStreamResponseVO("error", content, true, conversationId, null,
            messageId, null, "error");
    }

    /** AI 检索不到可靠知识时，客户端据此切换至人工客服等待状态。 */
    public static AgentStreamResponseVO handoff(String content, String conversationId, String humanSessionId) {
        return handoff(content, conversationId, humanSessionId, null);
    }

    public static AgentStreamResponseVO handoff(String content, String conversationId,
                                                String humanSessionId, Long messageId) {
        return new AgentStreamResponseVO("human_handoff", content, true, conversationId,
            humanSessionId, messageId, null, "human_handoff");
    }
}
