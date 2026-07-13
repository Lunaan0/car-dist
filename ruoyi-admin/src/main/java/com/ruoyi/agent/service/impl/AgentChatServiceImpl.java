package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.config.AgentProperties;
import com.ruoyi.agent.service.IAgentChatService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * 基于 Spring AI 的 Agent 对话服务实现。
 *
 * <p>模型 SDK 的调用细节集中在服务层，Controller 不直接依赖 ChatClient。后续接入 RAG Advisor、
 * 会话记忆或业务权限过滤时，只需要扩展该服务，不会改变 HTTP 接口的职责。</p>
 */
@Service
public class AgentChatServiceImpl implements IAgentChatService {

    private final ChatClient chatClient;
    private final AgentProperties agentProperties;

    /**
     * Spring AI 自动配置提供 ChatClient.Builder。此处构建一次客户端并在服务生命周期内复用，
     * 避免每次请求重复创建模型客户端和相关观察组件。
     *
     * @param chatClientBuilder Spring AI 自动配置的客户端构建器
     */
    public AgentChatServiceImpl(ChatClient.Builder chatClientBuilder, AgentProperties agentProperties) {
        this.chatClient = chatClientBuilder.build();
        this.agentProperties = agentProperties;
    }

    @Override
    public String chat(String message) {
        return chatClient.prompt()
            .system(agentProperties.getSystemPrompt())
            .user(message)
            .call()
            .content();
    }
}
