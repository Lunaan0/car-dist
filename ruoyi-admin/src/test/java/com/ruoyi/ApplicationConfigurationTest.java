package com.ruoyi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 防止 IDE 或 Maven 构建漏拷贝 application.yml 后，令牌过滤器在 Tomcat 初始化阶段因
 * token.header 缺失而导致整个应用无法启动。
 */
class ApplicationConfigurationTest {

    @Test
    void shouldLoadTokenPropertiesFromPackagedApplicationYaml() throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
            .load("application", new ClassPathResource("application.yml"));

        assertEquals("Authorization", sources.get(0).getProperty("token.header"));
    }
}
