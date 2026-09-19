package com.ruoyi.ai.service;

import reactor.core.publisher.Flux;
import com.ruoyi.ai.entity.domain.AgentContextMessage;
import com.ruoyi.ai.entity.domain.AgentUserProfile;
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

    /** 判断用户是否明确要求转接人工客服，命中后不得继续调用向量检索或大模型。 */
    boolean isExplicitHumanHandoff(String message);

    /**
     * 判断当前问题是否缺少可供 AI 依据的向量知识。
     * 该判断在模型调用前完成，避免模型在没有业务依据时自行补全价格、时效等信息。
     */
    boolean requiresHumanHandoff(String message, List<AgentContextMessage> context);
}
