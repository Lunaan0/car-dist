package com.ruoyi.extend.qizong.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 企宗电子签部署级配置。密钥只允许从环境变量或未提交的 .env 注入。 */
@Data
@Component
@ConfigurationProperties(prefix = "qizong.electronic-sign")
public class QizongProperties {
    /** 是否允许访问企宗接口。关闭时只能使用本地模拟提供方。 */
    private boolean enabled;
    private String endpoint = "https://openapi.qizongyun.com";
    private String appKey;
    private String appSecret;
    /** 企宗当前文档要求 version 允许传空字符串；如供应商启用版本号可由部署配置覆盖。 */
    private String version = "";
    private String format = "json";
    private String timeZone = "Asia/Shanghai";
    private int connectTimeoutMs = 10_000;
    private int readTimeoutMs = 20_000;
    /** 单次接口调用的总超时；未配置时沿用 readTimeoutMs。 */
    private int timeout = 20_000;
    /** 本地模拟开关属于合同测试能力，保留在同一配置前缀以兼容现有开发环境。 */
    private boolean simulationEnabled;
    private boolean simulationAllowed;
    /** 企宗电子签微信小程序 AppId。企宗接口文档当前给出的值为 wxa023b292fd19d41d。 */
    private String miniProgramAppId = "wxa023b292fd19d41d";
    /**
     * 原生 App 调起微信小程序时使用的原始 ID。企宗文档当前将其写作 wxa... AppId，
     * 因此未单独配置时允许沿用 miniProgramAppId；若企宗后续提供独立原始 ID，可覆盖此值。
     */
    private String miniProgramOriginalId;
    /** PDF 未提供回调签名字段；该值用于部署侧回调入口的额外令牌校验（可选）。 */
    private String callbackToken;
    private int callbackReplayTtlSeconds = 604_800;
    /** 企宗已签 PDF 资源下载主机白名单，空值表示归档消费者拒绝下载。 */
    private List<String> resourceAllowedHosts = new ArrayList<>();
    /** 可由网关注入的回调来源主机白名单；企宗未提供固定网段时不在应用层猜测。 */
    private List<String> callbackAllowedHosts = new ArrayList<>();

    public String effectiveMiniProgramOriginalId() {
        return miniProgramOriginalId == null || miniProgramOriginalId.isBlank()
            ? (miniProgramAppId == null ? "" : miniProgramAppId.trim())
            : miniProgramOriginalId.trim();
    }
}
