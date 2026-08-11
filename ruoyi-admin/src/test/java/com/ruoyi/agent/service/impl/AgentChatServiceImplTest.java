package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.config.AgentProperties;
import com.ruoyi.agent.service.IAgentKnowledgeService;
import com.ruoyi.agent.tools.AgentCarSpecTool;
import com.ruoyi.agent.tools.AgentStoreTool;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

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
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        AgentCarSpecTool carSpecTool = mock(AgentCarSpecTool.class);
        AgentStoreTool storeTool = mock(AgentStoreTool.class);
        when(requestSpec.tools(carSpecTool, storeTool)).thenReturn(requestSpec);
        when(requestSpec.user("你好")).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("你好，我是 DeepSeek。");

        AgentProperties agentProperties = new AgentProperties();
        agentProperties.setSystemPromptResource(new ByteArrayResource(SYSTEM_PROMPT.getBytes(StandardCharsets.UTF_8)));
        IAgentKnowledgeService knowledgeService = mock(IAgentKnowledgeService.class);
        when(knowledgeService.search("你好")).thenReturn(Collections.emptyList());
        AgentChatServiceImpl service = new AgentChatServiceImpl(chatClientBuilder, agentProperties,
            knowledgeService, carSpecTool, storeTool);

        assertEquals("你好，我是 DeepSeek。", service.chat("你好"));
        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(promptCaptor.capture());
        assertTrue(promptCaptor.getValue().startsWith(SYSTEM_PROMPT));
        verify(requestSpec).user("你好");
    }
}
