package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.config.AgentProperties;
import com.ruoyi.agent.model.KnowledgeFragment;
import com.ruoyi.agent.service.IAgentKnowledgeService;
import com.ruoyi.agent.tools.AgentCarSpecTool;
import com.ruoyi.agent.tools.AgentStoreTool;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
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

    @Test
    void shouldKeepAiConversationWhenKnowledgeIsAvailable() {
        IAgentKnowledgeService knowledgeService = mock(IAgentKnowledgeService.class);
        when(knowledgeService.search("车辆贷款需要什么材料"))
            .thenReturn(List.of(new KnowledgeFragment("loan-materials", "贷款材料", "身份证", 0.91D)));

        assertTrue(!newService(knowledgeService)
            .requiresHumanHandoff("车辆贷款需要什么材料", Collections.emptyList()));
    }

    @Test
    void shouldTransferToHumanWhenKnowledgeIsMissingOrUnavailable() {
        IAgentKnowledgeService emptyKnowledge = mock(IAgentKnowledgeService.class);
        when(emptyKnowledge.search("无法检索的问题")).thenReturn(Collections.emptyList());
        assertTrue(newService(emptyKnowledge)
            .requiresHumanHandoff("无法检索的问题", Collections.emptyList()));

        IAgentKnowledgeService unavailableKnowledge = mock(IAgentKnowledgeService.class);
        when(unavailableKnowledge.search("向量库暂不可用"))
            .thenThrow(new IllegalStateException("Redis Stack unavailable"));
        assertTrue(newService(unavailableKnowledge)
            .requiresHumanHandoff("向量库暂不可用", Collections.emptyList()));
    }

    @Test
    void shouldRecognizeExplicitHandoffBeforeKnowledgeSearch() {
        IAgentKnowledgeService knowledgeService = mock(IAgentKnowledgeService.class);
        AgentChatServiceImpl service = newService(knowledgeService);

        assertTrue(service.isExplicitHumanHandoff(" 转 人 工！ "));
        assertTrue(service.isExplicitHumanHandoff("我要找人工客服。"));
        assertTrue(!service.isExplicitHumanHandoff("不要转人工"));
        assertTrue(!service.isExplicitHumanHandoff("人工客服几点下班"));
        verifyNoInteractions(knowledgeService);
    }

    private AgentChatServiceImpl newService(IAgentKnowledgeService knowledgeService) {
        AgentProperties properties = new AgentProperties();
        properties.setSystemPromptResource(new ByteArrayResource(SYSTEM_PROMPT.getBytes(StandardCharsets.UTF_8)));
        return new AgentChatServiceImpl(mock(ChatClient.Builder.class), properties, knowledgeService,
            mock(AgentCarSpecTool.class), mock(AgentStoreTool.class));
    }
}
