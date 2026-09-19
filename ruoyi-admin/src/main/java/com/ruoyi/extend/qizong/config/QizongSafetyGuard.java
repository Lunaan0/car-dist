package com.ruoyi.extend.qizong.config;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Arrays;

/** 企宗电子签配置的启动期安全守卫。 */
@Component
public class QizongSafetyGuard implements SmartInitializingSingleton {
    private final QizongProperties properties;
    private final Environment environment;

    public QizongSafetyGuard(QizongProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean production = Arrays.stream(environment.getActiveProfiles())
            .map(String::trim)
            .map(String::toLowerCase)
            .anyMatch(this::isProductionProfile);
        /* 模拟合同是独立的高风险开关，不能因为真实企宗渠道尚未启用就绕过守卫。 */
        if (properties.isSimulationEnabled()) {
            if (!properties.isSimulationAllowed()) {
                throw new IllegalStateException("企宗电子签模拟合同必须显式设置 QIZONG_SIMULATION_ALLOWED=true");
            }
            if (production) {
                throw new IllegalStateException("生产环境禁止启用企宗电子签模拟合同");
            }
        }
        if (!properties.isEnabled()) return;
        requireText(properties.getEndpoint(), "企宗电子签 API Endpoint");
        requireText(properties.getAppKey(), "企宗电子签 app_key");
        requireText(properties.getAppSecret(), "企宗电子签 app_secret");
        validateEndpoint(properties.getEndpoint());
        if (properties.getH5AllowedHosts() == null || properties.getH5AllowedHosts().isEmpty()) {
            throw new IllegalStateException("企宗电子签 H5 域名白名单未配置");
        }
        validateHosts(properties.getH5AllowedHosts(), "企宗电子签 H5");
        if (properties.getResourceAllowedHosts() == null || properties.getResourceAllowedHosts().isEmpty()) {
            throw new IllegalStateException("企宗电子签 PDF 资源域名白名单未配置");
        }
        validateHosts(properties.getResourceAllowedHosts(), "企宗电子签 PDF 资源");
        if (properties.getTimeout() < 1_000 || properties.getTimeout() > 120_000) {
            throw new IllegalStateException("企宗电子签接口 timeout 必须在 1000~120000 毫秒之间");
        }
        if (production && properties.getEndpoint().toLowerCase().contains("test")) {
            throw new IllegalStateException("生产环境不能使用企宗电子签测试 Endpoint");
        }
    }

    private boolean isProductionProfile(String profile) {
        return "prod".equals(profile)
            || "production".equals(profile)
            || profile.startsWith("prod-")
            || profile.startsWith("prod_")
            || profile.startsWith("prod.")
            || profile.startsWith("production-")
            || profile.startsWith("production_")
            || profile.startsWith("production.");
    }

    private void requireText(String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(name + "未配置");
        }
    }

    private void validateHosts(java.util.List<String> hosts, String label) {
        for (String host : hosts) {
            if (host == null || host.trim().isEmpty() || host.contains("://")
                || host.contains("/") || host.contains("@") || host.contains("#")
                || host.contains("?") || host.contains(":")) {
                throw new IllegalStateException(label + "域名白名单格式无效");
            }
        }
    }

    private void validateEndpoint(String endpoint) {
        try {
            URI uri = URI.create(endpoint.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getHost().isBlank() || uri.getUserInfo() != null || uri.getFragment() != null) {
                throw new IllegalStateException("企宗电子签 Endpoint 必须使用不含用户信息的 HTTPS 地址");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("企宗电子签 Endpoint 格式无效", exception);
        }
    }
}
