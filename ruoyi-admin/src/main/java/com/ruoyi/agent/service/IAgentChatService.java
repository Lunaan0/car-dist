package com.ruoyi.agent.service;

/** Agent 对话能力的业务边界。 */
public interface IAgentChatService {

    /**
     * 向当前配置的聊天模型发送一条消息。
     *
     * @param message 用户输入的原始消息
     * @return 模型返回的原始文本
     */
    String chat(String message);
}
