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
    private String secretId;
    private String secretKey;
    private String region = "";
    private String callbackVerifyToken;
    private String callbackEncryptionKey;
    private String appJumpUrl;
    private Integer signUrlExpireSeconds = 1800;
}
