package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.config.AgentProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentChatServiceImplTest {

    private static final String SYSTEM_PROMPT = "蓝驰 AI 助手系统提示词";

    @Test
    void shouldReturnChatClientContentForInputMessage() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec responseSpec = mock(ChatClient.CallResponseSpec.class);

        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(SYSTEM_PROMPT)).thenReturn(requestSpec);
        when(requestSpec.user("你好")).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("你好，我是 DeepSeek。");

        AgentProperties agentProperties = new AgentProperties();
        agentProperties.setSystemPromptResource(new ByteArrayResource(SYSTEM_PROMPT.getBytes(StandardCharsets.UTF_8)));
        AgentChatServiceImpl service = new AgentChatServiceImpl(chatClientBuilder, agentProperties);

        assertEquals("你好，我是 DeepSeek。", service.chat("你好"));
        verify(requestSpec).system(SYSTEM_PROMPT);
        verify(requestSpec).user("你好");
    }
}
