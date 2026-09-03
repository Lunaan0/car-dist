package com.ruoyi.backend.mq;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RabbitMQ 异步事件开关与可靠投递参数。
 *
 * <p>默认全部关闭 RabbitMQ 路径并保留旧 Outbox 消费器，保证部署尚未提供消息代理时核心业务仍可运行。
 * 新旧链路是否处理某个事件由 {@code migratedEventTypes} 决定，而不是由消费者总开关隐式决定。
 * {@code publisherEnabled} 只控制 Outbox Relay；消费者的失败补偿仍可使用 Rabbit 发布器。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "dist.mq")
public class DistMqProperties {
    private boolean enabled;
    private boolean publisherEnabled;
    private boolean consumerEnabled;
    private boolean legacyOutboxConsumerEnabled = true;
    /** 已迁移到 RabbitMQ 的事件类型，未包含的事件仍由旧 Outbox 编排处理。 */
    private Set<String> migratedEventTypes = new LinkedHashSet<>();
    private long relayFixedDelayMs = 3000L;
    private long publisherConfirmTimeoutMs = 10000L;
    private long publisherReturnSettlementMs = 100L;
    private int consumerMaxRetryCount = 5;
    /**
     * Retry Dispatcher 自身的发布失败上限。它与消费者业务失败上限分开：前者表示“人工重投
     * 请求尚未可靠送达 RabbitMQ”，达到上限后必须回到可见死信，不能无限占用调度线程。
     */
    private int retryRequestMaxRetryCount = 5;
    /** 默认重试阶梯：2 秒、10 秒、30 秒、2 分钟、10 分钟。 */
    private List<Long> consumerRetryDelaysMs = new ArrayList<>(List.of(2000L, 10000L, 30000L, 120000L, 600000L));
    /** 同一事件被另一实例持有处理租约时的短暂延后时间。 */
    private long processingLeaseRetryDelayMs = 2000L;
    /** 业务处理最长租约。超时后允许 RabbitMQ 重投由其他实例接管。 */
    private long consumerClaimLeaseMs = 300000L;

    /**
     * 环境变量未设置时占位符可能绑定为 {@code [""]} 或 {@code ["[]"]}；先统一清理，
     * 再按 MQ 是否完整启用决定是否套用支付事件默认迁移，避免注册表、Relay 和旧任务读取到不一致的集合。
     */
    public Set<String> getMigratedEventTypes() {
        if (migratedEventTypes == null || migratedEventTypes.isEmpty()) {
            return defaultPaymentMigration();
        }
        Set<String> cleaned = migratedEventTypes.stream()
            .filter(value -> value != null && !value.isBlank())
            .map(String::trim)
            .filter(value -> !"[]".equals(value))
            .collect(Collectors.toCollection(LinkedHashSet::new));
        return cleaned.isEmpty() ? defaultPaymentMigration() : cleaned;
    }

    /**
     * RabbitMQ 三项能力全部打开时，支付事实默认迁移到财务消费者，避免旧环境的空迁移名单
     * 让配件利润继续等整点对账；MQ 未完全启用时返回空集合，由旧 Outbox 负责兜底。
     */
    private Set<String> defaultPaymentMigration() {
        if (enabled && publisherEnabled && consumerEnabled) {
            return new LinkedHashSet<>(Set.of(
                BusinessEventTypes.PAYMENT_COMPLETED,
                BusinessEventTypes.PAYMENT_REFUNDED));
        }
        return Set.of();
    }

    /**
     * 按从 1 开始的失败次数获取延迟。配置缺失或配置项不足时复用最后一个延迟，避免无限立即重试。
     */
    public long retryDelayMsFor(int retryCount) {
        if (consumerRetryDelaysMs == null || consumerRetryDelaysMs.isEmpty()) {
            return 10000L;
        }
        int index = Math.max(0, Math.min(retryCount - 1, consumerRetryDelaysMs.size() - 1));
        Long delay = consumerRetryDelaysMs.get(index);
        return delay == null || delay < 0 ? 10000L : delay;
    }

    public boolean isMigratedEventType(String eventType) {
        return eventType != null && getMigratedEventTypes().contains(eventType);
    }

    /**
     * MQ 必投命令不属于可选灰度范围。它们已经被旧轮询明确排除，发布器运行时必须自动纳入 Relay，
     * 否则漏配环境变量会让合同归档等外部集成事件永久积压在 Outbox。
     */
    public Set<String> getRelayEventTypes() {
        Set<String> eventTypes = new LinkedHashSet<>(getMigratedEventTypes());
        eventTypes.addAll(BusinessEventRouting.mqRequiredEventTypes());
        return eventTypes;
    }
}
