package com.ruoyi.server.provider.money;

import com.alipay.api.AlipayClient;
import com.alipay.api.AlipayConfig;
import com.alipay.api.AlipayApiException;
import com.alipay.api.DefaultAlipayClient;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 官方 SDK 负责请求签名及响应验签；配置 ID 必须随证书轮换新增，不能原地改写旧版本。 */
@Component
@RequiredArgsConstructor
public class AlipaySdkClientFactory {
    private final MoneyConfigurationRegistry configurations;
    private final Map<String, AlipayClient> clients = new ConcurrentHashMap<>();

    public AlipayClient get(String profileId) {
        MerchantProfile profile = configurations.require(profileId, Provider.ALIPAY);
        if (profile.getMode() == Mode.MOCK) throw new ServiceException("模拟交易不能调用支付宝网关");
        return clients.computeIfAbsent(profileId, ignored -> create(profile));
    }

    private AlipayClient create(MerchantProfile profile) {
        AlipayConfig config = new AlipayConfig();
        config.setServerUrl(profile.getMode() == Mode.SANDBOX
            ? "https://openapi-sandbox.dl.alipaydev.com/gateway.do" : "https://openapi.alipay.com/gateway.do");
        config.setAppId(profile.getAppId());
        config.setPrivateKey(readKey(profile.getPrivateKeyPath()));
        config.setCharset("UTF-8");
        config.setFormat("json");
        config.setSignType("RSA2");
        config.setConnectTimeout(5000);
        config.setReadTimeout(10000);
        if (certificateMode(profile)) {
            config.setAppCertPath(profile.getAppCertPath());
            config.setAlipayPublicCertPath(profile.getPlatformCertPath());
            config.setRootCertPath(profile.getRootCertPath());
        } else {
            config.setAlipayPublicKey(readKey(profile.getPlatformPublicKeyPath()));
        }
        try { return new DefaultAlipayClient(config); }
        catch (AlipayApiException | RuntimeException e) { throw new ServiceException("支付宝证书或密钥配置无效"); }
    }

    public static boolean certificateMode(MerchantProfile p) { return p.getAppCertPath() != null && !p.getAppCertPath().isBlank(); }
    public static String readKey(String filename) {
        try {
            return Files.readString(Path.of(filename), StandardCharsets.UTF_8)
                .replaceAll("-----BEGIN [A-Z ]+-----|-----END [A-Z ]+-----|\\s", "");
        } catch (Exception e) { throw new ServiceException("支付密钥文件不可读取"); }
    }
}
