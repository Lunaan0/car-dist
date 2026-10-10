package com.ruoyi.server.provider.money;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.config.MoneyGatewayProperties.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/** 配置缺失不回退 Mock；历史查单使用流水固化的版本，而非当前默认商户。 */
@Component
@RequiredArgsConstructor
public class MoneyConfigurationRegistry {
    public enum Purpose { PAYMENT, PAYOUT }
    private final MoneyGatewayProperties properties;

    public String activeProfileId(Provider provider, Purpose purpose) {
        return provider == Provider.ALIPAY
            ? (purpose == Purpose.PAYMENT ? properties.getAlipayPaymentProfile() : properties.getAlipayPayoutProfile())
            : (purpose == Purpose.PAYMENT ? properties.getWechatPaymentProfile() : properties.getWechatPayoutProfile());
    }

    public MerchantProfile requireActive(Provider provider, Purpose purpose) {
        MerchantProfile profile = require(activeProfileId(provider, purpose), provider);
        if (purpose == Purpose.PAYMENT ? !profile.isPaymentEnabled() : !profile.isPayoutEnabled()) {
            throw new ServiceException("当前资金渠道未启用");
        }
        if (profile.getMode() != Mode.MOCK) {
            requireHttps(purpose == Purpose.PAYMENT ? profile.getPaymentNotifyUrl() : profile.getPayoutNotifyUrl());
            if (purpose == Purpose.PAYOUT && provider == Provider.WECHAT && blank(profile.getTransferSceneId())) {
                throw new ServiceException("微信转账场景未配置");
            }
            if (purpose == Purpose.PAYOUT && provider == Provider.ALIPAY && blank(profile.getAppCertPath())) {
                throw new ServiceException("支付宝出款需配置证书模式");
            }
        }
        return profile;
    }

    public MerchantProfile require(String profileId, Provider provider) {
        MerchantProfile p = blank(profileId) ? null : properties.getProfiles().get(profileId);
        if (p == null || p.getProvider() != provider || p.getMode() == null) {
            throw new ServiceException("资金渠道配置版本不存在或不匹配");
        }
        boolean production = properties.getDeployment() == Deployment.PRODUCTION;
        // 生产进程只能访问生产商户；开发进程同样不能意外调用真实出款。
        if (production != (p.getMode() == Mode.PRODUCTION)) {
            throw new ServiceException("资金渠道环境与部署环境不匹配");
        }
        if (p.getMode() == Mode.MOCK) {
            if (!properties.isMockAllowed()) throw new ServiceException("当前部署禁止模拟资金操作");
            return p;
        }
        if (provider == Provider.WECHAT && p.getMode() == Mode.SANDBOX) {
            throw new ServiceException("微信渠道不支持支付宝式沙箱环境");
        }
        if (blank(p.getAppId()) || blank(p.getMerchantId())) throw new ServiceException("商户应用或商户号未配置");
        requireFile(p.getPrivateKeyPath());
        if (provider == Provider.ALIPAY) {
            if (!blank(p.getAppCertPath())) {
                requireFile(p.getAppCertPath());
                requireFile(p.getPlatformCertPath());
                requireFile(p.getRootCertPath());
            } else {
                requireFile(p.getPlatformPublicKeyPath());
            }
        } else {
            requireFile(p.getPlatformPublicKeyPath());
            if (blank(p.getMerchantCertificateSerialNo()) || blank(p.getPlatformKeyId())
                || p.getApiV3Key() == null || p.getApiV3Key().getBytes(java.nio.charset.StandardCharsets.UTF_8).length != 32) {
                throw new ServiceException("微信证书序列号、公钥标识或 APIv3 密钥配置不完整");
            }
        }
        return p;
    }

    private void requireFile(String filename) {
        try {
            if (!blank(filename) && Files.isRegularFile(Path.of(filename)) && Files.isReadable(Path.of(filename))) return;
        } catch (RuntimeException ignored) { }
        throw new ServiceException("资金渠道证书或密钥文件未配置或不可读");
    }

    public MerchantProfile requireMockPayout(String profileId, Provider provider) {
        MerchantProfile profile = require(profileId, provider);
        if (profile.getMode() != Mode.MOCK || !properties.isMockPayoutEnabled()) {
            throw new ServiceException("独立模拟出款尚未启用");
        }
        return profile;
    }

    private void requireHttps(String value) {
        try {
            URI uri = URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && uri.getUserInfo() == null && uri.getFragment() == null) return;
        } catch (RuntimeException ignored) { }
        throw new ServiceException("资金渠道必须配置 HTTPS 通知地址");
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }
}
