package com.ruoyi.extend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * OCPP 设备接入配置。
 *
 * <p>一期以单应用实例方式承接 OCPP 1.6J 连接。设备认证使用独立的握手令牌，
 * 与管理端、App 端的用户令牌隔离，避免设备凭证获得后台接口权限。</p>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "ocpp")
public class OcppProperties {

    /** 是否开放 OCPP WebSocket 入口，默认关闭以避免未配置凭证时暴露设备接口。 */
    private boolean enabled;

    /** 设备握手请求必须携带的 Bearer 令牌，由部署环境注入。 */
    private String accessToken;

    /** BootNotification 成功后返回给充电桩的建议心跳间隔，单位秒。 */
    private int heartbeatIntervalSeconds = 60;

    /** 单条 OCPP JSON 文本报文的最大字节数，防止异常设备占用过多内存。 */
    private int messageSizeLimitBytes = 65536;
}
