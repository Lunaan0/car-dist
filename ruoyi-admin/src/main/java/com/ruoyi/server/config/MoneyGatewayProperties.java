package com.ruoyi.server.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 收款/出款分别选配置版本；流水保存版本名，切换默认配置不改变历史交易路由。 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.money")
public class MoneyGatewayProperties {
    public enum Provider { ALIPAY, WECHAT }
    public enum Mode { MOCK, SANDBOX, PRODUCTION }
    public enum Deployment { DEVELOPMENT, TEST, PRODUCTION }

    private Deployment deployment = Deployment.DEVELOPMENT;
    /** 迁移和渠道参数准备完成后显式开启新编排。 */
    private boolean enabled;
    private boolean mockAllowed;
    /** 独立 Mock 出款表迁移后显式启用；不代表沙箱或真实转账已验证。 */
    private boolean mockPayoutEnabled;
    /** 回调表迁移后单独开启，关闭新交易不停止已验签通知及历史核销。 */
    private boolean callbackEnabled;
    /** 回调处理启用后默认监控积压；告警只输出固定指标，不包含通知原文。 */
    private boolean callbackAlertEnabled = true;
    private long callbackAlertLogIntervalMs = 300000;
    /** 收退款历史查单独立于新交易；迁移及配置验收后启用。 */
    private boolean paymentReconcileEnabled;
    /** 迁移完成后单独开启；关闭新交易不应停止历史出款查单与核销。 */
    private boolean payoutReconcileEnabled;
    /** 告警只读取已启用的历史补偿表，开关关闭时不访问未迁移表。 */
    private boolean reconcileAlertEnabled = true;
    private long reconcileAlertLogIntervalMs = 300000;
    private int reconcileOverdueMinutes = 60;
    private int reconcileStaleQueryMinutes = 30;
    /** 全部实例共享同一 Redis；额度按商户合并，不因配置版本轮换增加。 */
    private int channelRequestsPerSecond = 10;
    private String alipayPaymentProfile;
    private String wechatPaymentProfile;
    private String alipayPayoutProfile;
    private String wechatPayoutProfile;
    private Map<String, MerchantProfile> profiles = new LinkedHashMap<>();
    /** 提现账户使用独立 AES 密钥环；轮换时保留旧版本，以便解密在途出款快照。 */
    private String accountEncryptionKeyId;
    private Map<String, String> accountEncryptionKeys = new LinkedHashMap<>();

    // 不生成 toString，避免日志意外打印 APIv3 密钥等凭证。
    @Getter
    @Setter
    public static class MerchantProfile {
        private Provider provider;
        private Mode mode;
        private boolean paymentEnabled;
        private boolean payoutEnabled;
        private String appId;
        private String merchantId;
        private String privateKeyPath;
        private String platformPublicKeyPath;
        private String appCertPath;
        private String platformCertPath;
        private String rootCertPath;
        private String merchantCertificateSerialNo;
        private String platformKeyId;
        private String apiV3Key;
        private String paymentNotifyUrl;
        private String refundNotifyUrl;
        private String payoutNotifyUrl;
        private String transferSceneId;
        private String transferSceneName;
        private Map<String, String> transferSceneReportInfos = new LinkedHashMap<>();
    }
}
