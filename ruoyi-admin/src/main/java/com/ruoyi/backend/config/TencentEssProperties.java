package com.ruoyi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 部署级腾讯 ESS 全局凭证与回调配置。
 *
 * <p>企业身份、印章和模板 ID 归属于由数据库管理的公司与合同模板记录，
 * 本类刻意不维护任何企业映射表。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "tencent.ess")
public class TencentEssProperties {
    private boolean enabled;
    /** 仅本地或测试使用；开启后合同在项目内模拟签署，生产环境必须保持 false。 */
    private boolean simulationEnabled;
    /**
     * 模拟签署的二次环境确认。必须与 simulationEnabled 同时开启，防止部署系统误带单个开关后
     * 直接绕过第三方电子签；生产 Profile 即使配置为 true 也会被安全守卫拒绝启动。
     */
    private boolean simulationAllowed;
    private String secretId;
    private String secretKey;
    private String region = "";
    /** 腾讯 ESS API 接入域名；测试联调使用 ess.test.ess.tencent.cn，生产由部署配置覆盖。 */
    private String endpoint = "ess.test.ess.tencent.cn";
    /** 测试文件接口域名，保留给需要直接下载文件接口的扩展能力。 */
    private String fileEndpoint = "file.test.ess.tencent.cn";
    private String callbackVerifyToken;
    private String callbackEncryptionKey;
    /** 回调业务时间允许早于当前时间的最大秒数，超过后拒绝处理。 */
    private Integer callbackMaxAgeSeconds = 604800;
    /** 回调业务时间允许晚于当前时间的最大秒数，用于容忍供应商和本机的轻微时钟偏差。 */
    private Integer callbackFutureSkewSeconds = 300;
    /** 已成功处理的相同回调报文在 Redis 中保留的秒数。 */
    private Integer callbackReplayTtlSeconds = 604800;
    private String appJumpUrl;
    private Integer signUrlExpireSeconds = 1800;
}
