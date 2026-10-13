package com.ruoyi.ai.service;

import reactor.core.publisher.Flux;
import com.ruoyi.ai.entity.domain.AgentContextMessage;
import com.ruoyi.ai.entity.domain.AgentUserProfile;
import com.ruoyi.ai.entity.domain.KnowledgeFragment;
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
    Flux<String> streamChat(String message, List<AgentContextMessage> context, AgentUserProfile profile,
                            String memorySummary, List<KnowledgeFragment> knowledge);

    /** 在调用模型前检索本轮知识；Controller 可将结果传回流式调用，避免重复访问向量库。 */
    List<KnowledgeFragment> retrieveKnowledge(String message, List<AgentContextMessage> context);

    /** 判断用户是否明确要求转接人工客服，命中后不得继续调用向量检索或大模型。 */
    boolean isExplicitHumanHandoff(String message);

    /** 对问候、感谢和告别等无需知识检索的短消息返回即时回复；无匹配时返回 null。 */
    String simpleGreetingResponse(String message);

    /**
     * 判断当前问题是否缺少可供 AI 依据的向量知识。
     * 该判断在模型调用前完成，避免模型在没有业务依据时自行补全价格、时效等信息。
     */
    boolean requiresHumanHandoff(String message, List<AgentContextMessage> context);
}
