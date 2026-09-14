package com.ruoyi.backend.config;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * 腾讯电子签高风险开关的启动期安全守卫。
 *
 * <p>模拟签署会直接产生合同和业务生效事实，因此不能只依赖一个容易被复制到部署环境的开关。
 * 本地或测试环境必须同时显式确认；生产 Profile 则无条件禁止模拟，避免配置错误变成签署绕过。</p>
 */
@Component
public class TencentEssSafetyGuard implements SmartInitializingSingleton {
    private final TencentEssProperties properties;
    private final Environment environment;

    public TencentEssSafetyGuard(TencentEssProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean production = Arrays.stream(environment.getActiveProfiles())
            .map(String::trim)
            .map(String::toLowerCase)
            .anyMatch(this::isProductionProfile);
        if (properties.isEnabled()) {
            requireText(properties.getEndpoint(), "腾讯电子签 API Endpoint");
            requireText(properties.getSecretId(), "腾讯电子签 SecretId");
            requireText(properties.getSecretKey(), "腾讯电子签 SecretKey");
            requireText(properties.getCallbackVerifyToken(), "腾讯电子签回调验签令牌");
            requireText(properties.getCallbackEncryptionKey(), "腾讯电子签回调加密密钥");
            if (properties.getCallbackEncryptionKey().getBytes(java.nio.charset.StandardCharsets.UTF_8).length != 32) {
                throw new IllegalStateException("腾讯电子签回调加密密钥必须为32字节");
            }
            if (production && properties.getEndpoint().toLowerCase().contains(".test.")) {
                throw new IllegalStateException("生产环境不能使用腾讯电子签测试 Endpoint");
            }
        }
        if (!properties.isSimulationEnabled()) {
            return;
        }
        if (!properties.isSimulationAllowed()) {
            throw new IllegalStateException(
                "腾讯电子签模拟模式缺少环境确认，请仅在本地或测试环境设置 TENCENT_ESS_SIMULATION_ALLOWED=true");
        }
        if (production) {
            throw new IllegalStateException("生产环境禁止启用腾讯电子签模拟模式");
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
}
