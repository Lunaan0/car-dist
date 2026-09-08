package com.ruoyi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 微信商家转账到零钱配置。
 *
 * <p>原生 App 不能假设可调用小程序 API。即使商户凭证完整，也必须显式确认官方提供
 * 当前 App 可用的确认入口后才开放用户确认收款；默认关闭可以防止把未完成的通道暴露给用户。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.finance.wechat-transfer")
public class WechatMerchantTransferProperties {
    /** 总开关，生产默认 false。 */
    private boolean enabled = false;
    /** 仅本地/隔离测试环境使用的模拟 Provider 开关，不能与生产开关混用。 */
    private boolean mockEnabled = false;
    /** 已经验证微信官方支持当前原生 App 的确认入口后才允许为 true。 */
    private boolean nativeAppConfirmationSupported = false;
    /** 微信商户号，真实 Provider 接入时由部署环境注入。 */
    private String merchantId;
    /** 当前商户绑定的 AppID；创建微信转账时必须与用户 openid 的归属一致。 */
    private String appId;
    /** 商户私钥证书序列号，真实 Provider 接入时由部署环境注入。 */
    private String merchantCertificateSerialNo;
    /** API v3 密钥只从环境变量注入，不写入日志或数据库。 */
    private String apiV3Key;
    /** 真实 Provider 回调地址，仅用于部署配置与微信商户平台登记。 */
    private String notifyUrl;
    /** 用户确认超时分钟数；实际以微信接口返回的有效期为准。 */
    private int userConfirmExpireMinutes = 1440;
    /** 定时查询与关闭补偿周期。 */
    private long reconcileFixedDelayMs = 60000L;
}
