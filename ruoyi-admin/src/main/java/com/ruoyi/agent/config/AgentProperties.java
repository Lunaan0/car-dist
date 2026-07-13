package com.ruoyi.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Agent 模块的可配置行为参数。
 *
 * <p>系统提示词由配置文件集中维护，业务服务只读取该属性，避免将提示词散落在 Controller 或模型调用代码中。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent")
public class AgentProperties {

    /** 系统提示词资源路径，默认从 classpath 的 prompts 目录加载。 */
    private Resource systemPromptResource;

    /**
     * 读取系统提示词正文。
     *
     * <p>提示词放在 resources 中而不是 YAML 内，便于维护长文本并避免因 YAML 转义或缩进改变提示词语义。</p>
     *
     * @return UTF-8 编码的系统提示词
     */
    public String getSystemPrompt() {
        if (systemPromptResource == null) {
            throw new IllegalStateException("未配置 Agent 系统提示词资源");
        }
        try (var inputStream = systemPromptResource.getInputStream()) {
            return StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取 Agent 系统提示词资源", exception);
        }
    }
}
