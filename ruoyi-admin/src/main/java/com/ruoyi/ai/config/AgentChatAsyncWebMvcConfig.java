package com.ruoyi.ai.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 为智能客服 SSE 接口配置受限的 Spring MVC 异步执行器。
 *
 * <p>复用项目已有线程池，避免 Spring MVC 为长连接请求持续创建无界线程。</p>
 */
@Configuration
public class AgentChatAsyncWebMvcConfig implements WebMvcConfigurer {

    private final AsyncTaskExecutor asyncTaskExecutor;

    public AgentChatAsyncWebMvcConfig(@Qualifier("threadPoolTaskExecutor") AsyncTaskExecutor asyncTaskExecutor) {
        this.asyncTaskExecutor = asyncTaskExecutor;
    }

    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.setTaskExecutor(asyncTaskExecutor);
        configurer.setDefaultTimeout(120_000L);
    }
}
