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
    /** 企宗 ChannelCreateFlowSignUrl 按接口规范固定有效 30 分钟，不支持自定义过期时间。 */
    public static final int PROVIDER_SIGN_URL_EXPIRE_SECONDS = 1_800;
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
    private int signUrlExpireSeconds = 1_800;
    /** 本地模拟开关属于合同测试能力，保留在同一配置前缀以兼容现有开发环境。 */
    private boolean simulationEnabled;
    private boolean simulationAllowed;
    private String appJumpUrl;
    /** PDF 未提供回调签名字段；该值用于部署侧回调入口的额外令牌校验（可选）。 */
    private String callbackToken;
    private int callbackReplayTtlSeconds = 604_800;
    /** 企宗返回的 H5 链接主机白名单，空值表示后端拒绝生成可打开的链接。 */
    private List<String> h5AllowedHosts = new ArrayList<>();
    /** 企宗已签 PDF 资源下载主机白名单，空值表示归档消费者拒绝下载。 */
    private List<String> resourceAllowedHosts = new ArrayList<>();
    /** 可由网关注入的回调来源主机白名单；企宗未提供固定网段时不在应用层猜测。 */
    private List<String> callbackAllowedHosts = new ArrayList<>();

    /**
     * 返回供应商真实支持的签署链接有效期。
     *
     * <p>保留 signUrlExpireSeconds 配置字段是为了兼容已有环境变量和配置绑定，
     * 但企宗接口不接受自定义过期秒数，业务响应不能把部署值误报给 App。因此无论
     * 配置填入 600、1800 还是 7200，最终都必须按供应商固定的 1800 秒返回。</p>
     */
    public int effectiveSignUrlExpireSeconds() {
        return PROVIDER_SIGN_URL_EXPIRE_SECONDS;
    }
}
