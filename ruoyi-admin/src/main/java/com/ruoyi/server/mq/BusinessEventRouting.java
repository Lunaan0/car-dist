package com.ruoyi.server.mq;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** RabbitMQ 路由键与责任域事件清单。 */
public final class BusinessEventRouting {
    public static final String ORDER_WORKFLOW = "order-workflow";
    public static final String FINANCE_LEDGER = "finance-ledger";
    public static final String REFERRAL_REWARD = "referral-reward";
    public static final String INCOME_PROJECTION = "income-projection";
    public static final String NOTIFICATION = "notification";
    public static final String AFTERSALE_MAINTENANCE = "aftersale-maintenance";
    public static final String CONTRACT_INTEGRATION = "contract-integration";
    public static final String TECHNICIAN_PERFORMANCE = "technician-performance";
    public static final String OBJECT_STORAGE_MAINTENANCE = "object-storage-maintenance";

    /** 稳定支付事实事件名，保留在路由类中便于旧调用方兼容。 */
    public static final String PAYMENT_COMPLETED = BusinessEventTypes.PAYMENT_COMPLETED;
    public static final String PAYMENT_REFUNDED = BusinessEventTypes.PAYMENT_REFUNDED;
    public static final String CAR_DEPOSIT_PAID = BusinessEventTypes.CAR_DEPOSIT_PAID;
    public static final String CAR_FINAL_PAYMENT_PAID = BusinessEventTypes.CAR_FINAL_PAYMENT_PAID;

    public static final String MAINTENANCE_ORDER_COMPLETED = "MAINTENANCE_ORDER_COMPLETED";
    public static final String RESCUE_ORDER_COMPLETED = "RESCUE_ORDER_COMPLETED";
    public static final String ACCESSORY_ORDER_COMPLETED = "ACCESSORY_ORDER_COMPLETED";

    private static final Set<String> TECHNICIAN_PERFORMANCE_EVENT_TYPES = Set.of(
        MAINTENANCE_ORDER_COMPLETED, RESCUE_ORDER_COMPLETED, ACCESSORY_ORDER_COMPLETED);

    private static final Set<String> ORDER_WORKFLOW_EVENT_TYPES = Set.of(
        "CAR_ORDER_CREATED", "CAR_ORDER_CANCELLED", "CONTRACT_SIGNED", "VEHICLE_ALLOCATED",
        CAR_FINAL_PAYMENT_PAID, "PURCHASE_FEES_CONFIRMED", "PURCHASE_FEE_STATUS_CHANGED",
        "LOAN_MATERIALS_SUBMITTED", "LOAN_FINANCE_APPROVED", "LOAN_FINANCE_REJECTED", "LOAN_FINANCE_FUNDED",
        "INSURANCE_POLICY_EFFECTIVE", "LICENSE_PROCESSING", "TEMP_PLATE_RELEASED_FOR_DELIVERY", "LICENSE_COMPLETED",
        "VEHICLE_DELIVERED");

    /** 只包含会建立、冲销或更新财务事实的事件。 */
    private static final Set<String> FINANCE_LEDGER_EVENT_TYPES = Set.of(
        "CAR_ORDER_CANCELLED", CAR_DEPOSIT_PAID, CAR_FINAL_PAYMENT_PAID, "VEHICLE_DELIVERED",
        BusinessEventTypes.DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED,
        MAINTENANCE_ORDER_COMPLETED, "CHARGING_ORDER_COMPLETED", RESCUE_ORDER_COMPLETED,
        PAYMENT_COMPLETED, PAYMENT_REFUNDED,
        "INSURANCE_POLICY_EFFECTIVE");

    /** 推荐奖励仅订阅与收益资格、支付、退款或结算有关的事实。 */
    private static final Set<String> REFERRAL_REWARD_EVENT_TYPES = Set.of(
        "CAR_ORDER_CANCELLED", CAR_DEPOSIT_PAID, CAR_FINAL_PAYMENT_PAID, PAYMENT_REFUNDED,
        "VEHICLE_DELIVERED", "STORE_ACCOUNT_ENABLED", "STORE_REFERRAL_RECONCILE_REQUESTED", "CONTRACT_SIGNED");

    /** 收益投影只接收真正会改变收入展示、报表或统计的事件。 */
    private static final Set<String> INCOME_PROJECTION_EVENT_TYPES = Set.of(
        "CAR_ORDER_CANCELLED", CAR_DEPOSIT_PAID, CAR_FINAL_PAYMENT_PAID, PAYMENT_REFUNDED,
        "VEHICLE_DELIVERED", "STORE_ACCOUNT_ENABLED", "STORE_REFERRAL_RECONCILE_REQUESTED",
        "INCOME_PROJECTION_REFRESH_REQUESTED");

    /** 当前仍由旧 Outbox 编排处理，不能被配置迁移到 MQ 后静默 ACK。 */
    private static final Set<String> LEGACY_ONLY_EVENT_TYPES = Set.of(
        "LOAN_REFERRAL_PAYMENT_WORK_CREATED", "LOAN_SETTLEMENT_WORK_CREATED", "LOAN_SETTLEMENT_PAID");

    /** 只能由 MQ 外部集成消费者处理，旧轮询不得将其标记为已消费。 */
    private static final Set<String> MQ_REQUIRED_EVENT_TYPES = Set.of(
        BusinessEventTypes.QIZONG_CALLBACK_RECEIVED,
        "CONTRACT_ARCHIVE_REQUESTED",
        "OBJECT_STORAGE_CLEANUP_REQUESTED",
        "SALESMAN_PERFORMANCE_NOTIFICATION",
        "SALESMAN_SCENE_NOTIFICATION");

    private static final Set<String> ALL_CORE_EVENT_TYPES = Set.of(
        "CAR_ORDER_CREATED", "CAR_ORDER_CANCELLED", "CONTRACT_SIGNED", "VEHICLE_ALLOCATED",
        CAR_DEPOSIT_PAID, CAR_FINAL_PAYMENT_PAID, "PURCHASE_FEES_CONFIRMED", "PURCHASE_FEE_STATUS_CHANGED",
        "LOAN_MATERIALS_SUBMITTED", "LOAN_FINANCE_APPROVED", "LOAN_FINANCE_REJECTED", "LOAN_FINANCE_FUNDED",
        "INSURANCE_POLICY_EFFECTIVE", "LICENSE_PROCESSING", "TEMP_PLATE_RELEASED_FOR_DELIVERY", "LICENSE_COMPLETED",
        "VEHICLE_DELIVERED", PAYMENT_COMPLETED, PAYMENT_REFUNDED, "STORE_ACCOUNT_ENABLED", "STORE_REFERRAL_RECONCILE_REQUESTED",
        BusinessEventTypes.DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED,
        MAINTENANCE_ORDER_COMPLETED, "CHARGING_ORDER_COMPLETED", RESCUE_ORDER_COMPLETED,
        ACCESSORY_ORDER_COMPLETED,
        "LOAN_REFERRAL_PAYMENT_WORK_CREATED", "LOAN_SETTLEMENT_WORK_CREATED",
        "LOAN_SETTLEMENT_PAID", "INCOME_PROJECTION_REFRESH_REQUESTED");

    private static final Set<String> NOTIFICATION_EVENT_TYPES = Set.of(
        "ORDER_CREATED_NOTIFICATION", "ORDER_DEPOSIT_PAID_NOTIFICATION", "ORDER_CONTRACT_SIGNED_NOTIFICATION",
        "ORDER_VEHICLE_ALLOCATED_NOTIFICATION", "ORDER_READY_FOR_DELIVERY_NOTIFICATION", "ORDER_PAID_NOTIFICATION",
        "ORDER_CANCELLED_NOTIFICATION", "ORDER_DELIVERED_NOTIFICATION", "LEAD_NOTIFICATION", "AFTER_SALE_NOTIFICATION",
        "COMMISSION_SETTLEMENT_CONFIRMED", "COMMISSION_SETTLEMENT_PAID", "SERVICE_ORDER_NOTIFICATION",
        "INSURANCE_RENEWAL_DUE", "SALESMAN_PERFORMANCE_NOTIFICATION", "SALESMAN_SCENE_NOTIFICATION", "BACKEND_SCENE_PUBLISH", "BACKEND_SCENE_PROCESS", "PERSONAL_SCENE_PUBLISH",
        "VEHICLE_MAINTENANCE_NOTIFICATION", "MAINTENANCE_APPOINTMENT_CHANGE_NOTIFICATION", "REPAYMENT_OVERDUE_NOTIFICATION",
        "REPAYMENT_DUE_NOTIFICATION", "DELIVERY_SUBMITTED_FOR_OWNER_CONFIRMATION", "DELIVERY_REJECTED_BY_OWNER",
        "LOAN_MATERIALS_SUBMITTED", "LOAN_FINANCE_APPROVED", "LOAN_FINANCE_REJECTED", "LOAN_FINANCE_FUNDED",
        "PURCHASE_FEES_CONFIRMED", "VEHICLE_DELIVERED");

    /** 对象存储的删除属于提交后的可重试副作用，不能由业务事务或 afterCommit 回调直接执行。 */
    private static final Set<String> OBJECT_STORAGE_MAINTENANCE_EVENT_TYPES = Set.of(
        "OBJECT_STORAGE_CLEANUP_REQUESTED");


    private BusinessEventRouting() {
    }

    public static String routingKey(BusinessEventEnvelope event) {
        return "biz." + normalize(event.getAggregateType()) + "." + normalize(event.getEventType());
    }

    public static String routingKey(String aggregateType, String eventType) {
        return "biz." + normalize(aggregateType) + "." + normalize(eventType);
    }

    public static String eventRoutingPattern(String eventType) {
        return "biz.*." + normalize(eventType);
    }

    public static Set<String> eventTypes(String consumerName) {
        if (NOTIFICATION.equals(consumerName)) {
            return NOTIFICATION_EVENT_TYPES;
        }
        if (AFTERSALE_MAINTENANCE.equals(consumerName)) {
            return Set.of("VEHICLE_DELIVERED");
        }
        if (CONTRACT_INTEGRATION.equals(consumerName)) {
            return Set.of(BusinessEventTypes.QIZONG_CALLBACK_RECEIVED, "CONTRACT_ARCHIVE_REQUESTED");
        }
        if (TECHNICIAN_PERFORMANCE.equals(consumerName)) {
            return TECHNICIAN_PERFORMANCE_EVENT_TYPES;
        }
        if (OBJECT_STORAGE_MAINTENANCE.equals(consumerName)) {
            return OBJECT_STORAGE_MAINTENANCE_EVENT_TYPES;
        }
        if (ORDER_WORKFLOW.equals(consumerName)) return ORDER_WORKFLOW_EVENT_TYPES;
        if (FINANCE_LEDGER.equals(consumerName)) return FINANCE_LEDGER_EVENT_TYPES;
        if (REFERRAL_REWARD.equals(consumerName)) return REFERRAL_REWARD_EVENT_TYPES;
        if (INCOME_PROJECTION.equals(consumerName)) return INCOME_PROJECTION_EVENT_TYPES;
        return Set.of();
    }

    public static Set<String> consumerNames() {
        return Set.of(ORDER_WORKFLOW, FINANCE_LEDGER, REFERRAL_REWARD, INCOME_PROJECTION,
            NOTIFICATION, AFTERSALE_MAINTENANCE, CONTRACT_INTEGRATION, TECHNICIAN_PERFORMANCE,
            OBJECT_STORAGE_MAINTENANCE);
    }

    /**
     * 财务与收益会累积、冲销同一业务事实。前序事件未成功时后序事件必须等待，
     * 不能仅依赖 RabbitMQ 在出现延迟重试后的表面队列顺序。
     */
    public static boolean requiresAggregateSequence(String consumerName) {
        return FINANCE_LEDGER.equals(consumerName)
            || REFERRAL_REWARD.equals(consumerName)
            || INCOME_PROJECTION.equals(consumerName);
    }

    public static Set<String> allKnownEventTypes() {
        Set<String> result = new LinkedHashSet<>(ALL_CORE_EVENT_TYPES);
        result.addAll(NOTIFICATION_EVENT_TYPES);
        result.addAll(OBJECT_STORAGE_MAINTENANCE_EVENT_TYPES);
        result.add("CONTRACT_ARCHIVE_REQUESTED");
        result.add(BusinessEventTypes.QIZONG_CALLBACK_RECEIVED);
        return result;
    }

    /** 明确列出暂未具备 MQ 责任域的事件，供启动校验和灰度配置拒绝使用。 */
    public static Set<String> legacyOnlyEventTypes() {
        return LEGACY_ONLY_EVENT_TYPES;
    }

    public static Set<String> mqRequiredEventTypes() {
        return MQ_REQUIRED_EVENT_TYPES;
    }

    public static Set<String> technicianPerformanceEventTypes() {
        return TECHNICIAN_PERFORMANCE_EVENT_TYPES;
    }

    /**
     * 某些消费者会在其本地事务中产生下一跳 Outbox 事件。迁移源事件时必须同时迁移下一跳，
     * 否则旧链路不会处理 MQ 派生事件，导致收益投影长期积压。
     */
    public static Set<String> requiredMigratedEventTypes(String eventType) {
        if ("CONTRACT_SIGNED".equals(eventType)) {
            return Set.of("INCOME_PROJECTION_REFRESH_REQUESTED");
        }
        return Set.of();
    }

    public static Map<String, Set<String>> consumerEventTypes() {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        for (String consumerName : consumerNames()) {
            result.put(consumerName, eventTypes(consumerName));
        }
        return result;
    }

    /** 管理端展示和人工重试诊断使用的稳定责任域队列名。 */
    public static String queueName(String consumerName) {
        return switch (consumerName) {
            case ORDER_WORKFLOW -> RabbitMqBusinessEventConfiguration.ORDER_WORKFLOW_QUEUE;
            case FINANCE_LEDGER -> RabbitMqBusinessEventConfiguration.FINANCE_LEDGER_QUEUE;
            case REFERRAL_REWARD -> RabbitMqBusinessEventConfiguration.REFERRAL_REWARD_QUEUE;
            case INCOME_PROJECTION -> RabbitMqBusinessEventConfiguration.INCOME_PROJECTION_QUEUE;
            case NOTIFICATION -> RabbitMqBusinessEventConfiguration.NOTIFICATION_QUEUE;
            case AFTERSALE_MAINTENANCE -> RabbitMqBusinessEventConfiguration.AFTERSALE_MAINTENANCE_QUEUE;
            case CONTRACT_INTEGRATION -> RabbitMqBusinessEventConfiguration.CONTRACT_INTEGRATION_QUEUE;
            case TECHNICIAN_PERFORMANCE -> RabbitMqBusinessEventConfiguration.TECHNICIAN_PERFORMANCE_QUEUE;
            case OBJECT_STORAGE_MAINTENANCE -> RabbitMqBusinessEventConfiguration.OBJECT_STORAGE_MAINTENANCE_QUEUE;
            default -> null;
        };
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }
}
