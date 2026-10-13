package com.ruoyi.ai.config;

import com.ruoyi.ai.service.impl.AgentSystemPromptService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 首次部署时从资源文件创建系统提示词 V1；后续重启不会覆盖后台发布版本。 */
@Slf4j
@Component
public class AgentSystemPromptBootstrap implements ApplicationRunner {
    private final AgentSystemPromptService promptService;

    public AgentSystemPromptBootstrap(AgentSystemPromptService promptService) {
        this.promptService = promptService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            promptService.ensureInitialVersion();
        } catch (RuntimeException exception) {
            // 初始化失败时聊天服务仍可回退读取原始资源，日志不包含提示词正文。
            log.warn("AI 客服系统提示词初始化失败，将在本次运行中回退到 classpath 资源，原因={}", exception.getMessage());
        }
    }
}
