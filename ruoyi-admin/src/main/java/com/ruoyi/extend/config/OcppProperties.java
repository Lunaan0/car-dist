package com.ruoyi.extend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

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

    /**
     * 按 chargePointId 配置的独立设备令牌。配置非空时，未配置令牌的设备一律拒绝接入，
     * 不会退回使用全局 accessToken，避免单台设备泄露影响全部充电桩。
     */
    private Map<String, String> chargePointTokens = new HashMap<>();

    /** 生产环境默认要求 HTTPS/WSS；本地联调若使用 ws:// 必须显式关闭，不能依赖隐式降级。 */
    private boolean requireSecureTransport = true;

    /** 仅当请求来自受控反向代理且其确实清理了外部伪造头时，才允许读取 X-Forwarded-Proto。 */
    private boolean trustForwardedHeaders;

    /**
     * 是否允许没有 transactionId 的 MeterValues 计入当前订单。默认关闭，防止延迟、串线或伪造遥测写入错误订单；
     * 对不支持该字段的旧桩只能在完成联调评估后显式开启。
     */
    private boolean allowMeterValuesWithoutTransactionId;

    /** 设备时间相对平台允许的最大未来偏差，超过后拒绝写入实时与订单快照。 */
    private int maximumClockSkewSeconds = 300;

    /**
     * 获取当前设备可用的握手令牌。配置独立令牌后不允许降级为全局令牌。
     */
    public String resolveAccessToken(String chargePointId) {
        return chargePointTokens.isEmpty() ? accessToken : chargePointTokens.get(chargePointId);
    }

    /** BootNotification 成功后返回给充电桩的建议心跳间隔，单位秒。 */
    private int heartbeatIntervalSeconds = 60;

    /** 单条 OCPP JSON 文本报文的最大字节数，防止异常设备占用过多内存。 */
    private int messageSizeLimitBytes = 65536;

    /**
     * 仅用于本地联调的 SEM 自动模拟配置。
     * 生产环境保持关闭，由真实充电桩主动连接平台；不能通过 App 请求传入脚本路径或命令。
     */
    private Simulator simulator = new Simulator();

    @Data
    public static class Simulator {

        /** 是否在 App 成功创建充电订单后自动拉起本地 SEM 模拟进程。 */
        private boolean enabled;

        /**
         * 本地模拟桩白名单。留空时，所有由 App 创建的本地充电订单都会按其实际桩号启动模拟；
         * 配置具体桩号时仅允许该桩启动，用于与真实设备混合联调时隔离模拟流量。
         */
        private String pileNo;

        /** 相对于 ruoyi-admin 运行目录的 PowerShell 启动脚本位置。 */
        private String startScript = "sem/scripts/start-a2-auto-charge.ps1";

        /** 单次模拟充电时长，单位秒；结束后用户仍需在 App 端确认结束订单。 */
        private int durationSeconds = 600;

        /** 模拟桩恒功率上限，单位瓦。 */
        private int powerWatts = 60000;

        /** 模拟桩遥测上报间隔，单位秒。 */
        private int meterIntervalSeconds = 60;

        /** DC 模拟初始电池荷电状态，单位百分比。 */
        private int socStart = 20;

        /** DC 模拟目标电池荷电状态，单位百分比。 */
        private int socEnd = 80;

        /** DC 模拟电池容量，单位 Wh。 */
        private int batteryCapacityWh = 60000;
    }
}
