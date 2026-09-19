package com.ruoyi.ai.entity.dto;

/**
 * 小程序智能客服的单轮提问参数。
 *
 * <p>conversationId 由首次回复返回；后续请求原样携带即可让服务端恢复同一会话的上下文。</p>
 */
public record AgentChatRequestDTO(String message, String conversationId) {
}
