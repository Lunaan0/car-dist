package com.ruoyi.agent.model.vo;

/**
 * 智能客服 SSE 流事件的统一数据结构。
 *
 * <p>SSE 协议的 event 字段只描述传输事件；data 中使用该 VO，避免前端依赖裸字符串，
 * 后续增加会话 ID、引用知识或耗时等字段时也不会破坏既有消息解析。</p>
 */
public record AgentStreamResponseVo(String type, String content, boolean completed, String conversationId,
                                    String humanSessionId) {

    /** 模型增量输出的文本片段。 */
    public static AgentStreamResponseVo delta(String content, String conversationId) {
        return new AgentStreamResponseVo("delta", content, false, conversationId, null);
    }

    /** 模型正常结束，不携带正文，前端据此关闭加载状态。 */
    public static AgentStreamResponseVo complete(String conversationId) {
        return new AgentStreamResponseVo("completed", "", true, conversationId, null);
    }

    /**
     * 流式调用异常时返回统一错误事件。
     * 为防止向客户端泄露模型地址、密钥或内部堆栈，只传递可展示的通用提示。
     */
    public static AgentStreamResponseVo error(String content, String conversationId) {
        return new AgentStreamResponseVo("error", content, true, conversationId, null);
    }

    /** AI 检索不到可靠知识时，客户端据此切换至人工客服等待状态。 */
    public static AgentStreamResponseVo handoff(String content, String conversationId, String humanSessionId) {
        return new AgentStreamResponseVo("human_handoff", content, true, conversationId, humanSessionId);
    }
}
