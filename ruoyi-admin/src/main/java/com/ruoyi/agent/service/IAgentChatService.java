package com.ruoyi.agent.service;

import reactor.core.publisher.Flux;
import com.ruoyi.agent.model.AgentContextMessage;
import com.ruoyi.agent.model.AgentUserProfile;
import java.util.List;

/** Agent 对话能力的业务边界。 */
public interface IAgentChatService {

    /**
     * 向当前配置的聊天模型发送一条消息。
     *
     * @param message 用户输入的原始消息
     * @return 模型返回的原始文本
     */
    String chat(String message);

    /** 以流式文本返回回答，供 SSE 客户端逐段显示。 */
    Flux<String> streamChat(String message);
    Flux<String> streamChat(String message, List<AgentContextMessage> context);
    Flux<String> streamChat(String message, List<AgentContextMessage> context, AgentUserProfile profile);
    Flux<String> streamChat(String message, List<AgentContextMessage> context, AgentUserProfile profile, String memorySummary);
}
