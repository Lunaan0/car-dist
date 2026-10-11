package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.ruoyi.server.service.impl.DistBusinessAttributionSnapshotServiceImpl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistIncomeAllocation;
import com.ruoyi.server.entity.domain.DistDividendBatch;
import com.ruoyi.server.entity.domain.DistDividendBatchItem;
import com.ruoyi.server.entity.domain.DistFinanceSettlement;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawalItem;
import com.ruoyi.server.entity.domain.DistFinanceSettlementTaxItem;
import com.ruoyi.server.entity.domain.DistFinanceSettlementTaxItemAudit;
import com.ruoyi.server.entity.domain.DistUserBankCard;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistChargingOrder;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.server.mq.BusinessEventTypes;
import com.ruoyi.server.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.server.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.server.entity.dto.FinanceAuditDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalQueryDTO;
import com.ruoyi.server.entity.dto.FinanceLedgerAdjustmentDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementTaxReviewQueryDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementTaxItemSaveDTO;
import com.ruoyi.server.entity.dto.DistReportQueryDTO;
import com.ruoyi.server.entity.dto.CommissionBusinessRuleDTO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.dto.CommissionLevelRateDTO;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.MaintenanceOrderStatus;
import com.ruoyi.server.enums.OrderStatus;
import com.ruoyi.server.enums.RescueOrderStatus;
import com.ruoyi.server.enums.WithdrawalPayoutChannel;
import com.ruoyi.server.enums.WithdrawalPayoutStatus;
import com.ruoyi.server.config.WechatMerchantTransferProperties;
import com.ruoyi.server.provider.wechat.WechatMerchantTransferProvider;
import com.ruoyi.server.entity.dto.WithdrawalTransferRequest;
import com.ruoyi.server.entity.vo.WithdrawalTransferResult;
import com.ruoyi.server.entity.vo.FinanceOverviewVO;
import com.ruoyi.server.entity.vo.FinanceReconciliationVO;
import com.ruoyi.server.entity.vo.FinanceLedgerVO;
import com.ruoyi.server.entity.vo.FinanceLedgerSourceContextVO;
import com.ruoyi.server.entity.vo.FinanceLedgerSourceDetailVO;
import com.ruoyi.server.entity.vo.FinanceSettlementVO;
import com.ruoyi.server.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.server.entity.vo.FinanceRecordResolutionVO;
import com.ruoyi.server.entity.vo.FinanceRecordDetailVO;
import com.ruoyi.server.entity.vo.FinanceSettlementTaxReviewVO;
import com.ruoyi.server.entity.vo.FinanceSettlementTaxItemVO;
import com.ruoyi.server.entity.vo.AppWithdrawalPayoutActionVO;
import com.ruoyi.server.entity.vo.DistReportOverviewVO;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistIncomeAllocationMapper;
import com.ruoyi.server.mapper.DistDividendBatchItemMapper;
import com.ruoyi.server.mapper.DistDividendBatchMapper;
import com.ruoyi.server.mapper.DistFinanceSettlementMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalItemMapper;
import com.ruoyi.server.mapper.DistFinanceSettlementTaxItemMapper;
import com.ruoyi.server.mapper.DistFinanceSettlementTaxItemAuditMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.service.ICarOrderService;
import com.ruoyi.server.service.IDistAccessoryOrderService;
import com.ruoyi.server.service.IDistChargingOrderService;
import com.ruoyi.server.service.IDistMaintenanceOrderService;
import com.ruoyi.server.service.IDistRescueOrderService;
import com.ruoyi.server.service.IDistEquityGrantService;
import com.ruoyi.server.service.IDistFinanceCenterService;
import com.ruoyi.server.service.IDeliveryRuleConfigService;
import com.ruoyi.server.service.IDistReportCenterService;
import com.ruoyi.server.service.IDistReferralIncomeDetailService;
import com.ruoyi.server.service.IDistReferralRecordService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistUserBankCardService;
import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.service.DistMessageNotifyService;
import com.ruoyi.server.service.SalesmanBusinessNotificationService;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.FinanceComplianceService;
import com.ruoyi.server.service.CommissionRecoveryService;
import com.ruoyi.server.support.FinanceSensitiveAccessPolicy;
import com.ruoyi.server.utils.AppSecurityUtils;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;
import com.ruoyi.common.utils.bean.BeanUtils;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 财务现金中心。
 *
 * <p>台账只从已经存在且可追溯的收益来源同步：推荐收益明细为常规佣金，车辆订单的服务费为
 * 无层级交付服务费。分佣规则本身只是一套参数，在尚未产出实际收益记录前不能虚构财务流水。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class DistFinanceCenterServiceImpl implements IDistFinanceCenterService {

    private static final String TYPE_COMMISSION = "commission";
    private static final String TYPE_DELIVERY = "delivery_service_fee";
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_SETTLING = "settling";
    private static final String STATUS_SETTLED = "settled";
    private static final String STATUS_WITHDRAWING = "withdrawing";
    private static final String STATUS_WITHDRAWN = "withdrawn";
    private static final String AUTO_COMMISSION_SETTLEMENT_OPERATOR = "delivery-auto-settlement";

    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistIncomeAllocationMapper incomeAllocationMapper;
    private final DistDividendBatchItemMapper dividendBatchItemMapper;
    private final DistDividendBatchMapper dividendBatchMapper;
    private final DistFinanceSettlementMapper settlementMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final DistFinanceSettlementTaxItemMapper settlementTaxItemMapper;
    private final DistFinanceSettlementTaxItemAuditMapper settlementTaxItemAuditMapper;
    /** V3 App 提现按流水部分分配；旧提现仍通过 ledger.withdrawal_id 兼容。 */
    @Autowired
    private DistFinanceWithdrawalItemMapper withdrawalItemMapper;
    @Autowired private com.ruoyi.server.config.MoneyGatewayProperties moneyProperties;
    @Autowired private com.ruoyi.server.service.MoneyPayoutPreparationService payoutPreparation;
    @Autowired private com.ruoyi.server.mapper.PayoutTransactionMapper payoutMapper;
    @Autowired private com.ruoyi.server.service.MoneySourceEnvironmentService moneySourceEnvironment;
    @Autowired private com.ruoyi.server.service.WithdrawalRequestConsistencyService withdrawalConsistency;
    @Autowired private com.ruoyi.server.service.MoneyRefundPayoutInterlockService refundPayoutInterlock;
    @Autowired private com.ruoyi.server.service.MoneyRefundFactService refundFacts;
    private final IDistReferralIncomeDetailService referralIncomeService;
    private final IDistReferralRecordService referralRecordService;
    private final ICarOrderService carOrderService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistEquityGrantService equityGrantService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistReportCenterService reportCenterService;
    private final IDistUserBankCardService distUserBankCardService;
    private final IDistAccessoryOrderService accessoryOrderService;
    private final IDistChargingOrderService chargingOrderService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final IBusinessOutboxService businessOutboxService;
    private final DistMessageNotifyService distMessageNotifyService;
    private final FinanceComplianceService financeComplianceService;
    private final com.ruoyi.server.service.TeamDividendRecoveryService teamDividendRecoveryService;
    @Autowired
    private CommissionRecoveryService commissionRecoveryService;
    private final FinanceSensitiveAccessPolicy financeSensitiveAccessPolicy;
    private final WechatMerchantTransferProperties wechatTransferProperties;
    private final List<WechatMerchantTransferProvider> wechatTransferProviders;
    // 注入 Spring Boot 配置的 ObjectMapper（注册了 JavaTimeModule，支持 LocalDateTime 序列化），
    // 用于规则版本哈希计算，确保与 IDistBusinessAttributionSnapshotService.resolveRuleVersion 口径一致。
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncBusinessLedgers() {
        syncSourceLedgers();
    }

    /**
     * 收益事件的正常处理入口。每个分支只读取事件对应的订单及其归属快照，避免 Outbox 每消费一条事件
     * 就重新扫描全部订单和全部分销用户。未列出的事件与财务台账无关，由其他消费者自行处理。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onBusinessEvent(BusinessOutbox event) {
        if (event == null || StringUtils.isEmpty(event.getEventType())) {
            return;
        }
        if (BusinessEventTypes.DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED.equals(event.getEventType())) {
            if (!"finance_ledger".equals(event.getAggregateType()) || event.getAggregateId() == null) {
                throw new ServiceException("固定佣金自动结算事件缺少台账聚合编号");
            }
            JsonNode payload = readPayload(event);
            long allocationId = payload.path("allocationId").asLong(0L);
            long orderId = payload.path("orderId").asLong(0L);
            autoSettleDirectCommission(event.getAggregateId(), allocationId, orderId);
            return;
        }
        if ("MAINTENANCE_ORDER_COMPLETED".equals(event.getEventType())) {
            if (!"maintenance_order".equals(event.getAggregateType()) || event.getAggregateId() == null) {
                throw new ServiceException("维修收益事件聚合信息不合法，eventId=" + event.getEventId());
            }
            syncMaintenanceOrderCommission(event.getAggregateId());
            financeComplianceService.syncIndependentProfitDraft("maintenance_order", event.getAggregateId());
            return;
        }
        if ("CHARGING_ORDER_COMPLETED".equals(event.getEventType())) {
            if (!"charging_order".equals(event.getAggregateType()) || event.getAggregateId() == null) {
                throw new ServiceException("充电财务事件聚合信息不合法，eventId=" + event.getEventId());
            }
            syncChargingOrder(event.getAggregateId());
            return;
        }
        if ("RESCUE_ORDER_COMPLETED".equals(event.getEventType())) {
            if (!"rescue_order".equals(event.getAggregateType()) || event.getAggregateId() == null) {
                throw new ServiceException("救援财务事件聚合信息不合法，eventId=" + event.getEventId());
            }
            syncRescueOrder(event.getAggregateId());
            return;
        }
        if ("PAYMENT_COMPLETED".equals(event.getEventType())) {
            syncCompletedPayment(event);
            return;
        }
        if ("PAYMENT_REFUNDED".equals(event.getEventType())) {
            reverseRefundedPayment(event);
            return;
        }
        if ("INSURANCE_POLICY_EFFECTIVE".equals(event.getEventType())) {
            if (!"insurance_policy".equals(event.getAggregateType()) || event.getAggregateId() == null) {
                throw new ServiceException("保险财务事件聚合信息不合法，eventId=" + event.getEventId());
            }
            syncInsurancePolicyCommission(event.getAggregateId());
            financeComplianceService.syncIndependentProfitDraft("insurance_policy", event.getAggregateId());
            return;
        }
        if (!List.of("CAR_DEPOSIT_PAID", "CAR_FINAL_PAYMENT_PAID", "VEHICLE_DELIVERED", "CAR_ORDER_CANCELLED")
            .contains(event.getEventType())) {
            return;
        }
        if (!"car_order".equals(event.getAggregateType()) || event.getAggregateId() == null) {
            // 财务事件必须严格绑定购车订单聚合，避免其他聚合复用事件名或脏数据造成串单记账。
            throw new ServiceException("财务事件聚合信息不合法，eventId=" + event.getEventId());
        }
        switch (event.getEventType()) {
            case "CAR_DEPOSIT_PAID" -> {
                syncReferralIncomesForOrder(event.getAggregateId());
                String commissionMode = resolveCarOrderCommissionModeForEvent(event.getAggregateId());
                if ("review_required".equals(commissionMode)) {
                    throw new ServiceException("车辆销售订单缺少可信的计佣模式快照，已进入财务核查，orderId=" + event.getAggregateId());
                }
                financeComplianceService.syncCarOrder(event.getAggregateId());
            }
            case "CAR_FINAL_PAYMENT_PAID" -> {
                syncReferralIncomesForOrder(event.getAggregateId());
                String commissionMode = resolveCarOrderCommissionModeForEvent(event.getAggregateId());
                if ("review_required".equals(commissionMode)) {
                    throw new ServiceException("车辆销售订单缺少可信的计佣模式快照，已进入财务核查，orderId=" + event.getAggregateId());
                }
                financeComplianceService.syncCarOrder(event.getAggregateId());
                if ("percentage".equals(commissionMode)) {
                    syncCarOrderCommissionOnFinalPayment(event.getAggregateId());
                }
                // 初保没有独立支付事件，购车尾款支付是其收款事实；尾款先于出单时在这里补触发保单佣金与利润。
                syncInsurancePoliciesForOrder(event.getAggregateId());
            }
            case "VEHICLE_DELIVERED" -> {
                syncReferralIncomesForOrder(event.getAggregateId());
                String commissionMode = resolveCarOrderCommissionModeForEvent(event.getAggregateId());
                if ("review_required".equals(commissionMode)) {
                    throw new ServiceException("车辆销售订单缺少可信的计佣模式快照，已进入财务核查，orderId=" + event.getAggregateId());
                }
                financeComplianceService.syncCarOrder(event.getAggregateId());
                // 该方法除旧百分比佣金释放外还负责独立的交付服务费，固定分佣启用后仍必须执行。
                syncCarOrderOnDelivery(event.getAggregateId());
                enqueueDirectCommissionAutoSettlementForOrder(event.getAggregateId());
            }
            case "CAR_ORDER_CANCELLED" -> {
                financeComplianceService.syncCarOrder(event.getAggregateId());
                reverseInitialInsuranceForOrder(event.getAggregateId(), "car_order_cancel:" + event.getEventId(), false);
            }
            default -> {
                // 其他事件不会改变当前财务台账事实，禁止为兼容而回退到全量扫描。
            }
        }
    }

    /**
     * 按维修完工事件定点核算佣金。订单在完工前已支付时，支付同步会因未完工跳过；
     * 此处只补齐该订单，且仍要求已完成、已支付和有效归属快照，不回退为全表扫描。
     */
    private void syncMaintenanceOrderCommission(Long orderId) {
        DistMaintenanceOrder order = maintenanceOrderService.getById(orderId);
        if (!isMaintenanceCommissionEligible(order)) {
            return;
        }
        CommissionBusinessRuleDTO rule = deliveryRuleConfigService.getConfig().getBusinessRules().stream()
            .filter(item -> "after_sale".equals(item.getBusinessType()) && Boolean.TRUE.equals(item.getEnabled()))
            .findFirst().orElse(null);
        if (rule == null) {
            return;
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("maintenance_order_commission", orderId);
        Map<Long, DistUser> commissionUsers = snapshot == null ? Map.of() : loadUsers(
            attributionSnapshotService.readNodes(snapshot).stream()
                .map(DistBusinessAttributionSnapshotServiceImpl.AttributionNode::getBeneficiaryUserId)
                .toList());
        syncBusinessCommission("after_sale", "maintenance_order_commission", order.getId(), order.getOrderNo(),
            order.getUserId(), yuanToCents(order.getTotalAmount()),
            order.getFinishTime() == null ? DateUtils.toLocalDateTime(order.getUpdateTime()) : order.getFinishTime(),
            rule, commissionUsers);
    }

    /**
     * 非购车支付的财务派生只读取对应业务单。付款事件到达时，充电、维保和救援已满足其支付入口
     * 的完工条件；保险则由保单生效事件单独触发，避免“已付款未生效”提前计佣。
     */
    private void syncCompletedPayment(BusinessOutbox event) {
        PaymentEvent payment = readPaymentEvent(event);
        switch (payment.bizType()) {
            case "CAR_ORDER", "CAR_DEPOSIT", "CAR_FINAL_PAYMENT", "CAR_REPAYMENT" -> {
                // 购车支付的实收快照由支付事件消费者维护；购车佣金和订单财务台账分别由
                // CAR_DEPOSIT_PAID/CAR_FINAL_PAYMENT_PAID/交付事件负责，不能在此重复派生。
                return;
            }
            case "ACCESSORY_ORDER" -> {
                DistAccessoryOrder order = accessoryOrderService.getById(payment.bizId());
                if (order == null || order.getUserId() == null || order.getPayAmount() == null
                    || order.getPayAmount().compareTo(BigDecimal.ZERO) <= 0 || order.getPaidAt() == null
                    || AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())
                    || AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
                    return;
                }
                syncPointCommission("accessory", "accessory_order_commission", order.getId(), order.getOrderNo(),
                    order.getUserId(), yuanToCents(order.getPayAmount()), order.getPaidAt());
                financeComplianceService.syncIndependentProfitDraft("accessory_order", order.getId());
            }
            case "CHARGING_ORDER" -> {
                DistChargingOrder order = chargingOrderService.getById(payment.bizId());
                syncChargingOrder(order);
            }
            case "MAINTENANCE_ORDER" -> {
                syncMaintenanceOrderCommission(payment.bizId());
                financeComplianceService.syncIndependentProfitDraft("maintenance_order", payment.bizId());
            }
            case "RESCUE_ORDER" -> {
                DistRescueOrder order = rescueOrderService.getById(payment.bizId());
                syncRescueOrder(order);
            }
            case "INSURANCE_POLICY" -> {
                // 支付与生效没有固定先后顺序，两类事实都可触发同一个定点检查；台账唯一键保证不会重复入账。
                syncInsurancePolicyCommission(payment.bizId());
                financeComplianceService.syncIndependentProfitDraft("insurance_policy", payment.bizId());
            }
            default -> throw new ServiceException("支付财务事件业务类型不支持，eventId=" + event.getEventId());
        }
    }

    /** 退款完成后只冲销尚未锁定的派生台账；已结算或提现资金必须经过现有人工冲正流程。 */
    private void reverseRefundedPayment(BusinessOutbox event) {
        PaymentEvent payment = readPaymentEvent(event);
        // 多余迟到收款原路退回，不是已履约原收款的退款，不能冲销另一次有效支付的收益。
        if (refundFacts.requireCompleted(event).latePayment()) return;
        String sourceType = switch (payment.bizType()) {
            case "ACCESSORY_ORDER" -> "accessory_order_commission";
            case "CHARGING_ORDER" -> "charging_order_commission";
            case "MAINTENANCE_ORDER" -> "maintenance_order_commission";
            case "RESCUE_ORDER" -> "rescue_order_commission";
            case "INSURANCE_POLICY" -> "insurance_policy_commission";
            default -> null;
        };
        if (sourceType == null) {
            if ("CAR_FINAL_PAYMENT".equals(payment.bizType()) || "CAR_ORDER".equals(payment.bizType())) {
                reverseInitialInsuranceForOrder(payment.bizId(), "car_payment_refund:" + event.getEventId(), true);
            }
            return;
        }
        if ("INSURANCE_POLICY".equals(payment.bizType())) {
            // 退款状态与台账冲正保持同一事实闭环，避免续保补偿扫描把已退款保单再次认定为已支付。
            insurancePolicyMapper.update(null, new LambdaUpdateWrapper<CarInsurancePolicy>()
                .eq(CarInsurancePolicy::getId, payment.bizId())
                .eq(CarInsurancePolicy::getPayStatus, "1")
                .set(CarInsurancePolicy::getPayStatus, "2"));
        }
        teamDividendRecoveryService.onRefund(sourceType, payment.bizId(), "payment_refund:" + event.getEventId());
        if (commissionRecoveryService != null) {
            commissionRecoveryService.onPaymentRefund(sourceType, payment.bizId(), "payment_refund:" + event.getEventId());
        }
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, sourceType)
            .eq(DistFinanceLedger::getSourceId, payment.bizId())
            .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE)
            .set(DistFinanceLedger::getLedgerStatus, "reversed"));
        String profitSourceType = switch (payment.bizType()) {
            case "ACCESSORY_ORDER" -> "accessory_order";
            case "CHARGING_ORDER" -> "charging_order";
            case "MAINTENANCE_ORDER" -> "maintenance_order";
            case "RESCUE_ORDER" -> "rescue_order";
            default -> null;
        };
        if (profitSourceType != null) {
            financeComplianceService.reverseIndependentProfitDraft(profitSourceType, payment.bizId());
        } else if ("INSURANCE_POLICY".equals(payment.bizType())) {
            financeComplianceService.reverseIndependentProfitDraft("insurance_policy", payment.bizId());
        }
    }

    private void syncInsurancePolicyCommission(Long policyId) {
        CarInsurancePolicy policy = insurancePolicyMapper.selectById(policyId);
        if (policy == null || !("effective".equals(policy.getStatus()) || "expired".equals(policy.getStatus()))
            || !isInsurancePolicyPaid(policy)
            || policy.getPremiumCents() == null || policy.getPremiumCents() <= 0 || policy.getOrderId() == null) {
            return;
        }
        CarOrder order = carOrderService.getById(policy.getOrderId());
        // 保险收益必须归属真实购车客户；历史订单缺少 customer_user_id 时留给财务补全，
        // 不能回退到代客下单的业务员账号，避免把团队分红发错主体。
        Long buyerUserId = order == null ? null : order.getCustomerUserId();
        if (order == null || buyerUserId == null) {
            return;
        }
        syncPointCommission("insurance", "insurance_policy_commission", policy.getId(), policy.getPolicyNo(),
            buyerUserId, policy.getPremiumCents(), insurancePaidTime(policy, order));
    }

    private void syncInsurancePoliciesForOrder(Long orderId) {
        if (orderId == null) {
            return;
        }
        CarOrder order = carOrderService.getById(orderId);
        if (order == null || order.getCancelledTime() != null
            || com.ruoyi.server.enums.CarOrderStatus.CANCELED.equals(order.getOrderStatus())) return;
        insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .in(CarInsurancePolicy::getStatus, "effective", "expired"))
            .forEach(policy -> {
                if ("initial".equals(policy.getPolicyKind())
                    && order.getFinalPaymentPaidTime() != null && "0".equals(policy.getPayStatus())) {
                    int changed = insurancePolicyMapper.update(null, new LambdaUpdateWrapper<CarInsurancePolicy>()
                        .eq(CarInsurancePolicy::getId, policy.getId())
                        .eq(CarInsurancePolicy::getPayStatus, "0")
                        .set(CarInsurancePolicy::getPayStatus, "1")
                        .set(CarInsurancePolicy::getPaidTime, order.getFinalPaymentPaidTime())
                        .set(CarInsurancePolicy::getPaymentSource, "car_final_payment"));
                    if (changed == 1) {
                        policy.setPayStatus("1");
                        policy.setPaidTime(order.getFinalPaymentPaidTime());
                    }
                }
                syncInsurancePolicyCommission(policy.getId());
                financeComplianceService.syncIndependentProfitDraft("insurance_policy", policy.getId());
            });
    }

    /** 初保收入随购车尾款，尾款退款或购车取消时同步冲销保险佣金与未确认利润草稿。 */
    private void reverseInitialInsuranceForOrder(Long orderId, String eventKey, boolean paymentRefunded) {
        if (orderId == null) {
            return;
        }
        insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .eq(CarInsurancePolicy::getPolicyKind, "initial"))
            .forEach(policy -> {
                // 取消只冲销收益；已核实原车款退回才更新随车款收取的初保，独立保费不受影响。
                if (paymentRefunded) insurancePolicyMapper.update(null, new LambdaUpdateWrapper<CarInsurancePolicy>()
                    .eq(CarInsurancePolicy::getId, policy.getId())
                    .eq(CarInsurancePolicy::getPaymentSource, "car_final_payment")
                    .eq(CarInsurancePolicy::getPayStatus, "1")
                    .set(CarInsurancePolicy::getPayStatus, "2"));
                teamDividendRecoveryService.onRefund("insurance_policy_commission", policy.getId(),
                    eventKey + ":policy:" + policy.getId());
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getSourceType, "insurance_policy_commission")
                    .eq(DistFinanceLedger::getSourceId, policy.getId())
                    .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE)
                    .set(DistFinanceLedger::getLedgerStatus, "reversed"));
                financeComplianceService.reverseIndependentProfitDraft("insurance_policy", policy.getId());
            });
    }

    /** 初保的客户保费已在购车尾款中支付；续保仍必须有独立保单收款确认。 */
    private boolean isInsurancePolicyPaid(CarInsurancePolicy policy) {
        if (policy == null || !("initial".equals(policy.getPolicyKind()) || "renewal".equals(policy.getPolicyKind()))) {
            // legacy 保单只进入历史核对，不由全量补偿任务自动追发佣金。
            return false;
        }
        if (!("effective".equals(policy.getStatus()) || "expired".equals(policy.getStatus()))) {
            return false;
        }
        if (policy.getOrderId() == null) {
            return false;
        }
        CarOrder order = carOrderService.getById(policy.getOrderId());
        if (order == null || order.getCancelledTime() != null) {
            return false;
        }
        if ("1".equals(policy.getPayStatus())) {
            return true;
        }
        if ("2".equals(policy.getPayStatus())) {
            return false;
        }
        return "initial".equals(policy.getPolicyKind()) && order.getFinalPaymentPaidTime() != null;
    }

    private LocalDateTime insurancePaidTime(CarInsurancePolicy policy, CarOrder order) {
        return policy.getPaidTime() != null ? policy.getPaidTime() : order.getFinalPaymentPaidTime();
    }

    private void syncChargingOrder(Long orderId) {
        syncChargingOrder(chargingOrderService.getById(orderId));
    }

    private void syncChargingOrder(DistChargingOrder order) {
        if (order == null || order.getUserId() == null || order.getTotalAmount() == null
            || order.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0 || !OrderStatus.COMPLETED.equals(order.getOrderStatus())
            || order.getPayStatus() == null || order.getPayStatus().getCode() != 1) {
            return;
        }
        syncPointCommission("charging", "charging_order_commission", order.getId(), order.getOrderNo(),
            order.getUserId(), yuanToCents(order.getTotalAmount()),
            order.getPayTime() == null ? DateUtils.toLocalDateTime(order.getCreateTime()) : order.getPayTime());
        financeComplianceService.syncIndependentProfitDraft("charging_order", order.getId());
    }

    private void syncRescueOrder(Long orderId) {
        syncRescueOrder(rescueOrderService.getById(orderId));
    }

    private void syncRescueOrder(DistRescueOrder order) {
        if (!isRescueCommissionEligible(order)) {
            return;
        }
        syncPointCommission("after_sale", "rescue_order_commission", order.getId(), order.getOrderNo(),
            order.getUserId(), yuanToCents(order.getTotalAmount()),
            order.getFinishTime() == null ? DateUtils.toLocalDateTime(order.getCreateTime()) : order.getFinishTime());
        financeComplianceService.syncIndependentProfitDraft("rescue_order", order.getId());
    }

    private void syncPointCommission(String businessType, String sourceType, Long sourceId, String sourceNo,
                                     Long userId, long amountCents, LocalDateTime occurredTime) {
        CommissionBusinessRuleDTO rule = deliveryRuleConfigService.getConfig().getBusinessRules().stream()
            .filter(item -> businessType.equals(item.getBusinessType()) && Boolean.TRUE.equals(item.getEnabled()))
            .findFirst().orElse(null);
        if (rule == null || amountCents <= 0 || userId == null) {
            return;
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find(sourceType, sourceId);
        if (snapshot == null) {
            throw new ServiceException("业务订单缺少归属快照，无法生成财务台账，sourceType=" + sourceType + ", sourceId=" + sourceId);
        }
        Map<Long, DistUser> users = loadUsers(attributionSnapshotService.readNodes(snapshot).stream()
            .map(DistBusinessAttributionSnapshotServiceImpl.AttributionNode::getBeneficiaryUserId).toList());
        syncBusinessCommission(businessType, sourceType, sourceId, sourceNo, userId, amountCents, occurredTime, rule, users);
    }

    private JsonNode readPayload(BusinessOutbox event) {
        try {
            return objectMapper.readTree(event.getPayloadJson());
        } catch (JsonProcessingException exception) {
            throw new ServiceException("财务业务事件正文无法解析，eventId=" + event.getEventId());
        }
    }

    private PaymentEvent readPaymentEvent(BusinessOutbox event) {
        if (!"payment".equals(event.getAggregateType()) || event.getAggregateId() == null) {
            throw new ServiceException("支付财务事件聚合信息不合法，eventId=" + event.getEventId());
        }
        JsonNode payload = readPayload(event);
        String bizType = payload.path("bizType").asText();
        long bizId = payload.path("bizId").asLong(0L);
        if (bizType.isBlank() || bizId <= 0 || !Long.valueOf(bizId).equals(event.getAggregateId())) {
            throw new ServiceException("支付财务事件正文不合法，eventId=" + event.getEventId());
        }
        return new PaymentEvent(bizType, bizId);
    }

    private record PaymentEvent(String bizType, Long bizId) {
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createLedgerAdjustment(FinanceLedgerAdjustmentDTO dto) {
        String idempotencyKey = "manual:" + dto.getIdempotencyKey().trim();
        DistFinanceLedger duplicate = ledgerMapper.selectOne(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getIdempotencyKey, idempotencyKey)
                .last("LIMIT 1"));
        if (duplicate != null) {
            return duplicate.getId();
        }
        /*
         * 不同请求可以使用不同幂等键同时减少同一条台账。仅在应用层汇总已有调整会产生
         * 读后写竞争，因此在本事务内锁定目标台账，后到请求必须等待并重新计算净额。
         */
        DistFinanceLedger target = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, dto.getTargetLedgerId())
            .last("FOR UPDATE"));
        if (target == null || List.of("manual_adjustment", "manual_recovery").contains(target.getSourceType())) {
            throw new ServiceException("目标台账不存在或不能对调账流水再次调账");
        }
        boolean recovery = STATUS_WITHDRAWN.equals(target.getLedgerStatus());
        if ((!recovery && !List.of(STATUS_PENDING, STATUS_AVAILABLE).contains(target.getLedgerStatus()))
            || target.getSettlementId() != null && !recovery
            || target.getWithdrawalId() != null && !recovery) {
            throw new ServiceException("仅未进入结算/提现的冻结或可用台账允许人工调整；已提现台账只能创建负向追偿");
        }
        if (recovery && !"decrease".equals(dto.getDirection())) {
            throw new ServiceException("已提现台账只能创建负向追偿流水");
        }
        long signedAmount = "decrease".equals(dto.getDirection())
            ? -dto.getAmountCents() : dto.getAmountCents();
        long existingAdjustments = ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .in(DistFinanceLedger::getSourceType, "manual_adjustment", "manual_recovery")
                .eq(DistFinanceLedger::getSourceId, target.getId())
                .ne(DistFinanceLedger::getLedgerStatus, "reversed"))
            .stream().mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum();
        if (target.getAmountCents() + existingAdjustments + signedAmount < 0L) {
            throw new ServiceException("减少金额超过该收益尚可调整的净额");
        }

        DistFinanceLedger adjustment = new DistFinanceLedger();
        adjustment.setLedgerNo("FA" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        adjustment.setIdempotencyKey(idempotencyKey);
        adjustment.setLedgerType(target.getLedgerType());
        adjustment.setBusinessType(target.getBusinessType());
        adjustment.setSourceType(recovery ? "manual_recovery" : "manual_adjustment");
        adjustment.setSourceId(target.getId());
        adjustment.setSourceNo(target.getLedgerNo());
        adjustment.setBeneficiaryUserId(target.getBeneficiaryUserId());
        adjustment.setBeneficiaryName(target.getBeneficiaryName());
        adjustment.setStoreId(target.getStoreId());
        adjustment.setMoneyEnvironment(target.getMoneyEnvironment());
        adjustment.setAmountCents(signedAmount);
        // 追偿流水必须重新进入可结算流程，不能伪装成已付款状态。
        adjustment.setLedgerStatus(recovery ? STATUS_AVAILABLE : target.getLedgerStatus());
        adjustment.setOccurredTime(LocalDateTime.now());
        adjustment.setAvailableTime(recovery || STATUS_AVAILABLE.equals(target.getLedgerStatus())
            ? LocalDateTime.now() : null);
        adjustment.setSnapshotJson("{\"targetLedgerId\":" + target.getId()
            + ",\"direction\":\"" + dto.getDirection()
            + "\",\"reason\":\"" + escapeJson(dto.getReason().trim())
            + "\",\"operator\":\"" + escapeJson(SecurityUtils.getUsername()) + "\"}");
        adjustment.setCreateBy(SecurityUtils.getUsername());
        try {
            ledgerMapper.insert(adjustment);
            return adjustment.getId();
        } catch (DuplicateKeyException duplicateKeyException) {
            DistFinanceLedger concurrent = ledgerMapper.selectOne(
                new LambdaQueryWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getIdempotencyKey, idempotencyKey)
                    .last("LIMIT 1"));
            if (concurrent != null) {
                return concurrent.getId();
            }
            throw duplicateKeyException;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int createScheduledSettlements(LocalDate runDate) {
        LocalDate date = runDate == null ? LocalDate.now() : runDate;
        String cycle = deliveryRuleConfigService.getConfig().getSettlementCycle();
        if ("manual".equals(cycle)
            || ("weekly".equals(cycle) && date.getDayOfWeek() != java.time.DayOfWeek.MONDAY)
            || ("monthly".equals(cycle) && date.getDayOfMonth() != 1)) {
            return 0;
        }
        LocalDate periodEnd = date.minusDays(1);
        List<DistFinanceLedger> candidates = ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                .ne(DistFinanceLedger::getLedgerType, "platform_retained")
                .ne(DistFinanceLedger::getBeneficiaryUserId, 0L)
                .and(q -> q.isNull(DistFinanceLedger::getAvailableTime)
                    .or().lt(DistFinanceLedger::getAvailableTime, date.atStartOfDay()))
                .orderByAsc(DistFinanceLedger::getId));
        Map<String, List<DistFinanceLedger>> groups = candidates.stream().collect(
            Collectors.groupingBy(item -> item.getBeneficiaryUserId() + ":" + item.getLedgerType(),
                LinkedHashMap::new, Collectors.toList()));
        int created = 0;
        for (List<DistFinanceLedger> groupedLedgers : groups.values()) {
            if (groupedLedgers.isEmpty()) {
                continue;
            }
            List<DistFinanceLedger> ledgers = removeIncompleteDirectReferralLedgers(groupedLedgers);
            if (ledgers.isEmpty() || ledgers.stream().anyMatch(item -> !isSourceEligible(item))) {
                continue;
            }
            long amount = sumAmount(ledgers);
            if (amount <= 0) {
                continue;
            }
            DistFinanceLedger first = ledgers.get(0);
            DistFinanceSettlement settlement = new DistFinanceSettlement();
            settlement.setSettlementNo("FS" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
            settlement.setBeneficiaryUserId(first.getBeneficiaryUserId());
            settlement.setBeneficiaryName(first.getBeneficiaryName());
            settlement.setLedgerType(first.getLedgerType());
            settlement.setTotalAmountCents(amount);
            settlement.setLedgerCount(ledgers.size());
            settlement.setSettlementStatus("draft");
            settlement.setPeriodStart(resolvePeriodStart(cycle, periodEnd));
            settlement.setPeriodEnd(periodEnd);
            settlement.setCreateBy("settlement-cycle");
            settlementMapper.insert(settlement);
            for (DistFinanceLedger ledger : ledgers) {
                assignSettlement(ledger.getId(), settlement.getId(), STATUS_SETTLING);
            }
            created++;
        }
        return created;
    }

    private LocalDate resolvePeriodStart(String cycle, LocalDate periodEnd) {
        if ("monthly".equals(cycle)) {
            return periodEnd.withDayOfMonth(1);
        }
        if ("weekly".equals(cycle)) {
            return periodEnd.minusDays(6);
        }
        return periodEnd;
    }

    @Override
    public FinanceOverviewVO getOverview() {
        FinanceOverviewVO result = new FinanceOverviewVO();
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<>());
        result.setLedgerCount((long) ledgers.size());
        result.setAvailableAmountCents(sumByStatus(ledgers, STATUS_AVAILABLE));
        result.setSettlingAmountCents(sumByStatus(ledgers, STATUS_SETTLING));
        result.setSettledAmountCents(sumByStatus(ledgers, STATUS_SETTLED));
        result.setWithdrawnAmountCents(sumByStatus(ledgers, STATUS_WITHDRAWN));
        result.setPendingSettlementCount(settlementMapper.selectCount(new LambdaQueryWrapper<DistFinanceSettlement>()
            .in(DistFinanceSettlement::getSettlementStatus, "draft", "confirmed")));
        result.setPendingWithdrawalCount(withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved")));
        result.setEquityGrantCount(equityGrantService.count());
        DistReportOverviewVO report = reportCenterService.getOverview(new DistReportQueryDTO());
        BigDecimal revenue = nullSafe(report.getNewCarSalesAmount())
            .add(nullSafe(report.getInsurancePremiumAmount()))
            .add(nullSafe(report.getAccessorySalesAmount()))
            .add(nullSafe(report.getChargingRevenue()))
            .add(nullSafe(report.getAfterSaleRevenue()));
        BigDecimal cashExpense = BigDecimal.valueOf(ledgers.stream()
            // 已冲正来源只保留审计痕迹，不属于仍应承担的现金支出。
            .filter(item -> !"reversed".equals(item.getLedgerStatus()))
            .filter(item -> TYPE_COMMISSION.equals(item.getLedgerType()) || TYPE_DELIVERY.equals(item.getLedgerType()))
            .mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum())
            .movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
        result.setTotalRevenueYuan(revenue.setScale(2, RoundingMode.HALF_UP));
        result.setCashExpenseYuan(cashExpense);
        result.setCashNetRevenueYuan(revenue.subtract(cashExpense).setScale(2, RoundingMode.HALF_UP));
        result.setCashCaliberRemark("现金台账仅包含已归属的推荐收益与交付服务费；股权期权按独立权益台账统计。");
        return result;
    }

    @Override
    public FinanceReconciliationVO getReconciliation(LocalDate beginDate, LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate begin = beginDate == null ? end.withDayOfMonth(1) : beginDate;
        if (begin.isAfter(end)) {
            throw new ServiceException("对账开始日期不能晚于结束日期");
        }
        LocalDateTime beginTime = begin.atStartOfDay();
        LocalDateTime endTimeExclusive = end.plusDays(1).atStartOfDay();
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .ge(DistFinanceLedger::getOccurredTime, beginTime)
            .lt(DistFinanceLedger::getOccurredTime, endTimeExclusive));
        DistReportQueryDTO reportQuery = new DistReportQueryDTO();
        reportQuery.setBeginDate(begin.toString());
        reportQuery.setEndDate(end.toString());
        DistReportOverviewVO report = reportCenterService.getOverview(reportQuery);
        BigDecimal revenue = nullSafe(report.getNewCarSalesAmount())
            .add(nullSafe(report.getInsurancePremiumAmount()))
            .add(nullSafe(report.getAccessorySalesAmount()))
            .add(nullSafe(report.getChargingRevenue()))
            .add(nullSafe(report.getAfterSaleRevenue()));
        FinanceReconciliationVO result = new FinanceReconciliationVO();
        result.setPeriodLabel(begin + " 至 " + end);
        result.setBusinessRevenueYuan(revenue.setScale(2, RoundingMode.HALF_UP));
        result.setLedgerCount((long) ledgers.size());
        result.setAvailableAmountCents(sumByStatus(ledgers, STATUS_AVAILABLE));
        result.setSettlingAmountCents(sumByStatus(ledgers, STATUS_SETTLING));
        result.setSettledAmountCents(sumByStatus(ledgers, STATUS_SETTLED));
        result.setWithdrawingAmountCents(sumByStatus(ledgers, STATUS_WITHDRAWING));
        result.setWithdrawnAmountCents(sumByStatus(ledgers, STATUS_WITHDRAWN));
        result.setReversedAmountCents(sumByStatus(ledgers, "reversed"));
        result.setReversedLedgerCount(ledgers.stream().filter(item -> "reversed".equals(item.getLedgerStatus())).count());
        result.setCashExpenseCents(ledgers.stream().filter(item -> !"reversed".equals(item.getLedgerStatus()))
            .mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum());
        return result;
    }

    @Override
    public IPage<FinanceLedgerVO> listLedger(FinanceLedgerQueryDTO query) {
        FinanceLedgerQueryDTO safeQuery = query == null ? new FinanceLedgerQueryDTO() : query;
        Page<DistFinanceLedger> page = new Page<>(PageUtils.normalizePageNum(safeQuery.getPageNum()),
            PageUtils.normalizePageSize(safeQuery.getPageSize(), 20, 200));
        LambdaQueryWrapper<DistFinanceLedger> wrapper = new LambdaQueryWrapper<>();
        // 已归属结算单的扣税流水作为主收益行的关联明细展示，避免同一笔收益在列表中出现两行。
        // 没有关联结算单的历史扣税记录仍保留，便于财务补查和审计。
        wrapper.and(q -> q.ne(DistFinanceLedger::getSourceType, "settlement_tax")
            .or().isNull(DistFinanceLedger::getSettlementId));
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getLedgerType()), DistFinanceLedger::getLedgerType, safeQuery.getLedgerType());
        applyCommissionCategoryFilter(wrapper, safeQuery);
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getLedgerStatus()), DistFinanceLedger::getLedgerStatus, safeQuery.getLedgerStatus());
        wrapper.like(StringUtils.isNotEmpty(safeQuery.getLedgerNo()), DistFinanceLedger::getLedgerNo, safeQuery.getLedgerNo());
        String beneficiaryName = StringUtils.trim(safeQuery.getBeneficiaryName());
        wrapper.like(StringUtils.isNotEmpty(beneficiaryName), DistFinanceLedger::getBeneficiaryName, beneficiaryName);
        wrapper.eq(safeQuery.getBeneficiaryUserId() != null, DistFinanceLedger::getBeneficiaryUserId, safeQuery.getBeneficiaryUserId());
        wrapper.ge(safeQuery.getBeginTime() != null, DistFinanceLedger::getOccurredTime, safeQuery.getBeginTime());
        wrapper.le(safeQuery.getEndTime() != null, DistFinanceLedger::getOccurredTime, safeQuery.getEndTime());
        wrapper.orderByDesc(DistFinanceLedger::getOccurredTime).orderByDesc(DistFinanceLedger::getId);
        IPage<FinanceLedgerVO> result = ledgerMapper.selectPage(page, wrapper)
            .convert(item -> BeanUtils.copyTo(item, FinanceLedgerVO::new));
        enrichLedgerSourceSummaries(result.getRecords());
        enrichLedgerSettlementAmounts(result.getRecords());
        enrichDirectReferralGroups(result.getRecords());
        return result;
    }

    /** 将结算快照投影到收益主行，扣税流水仍由 settlement_id 保持可追溯关联。 */
    private void enrichLedgerSettlementAmounts(List<FinanceLedgerVO> records) {
        if (records == null) return;
        records.forEach(item -> {
            if (item.getSettlementId() == null) return;
            DistFinanceSettlement settlement = settlementMapper.selectById(item.getSettlementId());
            if (settlement == null) return;
            long gross = settlement.getGrossAmountCents() == null
                ? (settlement.getTotalAmountCents() == null ? 0L : settlement.getTotalAmountCents())
                : settlement.getGrossAmountCents();
            long tax = settlement.getFinalTaxCents() == null ? 0L : settlement.getFinalTaxCents();
            long net = settlement.getNetAmountCents() == null ? gross - tax : settlement.getNetAmountCents();
            item.setGrossAmountCents(gross);
            item.setTaxAmountCents(tax);
            item.setNetAmountCents(net);
            item.setEffectiveAmountCents(net);
            item.setSettlementNo(settlement.getSettlementNo());
            item.setSettlementStatus(settlement.getSettlementStatus());
            item.setSettledTime(settlement.getConfirmedTime());
            item.setPaidTime(settlement.getPaidTime());
            DistFinanceLedger taxLedger = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSettlementId, settlement.getId())
                .eq(DistFinanceLedger::getSourceType, "settlement_tax")
                .orderByDesc(DistFinanceLedger::getId).last("LIMIT 1"));
            if (taxLedger != null) {
                item.setTaxLedgerId(taxLedger.getId());
                item.setTaxLedgerNo(taxLedger.getLedgerNo());
            }
        });
    }

    /** 列表只返回稳定、可读的摘要；完整来源信息按行懒加载，避免把内部来源键作为阅读入口。 */
    private void enrichLedgerSourceSummaries(List<FinanceLedgerVO> records) {
        if (records == null || records.isEmpty()) return;
        Map<Long, DistReferralIncomeDetail> referralIncomes = loadReferralIncomeDetails(records);
        Map<Long, DistReferralRecord> referrals = loadReferralRecords(referralIncomes);
        Map<Long, DistIncomeAllocation> allocations = loadIncomeAllocations(records);
        Map<Long, CarOrder> orders = loadLedgerSourceCarOrders(records, referralIncomes, referrals, allocations);
        Map<Long, DistStore> stores = loadLedgerSourceStores(records, referralIncomes, referrals);
        Map<Long, Map<String, Object>> commissionRecoveries = loadCommissionRecoveryContexts(records);
        Map<Long, Map<String, Object>> teamRecoveries = loadTeamDividendRecoveryContexts(records);
        records.forEach(item -> {
            DistReferralIncomeDetail income = item.getSourceId() == null ? null : referralIncomes.get(item.getSourceId());
            DistReferralRecord referral = income == null || income.getReferralRecordId() == null ? null : referrals.get(income.getReferralRecordId());
            DistIncomeAllocation allocation = item.getSourceId() == null ? null : allocations.get(item.getSourceId());
            FinanceLedgerSourceContextVO context = ledgerSourceContext(item, income, referral, allocation, orders, stores,
                commissionRecoveries, teamRecoveries);
            item.setSourceContext(context);
            item.setSourceTypeLabel(sourceTypeLabel(item.getSourceType(), income == null ? null : income.getIncomeType()));
            item.setSourceSummary(firstPresent(contextSummary(context, item.getSourceType()),
                item.getSourceNo(), item.getSourceId() == null ? null : String.valueOf(item.getSourceId())));
        });
    }

    /** 推荐收益的来源号是收益明细号，不是订单号；列表需批量补齐推荐记录和业务订单关联。 */
    private Map<Long, DistReferralRecord> loadReferralRecords(Map<Long, DistReferralIncomeDetail> incomes) {
        List<Long> ids = incomes.values().stream().map(DistReferralIncomeDetail::getReferralRecordId)
            .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        return indexById(referralRecordService.listByIds(ids), DistReferralRecord::getId);
    }

    private Map<Long, DistIncomeAllocation> loadIncomeAllocations(List<FinanceLedgerVO> records) {
        List<Long> ids = records.stream()
            .filter(item -> "income_allocation".equals(item.getSourceType())
                || "income_allocation_recovery".equals(item.getSourceType()))
            .map(FinanceLedgerVO::getSourceId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        return indexById(incomeAllocationMapper.selectBatchIds(ids), DistIncomeAllocation::getId);
    }

    private Map<Long, CarOrder> loadLedgerSourceCarOrders(List<FinanceLedgerVO> records,
            Map<Long, DistReferralIncomeDetail> incomes, Map<Long, DistReferralRecord> referrals,
            Map<Long, DistIncomeAllocation> allocations) {
        Set<Long> ids = new HashSet<>();
        records.stream().filter(item -> item.getSourceType() != null && Set.of("car_order_commission", "car_order_salesman_reward", "car_order_service_fee")
                .contains(item.getSourceType()))
            .map(FinanceLedgerVO::getSourceId).filter(Objects::nonNull).forEach(ids::add);
        incomes.values().stream().map(DistReferralIncomeDetail::getOrderId).filter(Objects::nonNull).forEach(ids::add);
        referrals.values().stream().map(DistReferralRecord::getOrderId).filter(Objects::nonNull).forEach(ids::add);
        allocations.values().stream().map(DistIncomeAllocation::getOrderId).filter(Objects::nonNull).forEach(ids::add);
        if (ids.isEmpty()) return Map.of();
        return indexById(carOrderService.listByIds(ids), CarOrder::getId);
    }

    private Map<Long, DistStore> loadLedgerSourceStores(List<FinanceLedgerVO> records,
            Map<Long, DistReferralIncomeDetail> incomes, Map<Long, DistReferralRecord> referrals) {
        Set<Long> ids = new HashSet<>();
        records.stream().map(FinanceLedgerVO::getStoreId).filter(Objects::nonNull).forEach(ids::add);
        incomes.values().stream().map(DistReferralIncomeDetail::getStoreId).filter(Objects::nonNull).forEach(ids::add);
        referrals.values().stream().map(DistReferralRecord::getRefereeStoreId).filter(Objects::nonNull).forEach(ids::add);
        if (ids.isEmpty()) return Map.of();
        return indexById(distStoreService.listByIds(ids), DistStore::getId);
    }

    private Map<Long, Map<String, Object>> loadCommissionRecoveryContexts(List<FinanceLedgerVO> records) {
        if (commissionRecoveryService == null) return Map.of();
        List<Long> ids = records.stream().filter(item -> "commission_recovery".equals(item.getSourceType()))
            .map(FinanceLedgerVO::getSourceId).filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : commissionRecoveryService.sourceContexts(ids);
    }

    private Map<Long, Map<String, Object>> loadTeamDividendRecoveryContexts(List<FinanceLedgerVO> records) {
        List<Long> ids = records.stream().filter(item -> "team_dividend_recovery".equals(item.getSourceType()))
            .map(FinanceLedgerVO::getSourceId).filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : teamDividendRecoveryService.sourceContexts(ids);
    }
    private FinanceLedgerSourceContextVO ledgerSourceContext(FinanceLedgerVO ledger,
            DistReferralIncomeDetail income, DistReferralRecord referral, DistIncomeAllocation allocation,
            Map<Long, CarOrder> orders, Map<Long, DistStore> stores,
            Map<Long, Map<String, Object>> commissionRecoveries, Map<Long, Map<String, Object>> teamRecoveries) {
        FinanceLedgerSourceContextVO context = new FinanceLedgerSourceContextVO();
        context.setSourceSubtype(ledger.getSourceType());
        context.setBusinessNo(ledger.getSourceNo());
        String sourceType = StringUtils.defaultString(ledger.getSourceType());
        switch (sourceType) {
            case "referral_income" -> {
                if (income == null) {
                    context.setSourceRecordExists(false);
                    return context;
                }
                context.setSourceRecordExists(true);
                context.setSourceSubtype(income.getIncomeType());
                context.setBusinessNo(firstPresent(referral == null ? null : referral.getBusinessNo(), income.getBusinessNo()));
                boolean storeReferral = isStoreReferralIncome(income, referral);
                if (storeReferral) {
                    Long storeId = firstNonNull(referral == null ? null : referral.getRefereeStoreId(),
                        income.getStoreId(), ledger.getStoreId());
                    context.setStoreId(storeId);
                    context.setStoreName(firstPresent(storeId != null && stores.get(storeId) != null ? stores.get(storeId).getStoreName() : null,
                        referral == null ? null : referral.getStoreName()));
                    context.setRelatedEntityType("store");
                    if (storeId != null && StringUtils.isEmpty(context.getStoreName())) {
                        context.setRelatedRecordExists(false);
                    }
                    return context;
                }
                Long orderId = firstNonNull(income.getOrderId(), referral == null ? null : referral.getOrderId());
                context.setOrderId(orderId);
                context.setOrderNo(firstPresent(referral == null ? null : referral.getOrderNo(),
                    orderId != null && orders.get(orderId) != null ? orders.get(orderId).getOrderNo() : null));
                if (orderId != null) {
                    context.setRelatedEntityType("order");
                    context.setRelatedRecordExists(orders.containsKey(orderId));
                }
            }
            case "income_allocation", "income_allocation_recovery" -> {
                if (allocation == null) {
                    context.setSourceRecordExists(false);
                    return context;
                }
                context.setSourceRecordExists(true);
                context.setSourceSubtype(allocation.getSourceType());
                context.setBusinessNo(firstPresent(allocation.getOrderNo(), ledger.getSourceNo()));
                context.setOrderId(allocation.getOrderId());
                context.setOrderNo(firstPresent(allocation.getOrderNo(),
                    allocation.getOrderId() != null && orders.get(allocation.getOrderId()) != null ? orders.get(allocation.getOrderId()).getOrderNo() : null));
                context.setStoreId(allocation.getStoreId());
                if (allocation.getOrderId() != null) {
                    context.setRelatedEntityType("order");
                    context.setRelatedRecordExists(orders.containsKey(allocation.getOrderId()));
                }
            }
            case "commission_recovery" -> fillRecoveryListContext(context, ledger, ledger.getSourceId() == null ? null : commissionRecoveries.get(ledger.getSourceId()), false);
            case "team_dividend_recovery" -> fillRecoveryListContext(context, ledger, ledger.getSourceId() == null ? null : teamRecoveries.get(ledger.getSourceId()), true);
            case "car_order_commission", "car_order_salesman_reward", "car_order_service_fee" -> {
                CarOrder order = ledger.getSourceId() == null ? null : orders.get(ledger.getSourceId());
                context.setSourceRecordExists(order != null);
                context.setOrderId(ledger.getSourceId());
                context.setOrderNo(order == null ? ledger.getSourceNo() : firstPresent(order.getOrderNo(), ledger.getSourceNo()));
                context.setRelatedEntityType("order");
                if (order != null) context.setRelatedRecordExists(true);
            }
            default -> { }
        }
        return context;
    }

    private void fillRecoveryListContext(FinanceLedgerSourceContextVO context, FinanceLedgerVO ledger,
                                         Map<String, Object> recovery, boolean teamDividend) {
        if (recovery == null) {
            context.setSourceRecordExists(false);
            return;
        }
        String originalSourceType = mapText(recovery, "source_type");
        context.setSourceRecordExists(true);
        context.setSourceSubtype("referral_income".equals(originalSourceType)
            ? mapText(recovery, "referral_income_type") : originalSourceType);
        context.setBusinessNo(firstPresent(mapText(recovery, teamDividend ? "order_no" : "event_key"), ledger.getSourceNo()));
        context.setOrderId(mapLong(recovery, "order_id"));
        context.setOrderNo(firstPresent(mapText(recovery, "car_order_no"), mapText(recovery, "order_no"), mapText(recovery, "allocation_order_no"),
            mapText(recovery, "referral_order_no")));
        context.setStoreName(mapText(recovery, "store_name"));
        context.setPolicyId("insurance_policy_commission".equals(originalSourceType) ? mapLong(recovery, "source_id") : null);
        context.setPolicyNo(mapText(recovery, "policy_no"));
        context.setDividendBatchId(mapLong(recovery, "batch_id"));
        context.setDividendBatchNo(mapText(recovery, "batch_no"));
        context.setPeriodMonth(mapLocalDate(recovery, "period_month"));
        context.setTargetLedgerId(mapLong(recovery, "original_ledger_id"));
        context.setTargetLedgerNo(mapText(recovery, "original_ledger_no"));
        context.setReason(firstPresent(mapText(recovery, "confirmed_reason"), mapText(recovery, "reason")));
        if ("referral_income".equals(originalSourceType)) {
            context.setBusinessNo(firstPresent(mapText(recovery, "referral_record_business_no"),
                mapText(recovery, "referral_business_no"), ledger.getSourceNo()));
        }
        if ("insurance_policy_commission".equals(originalSourceType)) {
            context.setRelatedEntityType("policy");
            context.setRelatedRecordExists(context.getPolicyNo() != null);
        } else if (context.getOrderId() != null) {
            context.setRelatedEntityType("order");
            context.setRelatedRecordExists(context.getOrderNo() != null);
        } else if (context.getStoreName() != null) {
            context.setRelatedEntityType("store");
            context.setRelatedRecordExists(null);
        } else if (teamDividend && context.getDividendBatchId() != null) {
            context.setRelatedEntityType("dividend_batch");
            context.setRelatedRecordExists(context.getDividendBatchNo() != null);
        }
    }
    private boolean isStoreReferralIncome(DistReferralIncomeDetail income, DistReferralRecord referral) {
        String incomeType = income.getIncomeType();
        boolean carOrderReward = "car_order_bonus".equals(incomeType) || "car_delivery_bonus".equals(incomeType);
        return !carOrderReward && ("store".equals(referral == null ? null : referral.getReferralType())
            || Set.of("store_sign_bonus", "store_referral_10000", "store_referral_30000", "province_new_store_reward")
                .contains(StringUtils.defaultString(incomeType)));
    }

    private String contextSummary(FinanceLedgerSourceContextVO context, String sourceType) {
        if ("referral_income".equals(sourceType)) {
            return firstPresent(context.getOrderNo(), context.getStoreName(), context.getBusinessNo());
        }
        if ("income_allocation".equals(sourceType) || "income_allocation_recovery".equals(sourceType)) {
            return firstPresent(context.getOrderNo(), context.getBusinessNo());
        }
        return firstPresent(context.getOrderNo(), context.getStoreName(), context.getPolicyNo(),
            context.getSettlementNo(), context.getDividendBatchNo(), context.getTargetLedgerNo(), context.getBusinessNo());
    }

    private Long firstNonNull(Long... values) {
        for (Long value : values) if (value != null) return value;
        return null;
    }

    private <T> Map<Long, T> indexById(List<T> rows, Function<T, Long> idGetter) {
        if (rows == null || rows.isEmpty()) return Map.of();
        return rows.stream().filter(row -> idGetter.apply(row) != null)
            .collect(Collectors.toMap(idGetter, Function.identity(), (left, right) -> left));
    }
    private Map<Long, DistReferralIncomeDetail> loadReferralIncomeDetails(List<FinanceLedgerVO> records) {
        List<Long> ids = records.stream()
            .filter(item -> "referral_income".equals(item.getSourceType()))
            .map(FinanceLedgerVO::getSourceId)
            .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        List<DistReferralIncomeDetail> incomes = referralIncomeService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .in(DistReferralIncomeDetail::getId, ids));
        if (incomes == null || incomes.isEmpty()) return Map.of();
        return incomes.stream()
            .filter(item -> item.getId() != null)
            .collect(Collectors.toMap(DistReferralIncomeDetail::getId, Function.identity(), (left, right) -> left));
    }

    private String referralIncomeSummary(DistReferralIncomeDetail income) {
        String incomeType = income == null ? null : income.getIncomeType();
        return switch (StringUtils.defaultString(incomeType)) {
            case "car_order_bonus" -> "推荐下单奖励记录";
            case "car_delivery_bonus" -> "推荐交付奖励记录";
            case "store_sign_bonus", "store_referral_10000", "store_referral_30000" -> "推荐门店奖励记录";
            case "debt_recovery" -> "推荐奖励追偿记录";
            default -> "推荐奖励记录";
        };
    }

    /** 将内部来源键转换为财务人员可读的来源摘要，历史来源缺失时保留审计信息。 */
    @Override
    public FinanceLedgerSourceDetailVO getLedgerSourceDetail(Long id) {
        DistFinanceLedger ledger = ledgerMapper.selectById(id);
        if (ledger == null) throw new ServiceException("财务台账不存在");
        FinanceLedgerSourceDetailVO result = baseSourceDetail(ledger);
        switch (StringUtils.defaultString(ledger.getSourceType())) {
            case "referral_income" -> fillReferralIncomeSource(result, ledger);
            case "car_order_commission", "car_order_salesman_reward", "car_order_service_fee" -> fillCarOrderSource(result, ledger);
            case "accessory_order_commission" -> fillAccessoryOrderSource(result, ledger);
            case "charging_order_commission" -> fillChargingOrderSource(result, ledger);
            case "maintenance_order_commission" -> fillMaintenanceOrderSource(result, ledger);
            case "rescue_order_commission" -> fillRescueOrderSource(result, ledger);
            case "insurance_policy_commission" -> fillInsurancePolicySource(result, ledger);
            case "manual_adjustment", "manual_recovery" -> fillManualAdjustmentSource(result, ledger);
            case "income_allocation", "income_allocation_recovery" -> fillIncomeAllocationSource(result, ledger);
            case "monthly_agent_dividend" -> fillMonthlyDividendSource(result, ledger);
            case "team_dividend_recovery" -> fillTeamDividendRecoverySource(result, ledger);
            case "settlement_tax" -> fillSettlementTaxSource(result, ledger);
            case "commission_recovery" -> fillCommissionRecoverySource(result, ledger);
            case "free_car_commission_recovery" -> fillFreeCarCommissionRecoverySource(result, ledger);
            default -> {
                // 未登记类型不代表业务记录不存在；保留原始来源号和技术追溯字段，交由页面提示类型待补充。
                result.setSourceSummary(ledger.getSourceNo());
            }
        }
        return result;
    }

    private FinanceLedgerSourceDetailVO baseSourceDetail(DistFinanceLedger ledger) {
        FinanceLedgerSourceDetailVO result = new FinanceLedgerSourceDetailVO();
        result.setLedgerId(ledger.getId());
        result.setSourceType(ledger.getSourceType());
        result.setSourceTypeLabel(sourceTypeLabel(ledger.getSourceType()));
        result.setSourceNo(ledger.getSourceNo());
        result.setSourceContext(baseSourceContext(ledger));
        result.setBusinessType(ledger.getBusinessType());
        result.setBusinessTypeLabel(businessTypeLabel(ledger.getBusinessType()));
        result.setStoreId(ledger.getStoreId());
        result.setStoreName(storeName(ledger.getStoreId()));
        result.setBeneficiaryName(ledger.getBeneficiaryName());
        result.setAmountCents(ledger.getAmountCents());
        result.setLedgerStatus(ledger.getLedgerStatus());
        result.setOccurredTime(ledger.getOccurredTime());
        if (ledger.getSettlementId() != null) {
            DistFinanceSettlement settlement = settlementMapper.selectById(ledger.getSettlementId());
            if (settlement != null) {
                long gross = settlement.getGrossAmountCents() == null
                    ? (settlement.getTotalAmountCents() == null ? 0L : settlement.getTotalAmountCents())
                    : settlement.getGrossAmountCents();
                long tax = settlement.getFinalTaxCents() == null ? 0L : settlement.getFinalTaxCents();
                result.setGrossAmountCents(gross);
                result.setTaxAmountCents(tax);
                result.setNetAmountCents(settlement.getNetAmountCents() == null ? gross - tax : settlement.getNetAmountCents());
                result.setSettlementNo(settlement.getSettlementNo());
                result.setSettlementStatus(settlement.getSettlementStatus());
                result.setSettledTime(settlement.getConfirmedTime());
                result.setPaidTime(settlement.getPaidTime());
                DistFinanceLedger taxLedger = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getSettlementId, settlement.getId())
                    .eq(DistFinanceLedger::getSourceType, "settlement_tax")
                    .orderByDesc(DistFinanceLedger::getId).last("LIMIT 1"));
                if (taxLedger != null) {
                    result.setTaxLedgerId(taxLedger.getId());
                    result.setTaxLedgerNo(taxLedger.getLedgerNo());
                }
            }
        }
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("sourceType", ledger.getSourceType());
        audit.put("sourceId", ledger.getSourceId());
        audit.put("sourceNo", ledger.getSourceNo());
        result.setAudit(audit);
        return result;
    }

    private FinanceLedgerSourceContextVO baseSourceContext(DistFinanceLedger ledger) {
        FinanceLedgerSourceContextVO context = new FinanceLedgerSourceContextVO();
        context.setSourceSubtype(ledger.getSourceType());
        context.setBusinessNo(ledger.getSourceNo());
        return context;
    }

    private void fillManualAdjustmentSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistFinanceLedger target = ledger.getSourceId() == null ? null : ledgerMapper.selectById(ledger.getSourceId());
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        context.setTargetLedgerId(ledger.getSourceId());
        context.setTargetLedgerNo(target == null ? ledger.getSourceNo() : target.getLedgerNo());
        context.setRelatedEntityType("ledger");
        context.setRelatedRecordExists(target != null);
        context.setReason(adjustmentReason(ledger));
        result.getAudit().put("targetLedgerId", ledger.getSourceId());
        result.getAudit().put("targetLedgerNo", context.getTargetLedgerNo());
        if (context.getReason() != null) result.getAudit().put("adjustmentReason", context.getReason());
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(context.getTargetLedgerNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNo(firstPresent(context.getTargetLedgerNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNoLabel("目标台账编号");
        result.setSourceStatus("recorded");
        result.setSourceStatusLabel("已登记");
    }

    private String adjustmentReason(DistFinanceLedger ledger) {
        if (StringUtils.isEmpty(ledger.getSnapshotJson())) return null;
        try {
            JsonNode payload = objectMapper.readTree(ledger.getSnapshotJson());
            return payload.path("reason").isMissingNode() ? null : payload.path("reason").asText(null);
        } catch (JsonProcessingException exception) {
            log.warn("解析财务调账来源快照失败，ledgerId={}", ledger.getId());
            return null;
        }
    }

    private void fillMonthlyDividendSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistDividendBatchItem item = ledger.getSourceId() == null ? null : dividendBatchItemMapper.selectById(ledger.getSourceId());
        if (item == null) { markUnavailableSource(result); return; }
        DistDividendBatch batch = item.getBatchId() == null ? null : dividendBatchMapper.selectById(item.getBatchId());
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        context.setDividendBatchId(item.getBatchId());
        context.setDividendBatchNo(batch == null ? ledger.getSourceNo() : firstPresent(batch.getBatchNo(), ledger.getSourceNo()));
        context.setPeriodMonth(batch == null ? null : batch.getPeriodMonth());
        context.setBusinessNo(context.getDividendBatchNo());
        context.setRelatedEntityType("dividend_batch");
        context.setRelatedRecordExists(batch != null);
        result.setSourceExists(true);
        result.setSourceSummary(context.getDividendBatchNo());
        result.setDisplayBusinessNo(context.getDividendBatchNo());
        result.setDisplayBusinessNoLabel("分红批次号");
        result.setSourceStatus(item.getItemStatus());
        result.setSourceStatusLabel(dividendItemStatusLabel(item.getItemStatus()));
        result.getAudit().put("dividendBatchItemId", item.getId());
        result.getAudit().put("dividendBatchId", item.getBatchId());
    }

    private String dividendItemStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "draft" -> "待审核";
            case "paid", "settled" -> "已入账";
            case "reversed" -> "已冲正";
            default -> "分红项状态：" + StringUtils.defaultString(status, "未知");
        };
    }

    private void fillTeamDividendRecoverySource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        Map<String, Object> recovery;
        try {
            recovery = teamDividendRecoveryService.detail(ledger.getSourceId());
        } catch (ServiceException exception) {
            markUnavailableSource(result);
            return;
        }
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        context.setSourceSubtype(mapText(recovery, "source_type"));
        context.setOrderId(firstNonNull(mapLong(recovery, "order_id"), mapLong(recovery, "allocation_order_id")));
        context.setOrderNo(firstPresent(mapText(recovery, "order_no"), ledger.getSourceNo()));
        context.setDividendBatchId(mapLong(recovery, "batch_id"));
        context.setDividendBatchNo(firstPresent(mapText(recovery, "batch_no"), ledger.getSourceNo()));
        context.setPeriodMonth(mapLocalDate(recovery, "period_month"));
        context.setBusinessNo(firstPresent(context.getOrderNo(), context.getDividendBatchNo()));
        context.setReason(mapText(recovery, "reason"));
        context.setRelatedEntityType(context.getOrderId() == null ? "dividend_batch" : "order");
        context.setRelatedRecordExists(context.getOrderId() == null ? null : carOrderService.getById(context.getOrderId()) != null);
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(context.getOrderNo(), context.getDividendBatchNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNo(result.getSourceSummary());
        result.setDisplayBusinessNoLabel(context.getOrderId() == null ? "分红批次号" : "购车订单号");
        result.setSourceStatus(mapText(recovery, "recovery_status"));
        result.setSourceStatusLabel(recoveryStatusLabel(mapText(recovery, "recovery_status")));
        result.getAudit().put("teamDividendRecoveryId", ledger.getSourceId());
        result.getAudit().put("allocationId", mapLong(recovery, "allocation_id"));
        if (context.getOrderId() != null) {
            CarOrder order = carOrderService.getById(context.getOrderId());
            if (order != null) {
                context.setOrderNo(firstPresent(order.getOrderNo(), context.getOrderNo()));
                result.getAudit().put("carOrderId", order.getId());
                setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
            }
        }
    }

    private String recoveryStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "pending" -> "待财务确认";
            case "confirmed" -> "已确认追偿";
            case "recovered" -> "已完成追偿";
            case "waived" -> "已豁免";
            default -> "追偿状态：" + StringUtils.defaultString(status, "未知");
        };
    }

    private void fillSettlementTaxSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistFinanceSettlement settlement = ledger.getSourceId() == null ? null : settlementMapper.selectById(ledger.getSourceId());
        if (settlement == null) { markUnavailableSource(result); return; }
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        context.setSettlementId(settlement.getId());
        context.setSettlementNo(firstPresent(settlement.getSettlementNo(), ledger.getSourceNo()));
        context.setBusinessNo(context.getSettlementNo());
        context.setRelatedEntityType("settlement");
        context.setRelatedRecordExists(true);
        result.setSourceExists(true);
        result.setSourceSummary(context.getSettlementNo());
        result.setDisplayBusinessNo(context.getSettlementNo());
        result.setDisplayBusinessNoLabel("结算单号");
        result.setSourceStatus(settlement.getSettlementStatus());
        result.setSourceStatusLabel(settlementStatusLabel(settlement.getSettlementStatus()));
        result.getAudit().put("settlementId", settlement.getId());
    }

    private String settlementStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "draft" -> "草稿";
            case "confirmed" -> "已确认";
            case "paid" -> "已付款";
            case "cancelled" -> "已取消";
            default -> "结算状态：" + StringUtils.defaultString(status, "未知");
        };
    }

    private void fillCommissionRecoverySource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        if (commissionRecoveryService == null || ledger.getSourceId() == null) {
            markUnavailableSource(result);
            return;
        }
        Map<String, Object> recovery;
        try {
            recovery = commissionRecoveryService.detail(ledger.getSourceId());
        } catch (ServiceException exception) {
            markUnavailableSource(result);
            return;
        }
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        String originalSourceType = mapText(recovery, "source_type");
        Long originalSourceId = mapLong(recovery, "source_id");
        context.setSourceSubtype(originalSourceType);
        context.setBusinessNo(firstPresent(mapText(recovery, "event_key"), ledger.getSourceNo()));
        context.setTargetLedgerId(mapLong(recovery, "original_ledger_id"));
        context.setTargetLedgerNo(mapText(recovery, "ledger_no"));
        context.setReason(firstPresent(mapText(recovery, "confirmed_reason"), mapText(recovery, "reason")));
        context.setOrderId(mapLong(recovery, "order_id"));
        result.setSourceExists(true);
        result.setSourceStatus(mapText(recovery, "recovery_status"));
        result.setSourceStatusLabel(recoveryStatusLabel(mapText(recovery, "recovery_status")));
        result.getAudit().put("commissionRecoveryId", ledger.getSourceId());
        result.getAudit().put("originalLedgerId", context.getTargetLedgerId());

        if ("insurance_policy_commission".equals(originalSourceType)) {
            CarInsurancePolicy policy = originalSourceId == null ? null : insurancePolicyMapper.selectById(originalSourceId);
            context.setPolicyId(originalSourceId);
            context.setPolicyNo(policy == null ? null : policy.getPolicyNo());
            context.setRelatedEntityType("policy");
            context.setRelatedRecordExists(policy != null);
            if (policy != null) {
                context.setOrderId(policy.getOrderId());
                result.setDisplayBusinessNo(policy.getPolicyNo());
                result.setDisplayBusinessNoLabel("保单号");
                result.getAudit().put("policyId", policy.getId());
                setSourceRoute(result, "InsuranceAdmin", Map.of("policyId", policy.getId()));
            }
            result.setSourceSummary(firstPresent(context.getPolicyNo(), context.getBusinessNo(), ledger.getSourceNo()));
            return;
        }
        if ("income_allocation".equals(originalSourceType) || "income_allocation_recovery".equals(originalSourceType)) {
            DistIncomeAllocation allocation = originalSourceId == null ? null : incomeAllocationMapper.selectById(originalSourceId);
            if (allocation != null) {
                context.setSourceSubtype(allocation.getSourceType());
                context.setOrderId(allocation.getOrderId());
                context.setOrderNo(firstPresent(allocation.getOrderNo(), mapText(recovery, "order_no")));
                context.setBusinessNo(firstPresent(context.getOrderNo(), context.getBusinessNo()));
            }
        } else if ("referral_income".equals(originalSourceType)) {
            DistReferralIncomeDetail income = originalSourceId == null ? null : referralIncomeService.getById(originalSourceId);
            if (income != null) {
                DistReferralRecord referral = income.getReferralRecordId() == null
                    ? null : referralRecordService.getById(income.getReferralRecordId());
                context.setSourceSubtype(income.getIncomeType());
                context.setBusinessNo(firstPresent(referral == null ? null : referral.getBusinessNo(), income.getBusinessNo()));
                if (isStoreReferralIncome(income, referral)) {
                    Long storeId = firstNonNull(referral == null ? null : referral.getRefereeStoreId(), income.getStoreId());
                    String sourceStoreName = firstPresent(storeId == null ? null : storeName(storeId),
                        referral == null ? null : referral.getStoreName());
                    context.setStoreId(storeId);
                    context.setStoreName(sourceStoreName);
                    context.setRelatedEntityType("store");
                    context.setRelatedRecordExists(sourceStoreName == null && storeId != null ? false : null);
                    result.setSourceSummary(firstPresent(sourceStoreName, context.getBusinessNo()));
                    result.setDisplayBusinessNo(context.getBusinessNo());
                    result.setDisplayBusinessNoLabel("推荐记录编号");
                    if (storeId != null && sourceStoreName != null) {
                        Map<String, Object> query = new LinkedHashMap<>();
                        query.put("storeId", storeId);
                        if (referral != null && referral.getId() != null) query.put("referralRecordId", referral.getId());
                        setSourceRoute(result, "DistStoreAdmin", query);
                    }
                    return;
                }
                context.setOrderId(firstNonNull(income.getOrderId(), referral == null ? null : referral.getOrderId()));
                context.setOrderNo(referral == null ? null : referral.getOrderNo());
            }
        }
        if (context.getOrderId() != null) {
            CarOrder order = carOrderService.getById(context.getOrderId());
            context.setRelatedEntityType("order");
            context.setRelatedRecordExists(order != null);
            if (order != null) {
                context.setOrderNo(firstPresent(order.getOrderNo(), context.getOrderNo()));
                result.setDisplayBusinessNo(context.getOrderNo());
                result.setDisplayBusinessNoLabel("购车订单号");
                result.getAudit().put("carOrderId", order.getId());
                setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
            }
        }
        result.setSourceSummary(firstPresent(context.getOrderNo(), context.getBusinessNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNo(firstPresent(context.getOrderNo(), context.getBusinessNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNoLabel(context.getOrderId() == null ? "追偿业务号" : "购车订单号");
    }
    private void fillFreeCarCommissionRecoverySource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistFinanceLedger original = ledger.getSourceId() == null ? null : ledgerMapper.selectById(ledger.getSourceId());
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(original != null);
        context.setTargetLedgerId(ledger.getSourceId());
        context.setTargetLedgerNo(original == null ? null : original.getLedgerNo());
        context.setBusinessNo(ledger.getSourceNo());
        context.setOrderNo(ledger.getSourceNo());
        context.setRelatedEntityType("order");
        if (original == null) {
            markUnavailableSource(result);
            context.setTargetLedgerId(ledger.getSourceId());
            context.setTargetLedgerNo(null);
            return;
        }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(ledger.getSourceNo(), original.getSourceNo(), original.getLedgerNo()));
        result.setDisplayBusinessNo(firstPresent(ledger.getSourceNo(), original.getSourceNo()));
        result.setDisplayBusinessNoLabel("购车订单号");
        result.getAudit().put("originalLedgerId", original.getId());
        result.getAudit().put("originalLedgerNo", original.getLedgerNo());
        if (Set.of("car_order_commission", "car_order_salesman_reward", "car_order_service_fee")
                .contains(original.getSourceType())) {
            CarOrder order = carOrderService.getById(original.getSourceId());
            if (order != null) {
                context.setOrderId(order.getId());
                context.setOrderNo(firstPresent(order.getOrderNo(), ledger.getSourceNo()));
                context.setRelatedRecordExists(true);
                result.setSourceSummary(context.getOrderNo());
                result.setDisplayBusinessNo(context.getOrderNo());
                result.getAudit().put("carOrderId", order.getId());
                setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
            } else {
                context.setRelatedRecordExists(false);
            }
        }
    }

    private String mapText(Map<String, Object> row, String key) {
        if (row == null) return null;
        Object value = row.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private LocalDate mapLocalDate(Map<String, Object> row, String key) {
        if (row == null) return null;
        Object value = row.get(key);
        if (value instanceof LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value == null) return null;
        try { return LocalDate.parse(String.valueOf(value)); } catch (RuntimeException ignored) { return null; }
    }
    private Long mapLong(Map<String, Object> row, String key) {
        if (row == null) return null;
        Object value = row.get(key);
        if (value instanceof Number number) return number.longValue();
        if (value == null) return null;
        try { return Long.valueOf(String.valueOf(value)); } catch (NumberFormatException ignored) { return null; }
    }
    private void fillReferralIncomeSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistReferralIncomeDetail income = ledger.getSourceId() == null ? null : referralIncomeService.getById(ledger.getSourceId());
        if (income == null) { markUnavailableSource(result); return; }
        DistReferralRecord referral = income.getReferralRecordId() == null
            ? null : referralRecordService.getById(income.getReferralRecordId());
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        context.setSourceSubtype(income.getIncomeType());
        context.setBusinessNo(firstPresent(referral == null ? null : referral.getBusinessNo(), income.getBusinessNo(), ledger.getSourceNo()));
        context.setOrderId(firstNonNull(income.getOrderId(), referral == null ? null : referral.getOrderId()));
        context.setStoreId(income.getStoreId());
        result.setSourceTypeLabel(sourceTypeLabel(ledger.getSourceType(), income.getIncomeType()));
        result.setSourceExists(true);
        result.setSourceStatus(income.getIncomeStatus());
        result.setSourceStatusLabel(referralIncomeStatusLabel(income.getIncomeStatus()));
        if (income.getStoreId() != null) applyStore(result, income.getStoreId());

        if (isStoreReferralIncome(income, referral)) {
            if (!"province_new_store_reward".equals(income.getIncomeType())) {
                result.setSourceTypeLabel("荐店奖励");
            }
            // 荐店奖励以被推荐门店为业务主体；历史记录缺少 referralRecord 时仍使用收益行和台账快照。
            Long promotedStoreId = firstNonNull(referral == null ? null : referral.getRefereeStoreId(),
                income.getStoreId(), result.getStoreId());
            String actualStoreName = promotedStoreId == null ? null : storeName(promotedStoreId);
            if (promotedStoreId != null && actualStoreName != null) {
                result.setStoreId(promotedStoreId);
                result.setStoreName(actualStoreName);
            }
            String promotedStoreName = firstPresent(actualStoreName,
                referral == null ? null : referral.getStoreName(), result.getStoreName());
            context.setStoreId(promotedStoreId);
            context.setStoreName(promotedStoreName);
            context.setRelatedEntityType("store");
            if (promotedStoreId != null) {
                context.setRelatedRecordExists(actualStoreName != null || promotedStoreName != null ? null : false);
            }
            result.setDisplayBusinessNo(firstPresent(referral == null ? null : referral.getBusinessNo(),
                income.getBusinessNo(), ledger.getSourceNo()));
            result.setDisplayBusinessNoLabel("推荐记录编号");
            result.setSourceSummary(promotedStoreName == null ? context.getBusinessNo() : "推荐门店：" + promotedStoreName);
            result.getAudit().put("referralRecordId", referral == null ? null : referral.getId());
            result.getAudit().put("referralBusinessNo", referral == null ? null : referral.getBusinessNo());
            if (promotedStoreId != null && actualStoreName != null) {
                Map<String, Object> query = new LinkedHashMap<>();
                query.put("storeId", promotedStoreId);
                if (referral != null && referral.getId() != null) query.put("referralRecordId", referral.getId());
                setSourceRoute(result, "DistStoreAdmin", query);
            }
            return;
        }

        CarOrder order = context.getOrderId() == null ? null : carOrderService.getById(context.getOrderId());
        String orderNo = firstPresent(referral == null ? null : referral.getOrderNo(), order == null ? null : order.getOrderNo());
        context.setOrderNo(orderNo);
        if (context.getOrderId() != null) {
            context.setRelatedEntityType("order");
            context.setRelatedRecordExists(order != null);
        }
        result.setSourceSummary(firstPresent(orderNo, context.getBusinessNo()));
        result.setDisplayBusinessNo(firstPresent(orderNo, referral == null ? null : referral.getBusinessNo(),
            income.getBusinessNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNoLabel(StringUtils.isNotEmpty(orderNo) ? "购车订单号" : "推荐记录编号");
        if (referral != null) {
            result.getAudit().put("referralRecordId", referral.getId());
            result.getAudit().put("referralBusinessNo", referral.getBusinessNo());
        }
        if (order != null) setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
    }
    /** 台账来源号保存订单号，但 sourceId 指向收益归属记录；详情先还原归属记录再进入车辆订单。 */
    private void fillIncomeAllocationSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistIncomeAllocation allocation = ledger.getSourceId() == null
            ? null : incomeAllocationMapper.selectById(ledger.getSourceId());
        if (allocation == null) { markUnavailableSource(result); return; }

        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(true);
        context.setSourceSubtype(allocation.getSourceType());
        context.setOrderId(allocation.getOrderId());
        context.setOrderNo(firstPresent(allocation.getOrderNo(), ledger.getSourceNo()));
        context.setBusinessNo(context.getOrderNo());
        context.setStoreId(allocation.getStoreId());
        context.setRelatedEntityType("order");
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(context.getOrderNo(), context.getBusinessNo(), String.valueOf(allocation.getId())));
        result.setDisplayBusinessNo(firstPresent(context.getOrderNo(), String.valueOf(allocation.getId())));
        result.setDisplayBusinessNoLabel(StringUtils.isNotEmpty(context.getOrderNo()) ? "购车订单号" : "收益归属记录编号");
        result.setSourceStatus(allocation.getAllocationStatus());
        result.setSourceStatusLabel(incomeAllocationStatusLabel(allocation.getAllocationStatus()));
        result.getAudit().put("incomeAllocationId", allocation.getId());
        result.getAudit().put("allocationSourceType", allocation.getSourceType());
        result.getAudit().put("allocationStatus", allocation.getAllocationStatus());

        String businessSourceLabel = sourceTypeLabel(allocation.getSourceType());
        // 正向收益可按底表来源细化；追偿流水必须保留追偿类型。
        if ("income_allocation".equals(ledger.getSourceType()) && !"其他来源".equals(businessSourceLabel)) {
            result.setSourceTypeLabel(businessSourceLabel);
        }
        CarOrder order = allocation.getOrderId() == null ? null : carOrderService.getById(allocation.getOrderId());
        context.setRelatedRecordExists(allocation.getOrderId() == null ? null : order != null);
        if (order == null) return;
        context.setOrderNo(firstPresent(order.getOrderNo(), context.getOrderNo()));
        context.setStoreId(order.getStoreId());
        result.setSourceSummary(context.getOrderNo());
        result.setDisplayBusinessNo(context.getOrderNo());
        result.setDisplayBusinessNoLabel("购车订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus().getCode()));
        result.setSourceStatusLabel(order.getOrderStatus() == null ? "状态暂不可用" : order.getOrderStatus().getMessage());
        result.getAudit().put("carOrderId", order.getId());
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
    }
    private String incomeAllocationStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "pending" -> "待生效";
            case "eligible" -> "可结算";
            case "batched" -> "已入分红批次";
            case "settled" -> "已结算";
            case "reversed" -> "已冲正";
            case "excluded" -> "已排除";
            default -> "状态暂不可用";
        };
    }

    private void fillCarOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        CarOrder order = ledger.getSourceId() == null ? null : carOrderService.getById(ledger.getSourceId());
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(order != null);
        context.setOrderId(ledger.getSourceId());
        context.setOrderNo(order == null ? ledger.getSourceNo() : firstPresent(order.getOrderNo(), ledger.getSourceNo()));
        context.setBusinessNo(context.getOrderNo());
        context.setRelatedEntityType("order");
        context.setRelatedRecordExists(order != null);
        if (order == null) { markUnavailableSource(result); return; }
        context.setStoreId(order.getStoreId());
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(order.getOrderNo(), "购车订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("购车订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus().getCode()));
        result.setSourceStatusLabel(order.getOrderStatus() == null ? "状态暂不可用" : order.getOrderStatus().getMessage());
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
    }

    private void setOrderSourceContext(FinanceLedgerSourceDetailVO result, Long orderId, String orderNo,
                                       Long storeId, boolean orderExists) {
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(orderExists);
        context.setOrderId(orderId);
        context.setOrderNo(orderNo);
        context.setBusinessNo(orderNo);
        context.setStoreId(storeId);
        context.setRelatedEntityType("order");
        context.setRelatedRecordExists(orderExists);
    }

    private void fillAccessoryOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistAccessoryOrder order = ledger.getSourceId() == null ? null : accessoryOrderService.getById(ledger.getSourceId());
        setOrderSourceContext(result, ledger.getSourceId(), order == null ? ledger.getSourceNo() : order.getOrderNo(),
            order == null ? null : order.getStoreId(), order != null);
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(order.getOrderNo(), "配件订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("配件订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus()));
        result.setSourceStatusLabel(accessoryOrderStatusLabel(order.getOrderStatus()));
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "accessory", "orderId", order.getId()));
    }

    private void fillChargingOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistChargingOrder order = ledger.getSourceId() == null ? null : chargingOrderService.getById(ledger.getSourceId());
        setOrderSourceContext(result, ledger.getSourceId(), order == null ? ledger.getSourceNo() : order.getOrderNo(), null, order != null);
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(order.getOrderNo(), "充电订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("充电订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus().getCode()));
        result.setSourceStatusLabel(order.getOrderStatus() == null ? "状态暂不可用" : order.getOrderStatus().getMessage());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "charging", "orderId", order.getId()));
    }

    private void fillMaintenanceOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistMaintenanceOrder order = ledger.getSourceId() == null ? null : maintenanceOrderService.getById(ledger.getSourceId());
        setOrderSourceContext(result, ledger.getSourceId(), order == null ? ledger.getSourceNo() : order.getOrderNo(),
            order == null ? null : order.getStoreId(), order != null);
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(order.getOrderNo(), "维保订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("维保订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus()));
        result.setSourceStatusLabel(serviceOrderStatusLabel(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus())));
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "maintenance", "orderId", order.getId()));
    }

    private void fillRescueOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistRescueOrder order = ledger.getSourceId() == null ? null : rescueOrderService.getById(ledger.getSourceId());
        setOrderSourceContext(result, ledger.getSourceId(), order == null ? ledger.getSourceNo() : order.getOrderNo(),
            order == null ? null : order.getStoreId(), order != null);
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(order.getOrderNo(), "道路救援订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("道路救援订单号");
        result.setSourceStatus(order.getOrderStatus());
        result.setSourceStatusLabel(serviceOrderStatusLabel(order.getOrderStatus()));
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "rescue", "orderId", order.getId()));
    }

    private void fillInsurancePolicySource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        CarInsurancePolicy policy = ledger.getSourceId() == null ? null : insurancePolicyMapper.selectById(ledger.getSourceId());
        FinanceLedgerSourceContextVO context = result.getSourceContext();
        context.setSourceRecordExists(policy != null);
        context.setPolicyId(ledger.getSourceId());
        context.setPolicyNo(policy == null ? ledger.getSourceNo() : firstPresent(policy.getPolicyNo(), ledger.getSourceNo()));
        context.setBusinessNo(context.getPolicyNo());
        context.setRelatedEntityType("policy");
        context.setRelatedRecordExists(policy != null);
        if (policy == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(policy.getPolicyNo(), policy.getProductName(), ledger.getSourceNo()));
        result.setDisplayBusinessNo(firstPresent(policy.getPolicyNo(), policy.getProductName(), ledger.getSourceNo()));
        result.setDisplayBusinessNoLabel(StringUtils.isNotEmpty(policy.getPolicyNo()) ? "保单号" : "保险产品");
        result.setSourceStatus(policy.getStatus());
        result.setSourceStatusLabel(insurancePolicyStatusLabel(policy.getStatus()));
        result.getAudit().put("carOrderId", policy.getOrderId());
        setSourceRoute(result, "InsuranceAdmin", Map.of("policyId", policy.getId()));
    }
    private void setSourceRoute(FinanceLedgerSourceDetailVO result, String routeName, Map<String, Object> query) {
        result.setSourceRouteName(routeName);
        result.setSourceRouteQuery(new LinkedHashMap<>(query));
    }

    private void applyStore(FinanceLedgerSourceDetailVO result, Long storeId) {
        if (storeId != null) {
            result.setStoreId(storeId);
            result.setStoreName(storeName(storeId));
        }
    }

    private void markUnavailableSource(FinanceLedgerSourceDetailVO result) {
        result.setSourceExists(false);
        result.setSourceSummary("关联来源记录不存在");
        result.setSourceStatus("unavailable");
        result.setSourceStatusLabel("关联记录不存在");
        if (result.getSourceContext() != null) result.getSourceContext().setSourceRecordExists(false);
    }
    private String storeName(Long storeId) {
        if (storeId == null) return null;
        DistStore store = distStoreService.getById(storeId);
        return store == null ? null : store.getStoreName();
    }

    private String sourceTypeLabel(String sourceType) {
        return sourceTypeLabel(sourceType, null);
    }

    private String sourceTypeLabel(String sourceType, String incomeType) {
        return switch (StringUtils.defaultString(sourceType)) {
            case "referral_income" -> referralIncomeLabel(incomeType);
            case "car_order_commission" -> "购车订单佣金";
            case "car_order_salesman_reward" -> "业务员下单提成";
            case "car_order_service_fee" -> "购车交付服务费";
            case "accessory_order_commission" -> "配件订单佣金";
            case "charging_order_commission" -> "充电订单佣金";
            case "maintenance_order_commission" -> "维保订单佣金";
            case "rescue_order_commission" -> "道路救援佣金";
            case "insurance_policy_commission" -> "保险保单佣金";
            case "settlement_tax" -> "结算扣税";
            case "manual_adjustment" -> "人工调账";
            case "manual_recovery" -> "人工追偿";
            case "commission_recovery" -> "佣金追偿抵扣";
            case "income_allocation" -> "订单收益归属";
            case "income_allocation_recovery" -> "订单收益追偿";
            case "monthly_agent_dividend" -> "月度代理分红";
            case "team_dividend_recovery" -> "团队分红追偿";
            case "free_car_commission_recovery" -> "赠车订单佣金追偿";
            default -> "其他来源";
        };
    }

    private String referralIncomeLabel(String incomeType) {
        return switch (StringUtils.defaultString(incomeType)) {
            case "car_order_bonus" -> "推荐下单奖励";
            case "car_delivery_bonus" -> "推荐交付奖励";
            case "store_sign_bonus", "store_referral_10000", "store_referral_30000" -> "荐店奖励";
            case "debt_recovery" -> "推荐奖励追偿";
            case "manager_bonus" -> "营销主管奖励";
            case "province_car_reward" -> "省级购车奖励";
            case "province_new_store_reward" -> "省级新店奖励";
            case "milestone_bonus" -> "推荐里程碑奖励";
            case "milestone_paid_installment_refund" -> "贷款推荐还款奖励";
            case "reverse" -> "推荐收益冲正";
            default -> "推荐奖励";
        };
    }

    private String businessTypeLabel(String businessType) {
        return switch (StringUtils.defaultString(businessType)) {
            case "new_car" -> "车辆销售";
            case "used_car" -> "二手车";
            case "accessory" -> "配件";
            case "charging" -> "充电";
            case "after_sale" -> "售后服务";
            case "insurance" -> "保险";
            case "tax_withholding" -> "结算扣税";
            case "referral" -> "推荐奖励";
            case CommissionRecoveryService.WALLET_HIERARCHY -> "普通佣金追偿";
            case CommissionRecoveryService.WALLET_DIRECT_REFERRAL -> "个人推荐追偿";
            default -> "其他业务";
        };
    }

    private String referralIncomeStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "pending" -> "待生效";
            case "available" -> "待结算";
            case "settled" -> "已结算";
            case "reversed" -> "已冲正";
            case "cancelled" -> "已取消";
            default -> "状态暂不可用";
        };
    }

    private String accessoryOrderStatusLabel(Integer status) {
        AccessoryOrderStatus value = AccessoryOrderStatus.fromCode(status);
        return value == null ? "状态暂不可用" : value.getMessage();
    }

    private String serviceOrderStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "0" -> "待确认";
            case "1" -> "已接单";
            case "2" -> "服务中";
            case "3" -> "已完成";
            case "4" -> "已取消";
            default -> "状态暂不可用";
        };
    }

    private String insurancePolicyStatusLabel(String status) {
        return switch (StringUtils.defaultString(status)) {
            case "draft" -> "草稿";
            case "effective" -> "已生效";
            case "expired" -> "已到期";
            case "cancelled" -> "已取消";
            default -> "状态暂不可用";
        };
    }

    private String firstPresent(String... values) {
        for (String value : values) if (StringUtils.isNotEmpty(value)) return value;
        return null;
    }

    private String defaultText(String value, String fallback) {
        return StringUtils.isEmpty(value) ? fallback : value;
    }

    /** 为财务台账补充推荐奖励组信息；组关系来自收益明细，不依赖固定奖励金额或业务号格式。 */
    private void enrichDirectReferralGroups(List<FinanceLedgerVO> records) {
        if (records == null || records.isEmpty()) return;
        List<Long> incomeIds = records.stream()
            .filter(item -> "referral_income".equals(item.getSourceType()))
            .map(FinanceLedgerVO::getSourceId).filter(Objects::nonNull).distinct().toList();
        if (incomeIds.isEmpty()) return;
        List<DistReferralIncomeDetail> currentIncomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>().in(DistReferralIncomeDetail::getId, incomeIds));
        List<DistReferralIncomeDetail> directCurrent = currentIncomes.stream()
            .filter(this::isDirectReferralIncome).toList();
        if (directCurrent.isEmpty()) return;
        List<Long> orderIds = directCurrent.stream().map(DistReferralIncomeDetail::getOrderId).distinct().toList();
        List<Long> userIds = directCurrent.stream().map(DistReferralIncomeDetail::getUserId).distinct().toList();
        List<DistReferralIncomeDetail> allIncomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getBusinessType, "referral")
                .in(DistReferralIncomeDetail::getIncomeType, "car_order_bonus", "car_delivery_bonus")
                .in(DistReferralIncomeDetail::getOrderId, orderIds)
                .in(DistReferralIncomeDetail::getUserId, userIds));
        List<Long> allIncomeIds = allIncomes.stream().map(DistReferralIncomeDetail::getId)
            .filter(Objects::nonNull).toList();
        Map<Long, DistFinanceLedger> incomeLedgers = allIncomeIds.isEmpty() ? Map.of() : ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSourceType, "referral_income")
                .in(DistFinanceLedger::getSourceId, allIncomeIds))
            .stream().collect(Collectors.toMap(DistFinanceLedger::getSourceId, Function.identity(), (left, right) -> left));
        Map<Long, DistReferralIncomeDetail> incomeById = allIncomes.stream()
            .filter(item -> item.getId() != null)
            .collect(Collectors.toMap(DistReferralIncomeDetail::getId, Function.identity(), (left, right) -> left));
        for (FinanceLedgerVO record : records) {
            DistReferralIncomeDetail income = incomeById.get(record.getSourceId());
            if (!isDirectReferralIncome(income)) continue;
            String groupKey = income.getOrderId() + ":" + income.getUserId();
            record.setReferralSettlementGroupKey(groupKey);
            record.setReferralRewardType(income.getIncomeType());
            List<DistReferralIncomeDetail> pair = allIncomes.stream()
                .filter(item -> Objects.equals(item.getOrderId(), income.getOrderId()))
                .filter(item -> Objects.equals(item.getUserId(), income.getUserId()))
                .toList();
            DistReferralIncomeDetail pairedIncome = pair.stream()
                .filter(item -> !Objects.equals(item.getIncomeType(), income.getIncomeType()))
                .findFirst().orElse(null);
            DistFinanceLedger pairedLedger = pairedIncome == null ? null : incomeLedgers.get(pairedIncome.getId());
            record.setPairedLedgerId(pairedLedger == null ? null : pairedLedger.getId());
            record.setPairedLedgerAmountCents(pairedLedger == null ? null : pairedLedger.getAmountCents());
            boolean complete = pair.size() == 2 && pair.stream().map(DistReferralIncomeDetail::getIncomeType)
                .collect(Collectors.toSet()).size() == 2
                && pair.stream().allMatch(item -> STATUS_AVAILABLE.equals(item.getIncomeStatus()))
                && pair.stream().map(item -> incomeLedgers.get(item.getId())).allMatch(item -> item != null
                    && STATUS_AVAILABLE.equals(item.getLedgerStatus()) && item.getSettlementId() == null);
            record.setReferralSettlementGroupComplete(complete);
            if (!complete) {
                String reason = pairedIncome == null ? "需等待同订单交付奖励生成"
                    : !STATUS_AVAILABLE.equals(pairedIncome.getIncomeStatus()) ? "同订单另一笔奖励尚未可结算"
                    : pairedLedger == null ? "同订单另一笔奖励台账尚未生成"
                    : pairedLedger.getSettlementId() != null ? "同订单另一笔奖励已进入其他结算单"
                    : "同订单两笔奖励必须同时可结算";
                record.setReferralSettlementGroupBlockReason(reason);
            }
        }
    }

    private boolean isDirectReferralIncome(DistReferralIncomeDetail income) {
        return income != null && "referral".equals(income.getBusinessType())
            && ("car_order_bonus".equals(income.getIncomeType()) || "car_delivery_bonus".equals(income.getIncomeType()))
            && income.getOrderId() != null && income.getUserId() != null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseLedger(Long id, FinanceLedgerReverseDTO dto) {
        DistFinanceLedger ledger = ledgerMapper.selectById(id);
        if (ledger == null) {
            throw new ServiceException("财务台账不存在");
        }
        if (!List.of(STATUS_AVAILABLE, STATUS_SETTLED).contains(ledger.getLedgerStatus())) {
            throw new ServiceException("仅可用或已结算台账允许冲正，已提现资金必须通过追偿流程处理");
        }
        if (ledger.getWithdrawalId() != null || (withdrawalItemMapper != null
            && withdrawalItemMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
                .eq(DistFinanceWithdrawalItem::getLedgerId, id)
                .in(DistFinanceWithdrawalItem::getAllocationStatus, "reserved", "paid")) > 0)) {
            throw new ServiceException("台账已关联提现申请或提现分配，不能直接冲正");
        }
        if (ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, id)
            .eq(DistFinanceLedger::getLedgerStatus, ledger.getLedgerStatus())
            .set(DistFinanceLedger::getLedgerStatus, "reversed")
            .set(DistFinanceLedger::getReversalReason, dto.getReason().trim())
            .set(DistFinanceLedger::getReversedBy, SecurityUtils.getUsername())
            .set(DistFinanceLedger::getReversedTime, LocalDateTime.now())
            .set(DistFinanceLedger::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("台账状态已变化，请刷新后重试");
        }
    }

    @Override
    public IPage<FinanceSettlementVO> listSettlement(Integer pageNum, Integer pageSize, String ledgerType) {
        String normalizedType = StringUtils.isEmpty(ledgerType) ? null : ledgerType.trim();
        if (normalizedType != null && !Set.of(TYPE_COMMISSION, TYPE_DELIVERY).contains(normalizedType)) {
            throw new ServiceException("普通结算仅支持常规佣金或交付服务费");
        }
        LambdaQueryWrapper<DistFinanceSettlement> wrapper = new LambdaQueryWrapper<DistFinanceSettlement>()
            .in(normalizedType == null, DistFinanceSettlement::getLedgerType, TYPE_COMMISSION, TYPE_DELIVERY)
            .eq(normalizedType != null, DistFinanceSettlement::getLedgerType, normalizedType)
            .orderByDesc(DistFinanceSettlement::getCreateTime);
        IPage<DistFinanceSettlement> page = settlementMapper.selectPage(
            new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 20, 200)),
            wrapper);
        return page.convert(item -> BeanUtils.copyTo(item, FinanceSettlementVO::new));
    }

    @Override
    public IPage<FinanceWithdrawalVO> listWithdrawal(FinanceWithdrawalQueryDTO query) {
        FinanceWithdrawalQueryDTO safeQuery = query == null ? new FinanceWithdrawalQueryDTO() : query;
        LambdaQueryWrapper<DistFinanceWithdrawal> wrapper = new LambdaQueryWrapper<DistFinanceWithdrawal>()
            // 通知深链必须按主键精确定位，不能把 ID 当作申请单号模糊匹配后误展示其他申请。
            .eq(safeQuery.getId() != null, DistFinanceWithdrawal::getId, safeQuery.getId())
            .like(StringUtils.isNotEmpty(safeQuery.getWithdrawalNo()), DistFinanceWithdrawal::getWithdrawalNo,
                safeQuery.getWithdrawalNo())
            .like(StringUtils.isNotEmpty(safeQuery.getApplicantName()), DistFinanceWithdrawal::getApplicantName,
                safeQuery.getApplicantName())
            .eq(StringUtils.isNotEmpty(safeQuery.getAuditStatus()), DistFinanceWithdrawal::getAuditStatus,
                safeQuery.getAuditStatus())
            .orderByDesc(DistFinanceWithdrawal::getCreateTime);
        IPage<DistFinanceWithdrawal> page = withdrawalMapper.selectPage(
            new Page<>(PageUtils.normalizePageNum(safeQuery.getPageNum()),
                PageUtils.normalizePageSize(safeQuery.getPageSize(), 20, 200)), wrapper);
        // 批量关联出款事实，避免列表逐条查库；渠道成功但未核销也要展示真实状态。
        Map<Long, com.ruoyi.server.entity.domain.PayoutTransaction> payoutIndex = payoutMapper == null || page.getRecords().isEmpty()
            ? Map.of() : payoutMapper.selectList(new LambdaQueryWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
                .in(com.ruoyi.server.entity.domain.PayoutTransaction::getWithdrawalId,
                    page.getRecords().stream().map(DistFinanceWithdrawal::getId).toList()))
                .stream().collect(Collectors.toMap(com.ruoyi.server.entity.domain.PayoutTransaction::getWithdrawalId,
                    Function.identity()));
        return page.convert(item -> withdrawalView(item, payoutIndex.get(item.getId())));
    }

    private FinanceWithdrawalVO withdrawalView(DistFinanceWithdrawal withdrawal, com.ruoyi.server.entity.domain.PayoutTransaction payout) {
        FinanceWithdrawalVO view = BeanUtils.copyTo(withdrawal, FinanceWithdrawalVO::new);
        view.setOnlinePayout(payout != null);
        if (payout != null) {
            view.setPayoutStatus(payout.getStatus().toLowerCase(Locale.ROOT));
            view.setPayoutEnvironment(payout.getPaymentEnvironment());
            view.setPayoutBusinessSettled(Boolean.TRUE.equals(payout.getBusinessSettled()));
            view.setCanCancelOnlinePayout("approved".equals(withdrawal.getAuditStatus())
                && !Set.of("SUCCESS", "FAILED", "CLOSED").contains(payout.getStatus())
                && (payout.getFirstAttemptAt() == null || "WECHAT".equals(payout.getProvider()))
                && (payout.getChannelLeaseUntil() == null || !payout.getChannelLeaseUntil().isAfter(LocalDateTime.now())));
        }
        return view;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSettlement(FinanceSettlementCreateDTO dto) {
        return ensureSettlement(dto).getRecordId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceRecordResolutionVO ensureSettlement(FinanceSettlementCreateDTO dto) {
        List<DistFinanceLedger> locked = loadLedgersForUpdate(dto.getLedgerIds());
        Set<Long> requested = normalizedIds(dto.getLedgerIds());
        DistFinanceSettlement existing = findReusableSettlement(locked, requested);
        if (existing != null) {
            return resolution("existing", "settlement", existing.getId(), existing.getSettlementNo(),
                existing.getSettlementStatus(), requested);
        }
        if (locked.stream().anyMatch(item -> !STATUS_AVAILABLE.equals(item.getLedgerStatus()))) {
            throw new ServiceException("存在状态不允许操作的台账记录");
        }
        Long id = createSettlementInternal(dto, locked);
        DistFinanceSettlement created = settlementMapper.selectById(id);
        return resolution("created", "settlement", id, created == null ? null : created.getSettlementNo(),
            created == null ? "draft" : created.getSettlementStatus(), requested);
    }

    private Long createSettlementInternal(FinanceSettlementCreateDTO dto, List<DistFinanceLedger> locked) {
        return createSettlementInternal(dto, locked, SecurityUtils.getUsername());
    }

    private Long createSettlementInternal(FinanceSettlementCreateDTO dto, List<DistFinanceLedger> locked,
                                          String operator) {
        List<DistFinanceLedger> ledgers = locked;
        DistFinanceLedger first = ledgers.get(0);
        ensureSameBeneficiaryAndType(ledgers, first);
        if (!Set.of(TYPE_COMMISSION, TYPE_DELIVERY).contains(first.getLedgerType())) {
            throw new ServiceException("普通结算仅支持常规佣金或交付服务费");
        }
        // 创建草稿前即验证来源，避免取消订单的可用台账被再次编入一个后续无法付款的结算单。
        // 付款前仍会再次验证，以覆盖创建草稿到登记付款之间发生的退款、取消或冲正。
        if (ledgers.stream().anyMatch(ledger -> !isSourceEligible(ledger))) {
            throw new ServiceException("结算台账存在已失效来源，不能创建结算单");
        }
        assertCompleteDirectReferralPairs(ledgers);
        List<DistFinanceLedger> outstandingDebts = ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getBeneficiaryUserId, first.getBeneficiaryUserId())
                .eq(DistFinanceLedger::getLedgerType, first.getLedgerType())
                .eq(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                .lt(DistFinanceLedger::getAmountCents, 0));
        if (outstandingDebts.stream().anyMatch(item -> !dto.getLedgerIds().contains(item.getId()))) {
            throw new ServiceException("结算必须同时包含该受益人的全部债务追偿台账");
        }
        long amount = sumAmount(ledgers);
        if (amount <= 0) {
            throw new ServiceException("结算金额必须大于0");
        }
        DistFinanceSettlement settlement = new DistFinanceSettlement();
        settlement.setSettlementNo("FS" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        settlement.setBeneficiaryUserId(first.getBeneficiaryUserId());
        settlement.setBeneficiaryName(first.getBeneficiaryName());
        settlement.setLedgerType(first.getLedgerType());
        settlement.setTotalAmountCents(amount);
        settlement.setGrossAmountCents(amount);
        settlement.setComputedTaxCents(0L);
        settlement.setTaxAdjustmentCents(0L);
        settlement.setFinalTaxCents(0L);
        settlement.setNetAmountCents(amount);
        settlement.setLedgerCount(ledgers.size());
        settlement.setSettlementStatus("draft");
        settlement.setPeriodStart(dto.getPeriodStart());
        settlement.setPeriodEnd(dto.getPeriodEnd());
        settlement.setRemark(dto.getRemark());
        settlement.setCreateBy(operator);
        settlementMapper.insert(settlement);
        for (DistFinanceLedger ledger : ledgers) {
            // 普通财务结算只接受 available 台账；自动固定佣金此前已冻结为 pending，
            // 这里按加锁读取到的原状态占用，避免税额校验失败期间被 App 作为可提现余额展示。
            assignSettlement(ledger.getId(), settlement.getId(), STATUS_SETTLING, ledger.getLedgerStatus());
        }
        return settlement.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public FinanceRecordDetailVO getSettlementDetail(Long id) {
        DistFinanceSettlement settlement = requireSettlement(id);
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, id).orderByAsc(DistFinanceLedger::getId));
        FinanceRecordDetailVO detail = new FinanceRecordDetailVO();
        detail.setRecordType("settlement"); detail.setRecordId(id); detail.setRecordNo(settlement.getSettlementNo());
        detail.setStatus(settlement.getSettlementStatus());
        detail.setApplicantName(settlement.getBeneficiaryName());
        detail.setGrossAmountCents(settlement.getGrossAmountCents());
        detail.setTaxAmountCents(settlement.getFinalTaxCents());
        detail.setNetAmountCents(settlement.getNetAmountCents());
        detail.setSettlement(BeanUtils.copyTo(settlement, FinanceSettlementVO::new));
        detail.setLedgers(ledgers.stream().map(item -> BeanUtils.copyTo(item, FinanceLedgerVO::new)).toList());
        return detail;
    }

    @Override
    @Transactional(readOnly = true)
    public FinanceSettlementTaxReviewVO getSettlementTaxReview(Long id, FinanceSettlementTaxReviewQueryDTO query) {
        DistFinanceSettlement settlement = requireSettlement(id);
        List<DistFinanceLedger> ledgers = settlementLedgers(id);
        FinanceComplianceService.TaxResult reference = referenceTax(settlement, ledgers);
        Map<Long, DistFinanceSettlementTaxItem> saved = validateSettlementTaxItems(id, ledgers, settlementTaxItems(id));
        Map<Long, Long> suggestions = proportionalTax(ledgers, reference.computedTaxCents());
        FinanceSettlementTaxReviewQueryDTO safe = query == null ? new FinanceSettlementTaxReviewQueryDTO() : query;
        IPage<DistFinanceLedger> page = ledgerMapper.selectPage(
            new Page<>(PageUtils.normalizePageNum(safe.getPageNum()), PageUtils.normalizePageSize(safe.getPageSize(), 20, 200)),
            new LambdaQueryWrapper<DistFinanceLedger>().eq(DistFinanceLedger::getSettlementId, id)
                .and(q -> q.isNull(DistFinanceLedger::getSourceType).or().ne(DistFinanceLedger::getSourceType, "settlement_tax"))
                .orderByAsc(DistFinanceLedger::getId));
        IPage<FinanceSettlementTaxItemVO> itemPage = page.convert(ledger -> taxItemVO(ledger, saved.get(ledger.getId()),
            suggestions.getOrDefault(ledger.getId(), 0L)));
        TaxSummary summary = summarize(ledgers, saved, suggestions, reference.computedTaxCents());
        FinanceSettlementTaxReviewVO result = new FinanceSettlementTaxReviewVO();
        FinanceSettlementVO settlementVO = BeanUtils.copyTo(settlement, FinanceSettlementVO::new);
        settlementVO.setGrossAmountCents(summary.grossAmountCents());
        settlementVO.setComputedTaxCents(summary.computedTaxCents());
        settlementVO.setTaxAdjustmentCents(summary.finalTaxCents() - summary.computedTaxCents());
        settlementVO.setFinalTaxCents(summary.finalTaxCents());
        settlementVO.setNetAmountCents(summary.netAmountCents());
        result.setSettlement(settlementVO);
        result.setPage(itemPage);
        result.setGrossAmountCents(summary.grossAmountCents());
        result.setComputedTaxCents(summary.computedTaxCents());
        result.setFinalTaxCents(summary.finalTaxCents());
        result.setNetAmountCents(summary.netAmountCents());
        result.setManuallyAdjustedCount(summary.manuallyAdjustedCount());
        result.setUnadjustedCount(Math.max(0, ledgers.size() - summary.manuallyAdjustedCount()));
        result.setVersion(safeLong(settlement.getTaxReviewVersion()));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceSettlementTaxReviewVO saveSettlementTaxReview(Long id, FinanceSettlementTaxItemSaveDTO dto) {
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new ServiceException("至少提交一笔核税明细");
        }
        if (dto.getItems().size() > 200) {
            throw new ServiceException("单次最多保存200笔核税明细");
        }
        if (dto.getVersion() == null) {
            throw new ServiceException("核税版本不能为空，请刷新后重试");
        }
        DistFinanceSettlement settlement = requireSettlement(id);
        if (!"draft".equals(settlement.getSettlementStatus())) {
            throw new ServiceException("仅待复核结算单允许修改逐笔扣税");
        }
        long currentVersion = safeLong(settlement.getTaxReviewVersion());
        if (dto.getVersion() != currentVersion) {
            throw new ServiceException("核税数据已被其他人修改，请刷新后重试");
        }
        List<DistFinanceLedger> ledgers = settlementLedgers(id);
        Map<Long, DistFinanceLedger> ledgerMap = ledgers.stream().collect(Collectors.toMap(DistFinanceLedger::getId, Function.identity()));
        FinanceComplianceService.TaxResult reference = referenceTax(settlement, ledgers);
        Map<Long, Long> suggestions = proportionalTax(ledgers, reference.computedTaxCents());
        Map<Long, DistFinanceSettlementTaxItem> saved = validateSettlementTaxItems(id, ledgers, settlementTaxItems(id));
        Set<Long> requestLedgerIds = new HashSet<>();
        String reason = trimToNull(dto.getReason());
        for (FinanceSettlementTaxItemSaveDTO.Item request : dto.getItems()) {
            if (request == null || request.getLedgerId() == null) throw new ServiceException("核税明细台账不能为空");
            if (!requestLedgerIds.add(request.getLedgerId())) throw new ServiceException("核税明细不能重复提交");
            DistFinanceLedger ledger = ledgerMap.get(request.getLedgerId());
            if (ledger == null) throw new ServiceException("核税明细不属于当前结算单");
            long gross = safeLong(ledger.getAmountCents());
            if (request.getTaxAmountCents() == null) throw new ServiceException("逐笔扣税金额不能为空");
            long tax = request.getTaxAmountCents();
            long maxTax = Math.max(0L, gross);
            if (tax < 0L || tax > maxTax) throw new ServiceException("逐笔扣税必须在0至该笔税前金额之间");
            DistFinanceSettlementTaxItem old = saved.get(ledger.getId());
            long previous = old == null ? suggestions.getOrDefault(ledger.getId(), 0L) : safeLong(old.getTaxAmountCents());
            long snapshotGross = old == null ? gross : safeLong(old.getGrossAmountCents());
            DistFinanceSettlementTaxItem item = old == null ? new DistFinanceSettlementTaxItem() : old;
            item.setSettlementId(id);
            item.setLedgerId(ledger.getId());
            // 税前快照只在首次建立明细时落盘，后续调整不能改写审计基准。
            item.setGrossAmountCents(snapshotGross);
            item.setSuggestedTaxCents(suggestions.getOrDefault(ledger.getId(), 0L));
            item.setTaxAmountCents(tax);
            item.setNetAmountCents(snapshotGross - tax);
            item.setAdjustmentReason(reason);
            item.setAdjustedBy(SecurityUtils.getUsername());
            item.setAdjustedTime(java.time.LocalDateTime.now());
            item.setUpdateBy(SecurityUtils.getUsername());
            if (old == null) settlementTaxItemMapper.insert(item); else settlementTaxItemMapper.updateById(item);
            if (tax != previous) {
                DistFinanceSettlementTaxItemAudit audit = new DistFinanceSettlementTaxItemAudit();
                audit.setSettlementId(id); audit.setLedgerId(ledger.getId());
                audit.setPreviousTaxAmountCents(previous); audit.setAdjustedTaxAmountCents(tax);
                // 审计表的调整原因字段为非空；前端允许不填写原因时用空字符串落盘。
                audit.setAdjustmentReason(reason == null ? "" : reason); audit.setAdjustedBy(SecurityUtils.getUsername());
                audit.setAdjustedTime(java.time.LocalDateTime.now()); audit.setCreateBy(SecurityUtils.getUsername());
                settlementTaxItemAuditMapper.insert(audit);
            }
        }
        List<DistFinanceSettlementTaxItem> refreshedItems = settlementTaxItems(id);
        Map<Long, DistFinanceSettlementTaxItem> refreshed = validateSettlementTaxItems(id, ledgers, refreshedItems);
        TaxSummary summary = summarize(ledgers, refreshed, suggestions, reference.computedTaxCents());
        long nextVersion = currentVersion + 1L;
        LambdaUpdateWrapper<DistFinanceSettlement> update = new LambdaUpdateWrapper<DistFinanceSettlement>()
            .eq(DistFinanceSettlement::getId, id).eq(DistFinanceSettlement::getSettlementStatus, "draft")
            .eq(DistFinanceSettlement::getTaxReviewVersion, currentVersion)
            .set(DistFinanceSettlement::getGrossAmountCents, summary.grossAmountCents())
            .set(DistFinanceSettlement::getComputedTaxCents, summary.computedTaxCents())
            .set(DistFinanceSettlement::getTaxAdjustmentCents, summary.finalTaxCents() - summary.computedTaxCents())
            .set(DistFinanceSettlement::getFinalTaxCents, summary.finalTaxCents())
            .set(DistFinanceSettlement::getNetAmountCents, summary.netAmountCents())
            .set(DistFinanceSettlement::getTaxReviewVersion, nextVersion)
            .set(DistFinanceSettlement::getUpdateBy, SecurityUtils.getUsername());
        if (settlementMapper.update(null, update) != 1) throw new ServiceException("核税数据已被其他人修改，请刷新后重试");
        FinanceSettlementTaxReviewQueryDTO pageQuery = new FinanceSettlementTaxReviewQueryDTO();
        pageQuery.setPageNum(1); pageQuery.setPageSize(20);
        return getSettlementTaxReview(id, pageQuery);
    }

    private List<DistFinanceLedger> settlementLedgers(Long id) {
        List<DistFinanceLedger> rows = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>().eq(DistFinanceLedger::getSettlementId, id)
            .and(q -> q.isNull(DistFinanceLedger::getSourceType).or().ne(DistFinanceLedger::getSourceType, "settlement_tax"))
            .orderByAsc(DistFinanceLedger::getId));
        return rows == null ? List.of() : rows;
    }

    private List<DistFinanceSettlementTaxItem> settlementTaxItems(Long id) {
        List<DistFinanceSettlementTaxItem> rows = settlementTaxItemMapper.selectList(new LambdaQueryWrapper<DistFinanceSettlementTaxItem>()
            .eq(DistFinanceSettlementTaxItem::getSettlementId, id));
        return rows == null ? List.of() : rows;
    }

    /** 保存和确认前都校验暂存明细，防止脏数据或历史迁移数据绕过逐笔金额边界。 */
    private Map<Long, DistFinanceSettlementTaxItem> validateSettlementTaxItems(Long settlementId,
                                                                                 List<DistFinanceLedger> ledgers,
                                                                                 List<DistFinanceSettlementTaxItem> rows) {
        Map<Long, DistFinanceLedger> ledgerMap = ledgers.stream()
            .collect(Collectors.toMap(DistFinanceLedger::getId, Function.identity()));
        Map<Long, DistFinanceSettlementTaxItem> result = new LinkedHashMap<>();
        for (DistFinanceSettlementTaxItem row : rows) {
            if (row == null || row.getLedgerId() == null || !Objects.equals(row.getSettlementId(), settlementId)) {
                throw new ServiceException("核税明细不属于当前结算单");
            }
            DistFinanceLedger ledger = ledgerMap.get(row.getLedgerId());
            if (ledger == null) throw new ServiceException("核税明细台账不属于当前结算单");
            long gross = safeLong(ledger.getAmountCents());
            long tax = safeLong(row.getTaxAmountCents());
            if (tax < 0L || tax > Math.max(0L, gross)) {
                throw new ServiceException("已保存逐笔扣税超出该笔税前金额");
            }
            if (result.put(row.getLedgerId(), row) != null) {
                throw new ServiceException("结算单存在重复核税明细");
            }
        }
        return result;
    }

    private FinanceComplianceService.TaxResult referenceTax(DistFinanceSettlement settlement, List<DistFinanceLedger> ledgers) {
        if (ledgers == null || ledgers.isEmpty()) {
            long computed = safeLong(settlement.getComputedTaxCents());
            long finalTax = safeLong(settlement.getFinalTaxCents());
            long gross = settlement.getGrossAmountCents() == null
                ? safeLong(settlement.getTotalAmountCents()) : settlement.getGrossAmountCents();
            return new FinanceComplianceService.TaxResult(computed, finalTax,
                settlement.getNetAmountCents() == null ? gross - finalTax : settlement.getNetAmountCents(),
                settlement.getTaxRuleSnapshotJson());
        }
        if (settlement.getComputedTaxCents() != null
            && (settlement.getComputedTaxCents() > 0
                || safeLong(settlement.getTaxReviewVersion()) > 0
                || !"draft".equals(settlement.getSettlementStatus()))) {
            return new FinanceComplianceService.TaxResult(settlement.getComputedTaxCents(), settlement.getComputedTaxCents(),
                safeLong(settlement.getGrossAmountCents()) - settlement.getComputedTaxCents(), settlement.getTaxRuleSnapshotJson());
        }
        return financeComplianceService.previewSettlementTax(settlement, ledgers);
    }

    private Map<Long, Long> proportionalTax(List<DistFinanceLedger> ledgers, long taxTotal) {
        Map<Long, Long> result = new LinkedHashMap<>();
        long positiveGross = ledgers.stream().mapToLong(item -> Math.max(0L, safeLong(item.getAmountCents()))).sum();
        long remaining = Math.max(0L, Math.min(taxTotal, positiveGross));
        if (positiveGross == 0L) { ledgers.forEach(item -> result.put(item.getId(), 0L)); return result; }
        List<DistFinanceLedger> positives = ledgers.stream().filter(item -> safeLong(item.getAmountCents()) > 0).toList();
        Map<Long, Long> remainders = new LinkedHashMap<>();
        long allocated = 0L;
        for (DistFinanceLedger item : positives) {
            long amount = safeLong(item.getAmountCents());
            long numerator = remaining * amount;
            long base = numerator / positiveGross;
            result.put(item.getId(), base); remainders.put(item.getId(), numerator % positiveGross); allocated += base;
        }
        long extras = remaining - allocated;
        positives.stream().sorted((a, b) -> { int c = Long.compare(remainders.get(b.getId()), remainders.get(a.getId())); return c != 0 ? c : Long.compare(a.getId(), b.getId()); })
            .limit(extras).forEach(item -> result.put(item.getId(), result.get(item.getId()) + 1L));
        ledgers.stream().filter(item -> !result.containsKey(item.getId())).forEach(item -> result.put(item.getId(), 0L));
        return result;
    }

    private FinanceSettlementTaxItemVO taxItemVO(DistFinanceLedger ledger, DistFinanceSettlementTaxItem saved, long suggestion) {
        FinanceSettlementTaxItemVO vo = new FinanceSettlementTaxItemVO();
        vo.setId(saved == null ? null : saved.getId()); vo.setSettlementId(ledger.getSettlementId()); vo.setLedgerId(ledger.getId());
        vo.setLedgerNo(ledger.getLedgerNo()); vo.setSourceNo(ledger.getSourceNo()); vo.setSourceType(ledger.getSourceType());
        DistReferralIncomeDetail income = "referral_income".equals(ledger.getSourceType()) && ledger.getSourceId() != null
            ? referralIncomeService.getById(ledger.getSourceId()) : null;
        vo.setSourceTypeLabel(sourceTypeLabel(ledger.getSourceType(), income == null ? null : income.getIncomeType()));
        vo.setSourceSummary(income == null ? ledger.getSourceNo() : referralIncomeSummary(income));
        vo.setBeneficiaryName(ledger.getBeneficiaryName()); vo.setGrossAmountCents(ledger.getAmountCents());
        if (saved != null && saved.getGrossAmountCents() != null) {
            vo.setGrossAmountCents(saved.getGrossAmountCents());
        }
        vo.setSuggestedTaxCents(saved == null ? suggestion : saved.getSuggestedTaxCents());
        vo.setTaxAmountCents(saved == null ? suggestion : saved.getTaxAmountCents());
        vo.setNetAmountCents(safeLong(vo.getGrossAmountCents()) - safeLong(vo.getTaxAmountCents()));
        vo.setManuallyAdjusted(saved != null); vo.setAdjustmentReason(saved == null ? null : saved.getAdjustmentReason());
        vo.setAdjustedBy(saved == null ? null : saved.getAdjustedBy()); vo.setAdjustedTime(saved == null ? null : saved.getAdjustedTime());
        vo.setLedgerStatus(ledger.getLedgerStatus()); vo.setOccurredTime(ledger.getOccurredTime());
        return vo;
    }

    private TaxSummary summarize(List<DistFinanceLedger> ledgers, Map<Long, DistFinanceSettlementTaxItem> saved,
                                 Map<Long, Long> suggestions, long computedTax) {
        long gross = ledgers.stream().mapToLong(item -> safeLong(item.getAmountCents())).sum();
        long tax = ledgers.stream().mapToLong(item -> { DistFinanceSettlementTaxItem row = saved.get(item.getId()); return row == null ? suggestions.getOrDefault(item.getId(), 0L) : safeLong(row.getTaxAmountCents()); }).sum();
        int adjusted = (int) saved.size();
        return new TaxSummary(gross, computedTax, Math.max(0L, tax), gross - Math.max(0L, tax), adjusted);
    }

    private record TaxSummary(long grossAmountCents, long computedTaxCents, long finalTaxCents, long netAmountCents, int manuallyAdjustedCount) { }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditSettlement(Long id, FinanceAuditDTO dto) {
        DistFinanceSettlement settlement = requireSettlement(id);
        String operator = SecurityUtils.getUsername();
        String action = dto.getAction().trim().toLowerCase();
        String expectedStatus = settlement.getSettlementStatus();
        String targetStatus;
        if ("confirm".equals(action) && "draft".equals(settlement.getSettlementStatus())) {
            /*
             * 佣金及来源台账属于结算流程产生的财务数据，不能由概览、对账或列表查询被动写入。
             * 确认结算单前统一同步，既使本次结算可选择到最新业务收入，也保证写入与状态流转处于同一事务中。
             */
            // 当前方法已经处于结算审核事务中，直接调用内部同步逻辑，避免依赖同类调用无法触发的 AOP 代理。
            syncSourceLedgers();
            targetStatus = "confirmed";
        } else if ("pay".equals(action) && "confirmed".equals(settlement.getSettlementStatus())) {
            assertSettlementSourcesEligible(id);
            targetStatus = "paid";
        } else if ("cancel".equals(action) && ("draft".equals(settlement.getSettlementStatus()) || "confirmed".equals(settlement.getSettlementStatus()))) {
            targetStatus = "cancelled";
        } else {
            throw new ServiceException("当前结算单不支持该操作");
        }
        if ("pay".equals(action)) {
            if (trimToNull(settlement.getConfirmedBy()) == null) {
                throw new ServiceException("结算单缺少核税确认人，不能登记付款");
            }
        }

        List<DistFinanceLedger> settlementLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, id)
            .and(q -> q.isNull(DistFinanceLedger::getSourceType).or().ne(DistFinanceLedger::getSourceType, "settlement_tax"))
            .orderByAsc(DistFinanceLedger::getId));
        FinanceComplianceService.TaxResult taxResult = null;
        long effectiveTaxAdjustment = dto.getTaxAdjustmentCents() == null ? 0L : dto.getTaxAdjustmentCents();
        String effectiveAdjustmentReason = trimToNull(dto.getTaxAdjustmentReason());
        if ("confirm".equals(action)) {
            // 新流程以逐笔明细合计为准；没有明细记录时保留旧客户端的结算单级参数兼容逻辑。
            if (settlementTaxItemMapper != null) {
                List<DistFinanceSettlementTaxItem> savedItems = settlementTaxItems(id);
                if (!savedItems.isEmpty()) {
                    FinanceComplianceService.TaxResult reference = referenceTax(settlement, settlementLedgers);
                    Map<Long, DistFinanceSettlementTaxItem> savedMap = validateSettlementTaxItems(id, settlementLedgers, savedItems);
                    TaxSummary summary = summarize(settlementLedgers, savedMap,
                        proportionalTax(settlementLedgers, reference.computedTaxCents()), reference.computedTaxCents());
                    effectiveTaxAdjustment = summary.finalTaxCents() - summary.computedTaxCents();
                    effectiveAdjustmentReason = savedItems.stream().map(DistFinanceSettlementTaxItem::getAdjustmentReason)
                        .map(this::trimToNull).filter(Objects::nonNull).findFirst().orElse(effectiveAdjustmentReason);
                }
            }
            if (effectiveTaxAdjustment != 0L) {
                financeSensitiveAccessPolicy.assertTaxAdjustmentAccess();
            }
            taxResult = financeComplianceService.calculateSettlementTax(settlement, settlementLedgers,
                effectiveTaxAdjustment, effectiveAdjustmentReason);
        }

        LambdaUpdateWrapper<DistFinanceSettlement> update = new LambdaUpdateWrapper<DistFinanceSettlement>()
            .eq(DistFinanceSettlement::getId, id)
            .eq(DistFinanceSettlement::getSettlementStatus, expectedStatus)
            .set(DistFinanceSettlement::getSettlementStatus, targetStatus)
            .set(DistFinanceSettlement::getRemark, dto.getRemark())
            .set(DistFinanceSettlement::getUpdateBy, operator);
        LocalDateTime operatedTime = LocalDateTime.now();
        if ("confirm".equals(action)) {
            update.set(DistFinanceSettlement::getConfirmedBy, operator)
                .set(DistFinanceSettlement::getConfirmedTime, operatedTime)
                .set(DistFinanceSettlement::getGrossAmountCents, settlement.getTotalAmountCents())
                .set(DistFinanceSettlement::getComputedTaxCents, taxResult.computedTaxCents())
                .set(DistFinanceSettlement::getTaxAdjustmentCents, effectiveTaxAdjustment)
                .set(DistFinanceSettlement::getFinalTaxCents, taxResult.finalTaxCents())
                .set(DistFinanceSettlement::getNetAmountCents, taxResult.netAmountCents())
                .set(DistFinanceSettlement::getTaxRuleSnapshotJson, taxResult.snapshotJson());
        } else if ("pay".equals(action)) {
            update.set(DistFinanceSettlement::getPaidBy, operator)
                .set(DistFinanceSettlement::getPaidTime, operatedTime);
        }
        /*
         * 审核请求可能并发到达。只有数据库中的状态仍等于本次读取到的旧状态时才允许迁移，
         * 否则后到请求会覆盖先到请求，并可能把已经释放的台账挂在“已确认”单据下。
         */
        if (settlementMapper.update(null, update) != 1) {
            throw new ServiceException("结算单状态已变化，请刷新后重试");
        }
        if ("confirm".equals(action)) {
            appendCommissionSettlementNotification(settlement,
                SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_CONFIRMED);
        } else if ("pay".equals(action)) {
            updateSettlementLedgers(id, STATUS_SETTLED);
            // 台账推进后再次复核来源，覆盖复核与状态迁移之间提交的退款、取消或冲正。
            // 失败抛异常会回滚结算单和台账状态，避免登记无效来源的付款。
            assertSettlementSourcesEligible(id);
            markSettlementReferralIncomesSettled(settlementLedgers);
            financeComplianceService.markSettlementPaid(settlement, settlementLedgers);
            collectCommissionRecovery(settlementLedgers);
            appendCommissionSettlementNotification(settlement,
                SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_PAID);
        } else if ("cancel".equals(action)) {
            releaseSettlementLedgers(id);
            financeComplianceService.cancelSettlementTax(id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWithdrawal(FinanceWithdrawalCreateDTO dto) {
        return ensureWithdrawal(dto).getRecordId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceRecordResolutionVO ensureWithdrawal(FinanceWithdrawalCreateDTO dto) {
        List<DistFinanceLedger> locked = loadLedgersForUpdate(dto.getLedgerIds());
        Set<Long> requested = normalizedIds(dto.getLedgerIds());
        String clientRequestId = trimToNull(dto.getClientRequestId());
        if (clientRequestId != null) {
            DistFinanceWithdrawal requestExisting = withdrawalMapper.selectByUserAndRequestForUpdate(
                dto.getApplicantUserId(), clientRequestId);
            if (requestExisting != null) {
                withdrawalConsistency.requireSame(requestExisting, dto.getApplicantUserId(), dto.getApplyAmountCents(),
                    dto.getPayoutChannel(), null, dto.getPayoutAccountId(), null);
                Set<Long> requestLinked = withdrawalLedgerIds(requestExisting.getId());
                Set<Long> extra = new HashSet<>(requestLinked);
                extra.removeAll(requested);
                boolean recoveryOffsetsOnly = extra.isEmpty() || ledgerMapper.selectBatchIds(extra).stream()
                    .allMatch(item -> "commission_recovery".equals(item.getSourceType()));
                if (requestLinked.containsAll(requested) && recoveryOffsetsOnly) {
                    return resolution("existing", "withdrawal", requestExisting.getId(), requestExisting.getWithdrawalNo(),
                        requestExisting.getAuditStatus(), requested);
                }
                requestExisting = requireSameWithdrawalRequest(requestExisting, dto);
                return resolution("existing", "withdrawal", requestExisting.getId(), requestExisting.getWithdrawalNo(),
                    requestExisting.getAuditStatus(), requested);
            }
        }
        DistFinanceWithdrawal existing = findReusableWithdrawal(dto.getApplicantUserId(), requested);
        if (existing != null) {
            existing = requireSameWithdrawalRequest(existing, dto);
            return resolution("existing", "withdrawal", existing.getId(), existing.getWithdrawalNo(),
                existing.getAuditStatus(), requested);
        }
        if (locked.stream().anyMatch(item -> !STATUS_SETTLED.equals(item.getLedgerStatus()))) {
            throw new ServiceException("提现只能选择已入账可提现台账");
        }
        if (locked.stream().anyMatch(item -> !dto.getApplicantUserId().equals(item.getBeneficiaryUserId()))) {
            throw new ServiceException("提现台账必须归属同一申请人");
        }
        String walletType = commissionWalletType(locked);
        if (walletType != null && commissionRecoveryService != null) {
            if ("mixed".equals(walletType)) {
                throw new ServiceException("个人推荐收益和普通层级佣金必须分开提现");
            }
            commissionRecoveryService.assertNoPendingRecovery(dto.getApplicantUserId(), walletType);
            commissionRecoveryService.collect(dto.getApplicantUserId(), walletType);
            commissionRecoveryService.assertNoOutstandingRecovery(dto.getApplicantUserId(), walletType);
            appendRecoveryOffsets(locked, dto.getApplicantUserId(), walletType);
        }
        long amount = sumAmount(locked);
        if (amount <= 0) throw new ServiceException("提现金额必须大于0");
        FinanceWithdrawalCreateDTO authoritative = copyWithdrawal(dto, amount);
        Long id = createWithdrawalInternal(authoritative, locked);
        DistFinanceWithdrawal created = withdrawalMapper.selectById(id);
        return resolution("created", "withdrawal", id, created == null ? null : created.getWithdrawalNo(),
            created == null ? "pending" : created.getAuditStatus(), requested);
    }

    private DistFinanceWithdrawal requireSameWithdrawalRequest(DistFinanceWithdrawal existing, FinanceWithdrawalCreateDTO dto) {
        var validated = withdrawalConsistency.requireSame(existing, dto.getApplicantUserId(), dto.getApplyAmountCents(),
            dto.getPayoutChannel(), null, dto.getPayoutAccountId(), null);
        // 比较原分配（含已释放明细），不能用当前余额或旧快照识别网络重试。
        withdrawalConsistency.requireLedgerSet(validated, dto.getLedgerIds());
        return validated;
    }

    private Long createWithdrawalInternal(FinanceWithdrawalCreateDTO dto, List<DistFinanceLedger> locked) {
        String clientRequestId = trimToNull(dto.getClientRequestId());
        if (clientRequestId != null) {
            DistFinanceWithdrawal existing = withdrawalMapper.selectByUserAndRequestForUpdate(
                dto.getApplicantUserId(), clientRequestId);
            if (existing != null) {
                requireSameWithdrawalRequest(existing, dto);
                return existing.getId();
            }
        }
        // 提现只能消费财务已经核税并入账的税后台账，pending/available 只能进入结算流程。
        List<DistFinanceLedger> ledgers = locked == null ? loadLedgers(dto.getLedgerIds(), STATUS_SETTLED) : locked;
        assertCompleteSettlementCreditsSelected(ledgers);
        Long withdrawThresholdCents = deliveryRuleConfigService.getConfig().getWithdrawThresholdCents();
        if (withdrawThresholdCents != null && dto.getApplyAmountCents() < withdrawThresholdCents) {
            throw new ServiceException("提现金额未达到当前提现门槛");
        }
        if (ledgers.stream().anyMatch(item -> !dto.getApplicantUserId().equals(item.getBeneficiaryUserId()))) {
            throw new ServiceException("提现台账必须归属同一申请人");
        }
        long calculatedAmount = sumAmount(ledgers);
        // 金额以锁定台账计算结果为准，前端金额仅作为兼容字段，不参与最终记账。
        dto.setApplyAmountCents(calculatedAmount);
        DistFinanceWithdrawal withdrawal = new DistFinanceWithdrawal();
        withdrawal.setWithdrawalNo("FW" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        withdrawal.setApplicantUserId(dto.getApplicantUserId());
        withdrawal.setApplicantName(ledgers.get(0).getBeneficiaryName());
        WithdrawalPayoutChannel payoutChannel = WithdrawalPayoutChannel.fromValue(dto.getPayoutChannel());
        withdrawal.setPayoutChannel(payoutChannel.getValue());
        withdrawal.setPayoutStatus(WithdrawalPayoutStatus.NOT_STARTED.getValue());
        if (payoutChannel == WithdrawalPayoutChannel.BANK_TRANSFER) {
            DistUserBankCard bankCard = distUserBankCardService.getCurrentBankCardEntity(dto.getApplicantUserId());
            if (bankCard == null || bankCard.getId() == null || StringUtils.isEmpty(trimToNull(bankCard.getBankName()))
                || StringUtils.isEmpty(trimToNull(bankCard.getCardHolder())) || StringUtils.isEmpty(trimToNull(bankCard.getBankCardCiphertext()))) {
                throw new ServiceException("申请人尚未绑定完整的提现银行卡");
            }
            withdrawal.setBankCardId(bankCard.getId()); withdrawal.setBankName(bankCard.getBankName());
            withdrawal.setBankCardCiphertext(bankCard.getBankCardCiphertext()); withdrawal.setCardHolder(bankCard.getCardHolder());
        } else if (moneyProperties != null && moneyProperties.isEnabled()) {
            // 新网关统一在申请插入后保存身份快照；此阶段只冻结，不发起资金操作。
        } else if (payoutChannel == WithdrawalPayoutChannel.WECHAT_TRANSFER) {
            validateWechatWithdrawalIdentity(dto.getApplicantUserId(), withdrawal);
        } else {
            throw new ServiceException("支付宝提现渠道尚未开放");
        }
        withdrawal.setApplyAmountCents(dto.getApplyAmountCents());
        withdrawal.setClientRequestId(clientRequestId);
        withdrawal.setAuditStatus("pending");
        withdrawal.setRemark(dto.getRemark());
        withdrawal.setCreateBy(resolveWithdrawalCreator(dto.getApplicantUserId()));
        try {
            withdrawalMapper.insert(withdrawal);
        } catch (DuplicateKeyException duplicate) {
            // 幂等键唯一约束竞争时用当前读返回已提交申请，避免 App 重试重复冻结同一结算组。
            DistFinanceWithdrawal existing = withdrawalMapper.selectByUserAndRequestForUpdate(
                dto.getApplicantUserId(), clientRequestId);
            if (existing != null) {
                requireSameWithdrawalRequest(existing, dto);
                return existing.getId();
            }
            throw duplicate;
        }
        if (payoutChannel != WithdrawalPayoutChannel.BANK_TRANSFER && moneyProperties != null && moneyProperties.isEnabled()) {
            var payout = payoutPreparation.prepare(withdrawal,
                payoutChannel == WithdrawalPayoutChannel.ALIPAY_TRANSFER
                    ? com.ruoyi.server.config.MoneyGatewayProperties.Provider.ALIPAY
                    : com.ruoyi.server.config.MoneyGatewayProperties.Provider.WECHAT, dto.getPayoutAccountId());
            withdrawal.setPayoutRequestId(payout.getRequestNo());
            if (withdrawalMapper.updateById(withdrawal) != 1) throw new ServiceException("提现出款请求号保存失败");
        }
        for (DistFinanceLedger ledger : ledgers) {
            assignWithdrawal(ledger.getId(), withdrawal.getId(), STATUS_WITHDRAWING);
            if (withdrawalItemMapper != null) {
                DistFinanceWithdrawalItem item = new DistFinanceWithdrawalItem();
                item.setWithdrawalId(withdrawal.getId());
                item.setLedgerId(ledger.getId());
                item.setAllocatedAmountCents(ledger.getAmountCents());
                item.setAllocationStatus("reserved");
                item.setCreateBy(withdrawal.getCreateBy());
                withdrawalItemMapper.insert(item);
            }
        }
        // 提现单与全部关联台账均已写入当前事务后才登记后台待办；通知服务会在事务提交后再落库，
        // 因此后续任一台账冻结失败时不会向财务部门留下无法处理的“幽灵”提现申请。
        appendWithdrawalBackendPublishEvent(withdrawal, "withdrawal:audit:" + withdrawal.getId(), Map.of(
            "withdrawalNo", withdrawal.getWithdrawalNo(),
            "applicantName", StringUtils.defaultString(withdrawal.getApplicantName(), "-"),
            "amount", BigDecimal.valueOf(withdrawal.getApplyAmountCents()).movePointLeft(2)
                .setScale(2, RoundingMode.HALF_UP).toPlainString()
        ));
        // 后台待办与申请人个人通知分开留痕：前者督促财务处理，后者只确认申请已成功提交。
        appendWithdrawalPersonalNotificationEvent(withdrawal,
            "withdrawal", withdrawal.getApplicantUserId(),
            "withdrawal-submitted:" + withdrawal.getId(),
            "提现申请已提交",
            "您的提现申请 " + withdrawal.getWithdrawalNo() + " 已提交，金额 "
                + BigDecimal.valueOf(withdrawal.getApplyAmountCents()).movePointLeft(2)
                    .setScale(2, RoundingMode.HALF_UP).toPlainString()
                + " 元，请等待财务审核。"
        );
        return withdrawal.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public FinanceRecordDetailVO getWithdrawalDetail(Long id) {
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
        if (withdrawal == null) throw new ServiceException("提现申请不存在");
        List<Long> itemIds = withdrawalItemMapper == null ? List.of() : withdrawalItemMapper.selectList(
            new LambdaQueryWrapper<DistFinanceWithdrawalItem>().eq(DistFinanceWithdrawalItem::getWithdrawalId, id)
                .ne(DistFinanceWithdrawalItem::getAllocationStatus, "released")).stream()
            .map(DistFinanceWithdrawalItem::getLedgerId).filter(Objects::nonNull).distinct().toList();
        List<DistFinanceLedger> ledgers = itemIds.isEmpty()
            ? ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>().eq(DistFinanceLedger::getWithdrawalId, id))
            : ledgerMapper.selectBatchIds(itemIds);
        FinanceRecordDetailVO detail = new FinanceRecordDetailVO();
        detail.setRecordType("withdrawal"); detail.setRecordId(id); detail.setRecordNo(withdrawal.getWithdrawalNo());
        detail.setStatus(withdrawal.getAuditStatus());
        detail.setApplicantName(withdrawal.getApplicantName());
        detail.setApplyAmountCents(withdrawal.getApplyAmountCents());
        detail.setPaymentVoucherNo(withdrawal.getPaymentVoucherNo());
        detail.setWithdrawal(withdrawalView(withdrawal, findOnlinePayout(id)));
        detail.setLedgers(ledgers.stream().map(item -> BeanUtils.copyTo(item, FinanceLedgerVO::new)).toList());
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditWithdrawal(Long id, FinanceAuditDTO dto) {
        requireWithdrawalAction(dto, "approve", "reject");
        if ("approve".equals(normalizeWithdrawalAction(dto))) assertWithdrawalRecoveryReady(id);
        // 审核仅改变资格与付款待办；实际出款由单独的财务权限入口发起。
        transitionWithdrawal(id, dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payWithdrawal(Long id, FinanceAuditDTO dto) {
        requireWithdrawalAction(dto, "pay", "cancel");
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
        if (withdrawal != null && WithdrawalPayoutChannel.ALIPAY_TRANSFER.getValue().equals(withdrawal.getPayoutChannel())) {
            throw new ServiceException("支付宝提现必须通过在线打款与渠道结果处理，不能人工登记付款");
        }
        if (withdrawal != null && WithdrawalPayoutChannel.WECHAT_TRANSFER.getValue().equals(withdrawal.getPayoutChannel())) {
            throw new ServiceException("微信提现必须以微信官方结果为准，不能人工登记付款");
        }
        transitionWithdrawal(id, dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startWechatTransfer(Long id) {
        // 旧微信权限不能授权新网关中的支付宝或微信出款，统一入口另有财务付款权限。
        if (findOnlinePayout(id) != null) throw new ServiceException("请使用在线打款入口处理该提现");
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        if (!"approved".equals(withdrawal.getAuditStatus())) throw new ServiceException("只有审核通过的提现申请可以发起微信转账");
        assertWithdrawalRecoveryReady(id);
        if (!WithdrawalPayoutStatus.NOT_STARTED.getValue().equals(WithdrawalPayoutStatus.fromValue(withdrawal.getPayoutStatus()).getValue())) return;
        WithdrawalTransferResult result = activeWechatTransferProvider().create(toWechatTransferRequest(withdrawal));
        String target = normalizeWechatPayoutStatus(result.getStatus());
        if (!WithdrawalPayoutStatus.WAITING_USER_CONFIRM.getValue().equals(target) && !WithdrawalPayoutStatus.PROCESSING.getValue().equals(target)) {
            throw new ServiceException("微信转账创建未返回可确认的状态");
        }
        withdrawalMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getId, id).eq(DistFinanceWithdrawal::getPayoutStatus, WithdrawalPayoutStatus.NOT_STARTED.getValue())
            .set(DistFinanceWithdrawal::getPayoutStatus, target).set(DistFinanceWithdrawal::getWechatOutBatchNo, result.getOutBatchNo())
            .set(DistFinanceWithdrawal::getWechatOutDetailNo, result.getOutDetailNo()).set(DistFinanceWithdrawal::getWechatTransferBillNo, result.getTransferBillNo())
            .set(DistFinanceWithdrawal::getWechatPackageInfo, result.getConfirmationInfo()).set(DistFinanceWithdrawal::getPayoutExpiresAt, result.getExpiresAt())
            .set(DistFinanceWithdrawal::getWechatFailureCode, null).set(DistFinanceWithdrawal::getWechatFailureReason, null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void queryWechatTransfer(Long id) {
        if (findOnlinePayout(id) != null) return; // 新出款只由事务外统一执行器查单，禁止进入旧 Mock Provider。
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        String current = WithdrawalPayoutStatus.fromValue(withdrawal.getPayoutStatus()).getValue();
        if (Set.of(WithdrawalPayoutStatus.SUCCESS.getValue(), WithdrawalPayoutStatus.CLOSED.getValue(), WithdrawalPayoutStatus.FAILED.getValue()).contains(current)) return;
        applyWechatProviderResult(withdrawal, activeWechatTransferProvider().query(toWechatTransferRequest(withdrawal)), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeWechatTransfer(Long id, String reason) {
        if (findOnlinePayout(id) != null) throw new ServiceException("请使用在线出款撤销入口处理该提现");
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        if (Set.of(WithdrawalPayoutStatus.SUCCESS.getValue(), WithdrawalPayoutStatus.CLOSED.getValue(),
            WithdrawalPayoutStatus.FAILED.getValue()).contains(StringUtils.defaultString(withdrawal.getPayoutStatus()))) return;
        if (WithdrawalPayoutStatus.NOT_STARTED == WithdrawalPayoutStatus.fromValue(withdrawal.getPayoutStatus())) {
            throw new ServiceException("尚未发起转账，不能调用渠道撤销");
        }
        applyWechatProviderResult(withdrawal, activeWechatTransferProvider().close(toWechatTransferRequest(withdrawal)),
            reason == null ? "已申请撤销微信转账" : reason);
    }

    @Override
    @Transactional(readOnly = true)
    public AppWithdrawalPayoutActionVO getWechatConfirmation(Long id, Long applicantUserId) {
        if (findOnlinePayout(id) != null) throw new ServiceException("请使用统一提现记录接口获取确认收款信息");
        DistFinanceWithdrawal withdrawal = requireApplicantWechatWithdrawal(id, applicantUserId);
        boolean canConfirm = WithdrawalPayoutStatus.WAITING_USER_CONFIRM.getValue().equals(withdrawal.getPayoutStatus())
            && wechatTransferProperties.isNativeAppConfirmationSupported() && activeWechatTransferProvider().isAvailable();
        return payoutAction(withdrawal, canConfirm ? withdrawal.getWechatPackageInfo() : null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppWithdrawalPayoutActionVO refreshWechatTransfer(Long id, Long applicantUserId) {
        if (findOnlinePayout(id) != null) throw new ServiceException("请使用统一提现记录接口刷新出款状态");
        requireApplicantWechatWithdrawal(id, applicantUserId);
        queryWechatTransfer(id);
        return payoutAction(requireApplicantWechatWithdrawal(id, applicantUserId), null);
    }

    private void validateWechatWithdrawalIdentity(Long userId, DistFinanceWithdrawal withdrawal) {
        if (!wechatTransferProperties.isEnabled() || !wechatTransferProperties.isNativeAppConfirmationSupported()
            || StringUtils.isEmpty(trimToNull(wechatTransferProperties.getAppId())) || !activeWechatTransferProvider().isAvailable()) {
            throw new ServiceException("微信提现暂不可用，请选择银行卡提现");
        }
        DistUser user = distUserService.getById(userId);
        if (user == null || StringUtils.isEmpty(trimToNull(user.getOpenid()))) throw new ServiceException("当前账号未完成微信身份绑定，不能申请微信提现");
        withdrawal.setWechatAppId(wechatTransferProperties.getAppId().trim());
        withdrawal.setWechatOpenid(user.getOpenid().trim());
        withdrawal.setPayoutRequestId("WTP" + IdUtils.fastSimpleUUID().substring(0, 24).toUpperCase());
    }

    private DistFinanceWithdrawal requireWechatWithdrawal(Long id) {
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
        if (withdrawal == null) throw new ServiceException("提现申请不存在");
        if (!WithdrawalPayoutChannel.WECHAT_TRANSFER.getValue().equals(withdrawal.getPayoutChannel())) throw new ServiceException("当前提现申请不是微信出款通道");
        return withdrawal;
    }

    private com.ruoyi.server.entity.domain.PayoutTransaction findOnlinePayout(Long withdrawalId) {
        return payoutMapper == null ? null : payoutMapper.selectOne(new LambdaQueryWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getWithdrawalId, withdrawalId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startOnlinePayout(Long withdrawalId) {
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectForPayoutUpdate(withdrawalId);
        var payout = requireOnlinePayoutLocked(withdrawal);
        if (!"approved".equals(withdrawal.getAuditStatus())) throw new ServiceException("只有审核通过的提现可以打款");
        if (!"NOT_STARTED".equals(payout.getStatus())) return; // 财务双击只保留原授权及请求号。
        if (moneyProperties == null || !moneyProperties.isEnabled()) throw new ServiceException("在线出款尚未开放");
        assertWithdrawalSourcesEligible(withdrawalId);
        assertOnlinePayoutEnvironment(payout);
        String operator = SecurityUtils.getUsername();
        if (operator == null || operator.isBlank()) throw new ServiceException("财务操作身份缺失");
        LocalDateTime now = LocalDateTime.now();
        if (payoutMapper.update(null, new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getId, payout.getId())
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, "NOT_STARTED")
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, "QUEUED")
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getAuthorizedBy, operator)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getAuthorizedAt, now)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getUpdateTime, now)) != 1) {
            throw new ServiceException("出款指令状态已变化，请刷新");
        }
        withdrawalMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawal>().eq(DistFinanceWithdrawal::getId, withdrawalId)
            .set(DistFinanceWithdrawal::getPayoutStatus, "queued").set(DistFinanceWithdrawal::getPaidBy, operator));
        // 出款流水的 QUEUED 本身是持久化执行指令；调度器只读取已经提交的行，不在审核事务里转账。
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordOnlinePayoutAttempt(Long payoutId, String leaseToken) {
        var observed = payoutMapper.selectById(payoutId);
        if (observed == null) throw new ServiceException("出款流水不存在");
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectForPayoutUpdate(observed.getWithdrawalId());
        var payout = requireOnlinePayoutLocked(withdrawal);
        LocalDateTime now = LocalDateTime.now();
        if (!Objects.equals(payout.getId(), payoutId) || leaseToken == null || leaseToken.isBlank()
            || !leaseToken.equals(payout.getChannelLeaseToken()) || payout.getChannelLeaseUntil() == null
            || !payout.getChannelLeaseUntil().isAfter(now) || payout.getAuthorizedAt() == null
            || payout.getAuthorizedBy() == null || payout.getAuthorizedBy().isBlank()
            || !"approved".equals(withdrawal.getAuditStatus()) || Boolean.TRUE.equals(payout.getCancelRequested())
            || payout.getAmountCents() == null || payout.getAmountCents() <= 0 || payout.getStatus() == null
            || !Set.of("QUEUED", "SUBMITTING", "PROCESSING", "WAITING_USER_CONFIRM", "UNKNOWN").contains(payout.getStatus())) {
            throw new ServiceException("出款授权、执行租约或申请状态已变化");
        }
        // 财务授权与实际执行可能相隔很久，必须在尝试标记提交前重新核对资金和退款状态。
        assertWithdrawalSourcesEligible(withdrawal.getId());
        var sourcePaymentIds = assertOnlinePayoutEnvironment(payout);
        refundPayoutInterlock.reserve(payout, sourcePaymentIds);
        var update = new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getId, payoutId)
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getChannelLeaseToken, leaseToken)
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, payout.getStatus())
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, "SUBMITTING")
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getUpdateTime, now);
        if (payout.getFirstAttemptAt() == null) update.isNull(com.ruoyi.server.entity.domain.PayoutTransaction::getFirstAttemptAt)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getFirstAttemptAt, now);
        if (payoutMapper.update(null, update) != 1) throw new ServiceException("出款尝试标记未保存，请查单后重试");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requestOnlinePayoutCancellation(Long withdrawalId) {
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectForPayoutUpdate(withdrawalId);
        var payout = requireOnlinePayoutLocked(withdrawal);
        if (Set.of("SUCCESS", "FAILED", "CLOSED").contains(payout.getStatus())) return;
        if (!"approved".equals(withdrawal.getAuditStatus())) throw new ServiceException("当前申请不能撤销出款");
        if (payout.getChannelLeaseUntil() != null && payout.getChannelLeaseUntil().isAfter(LocalDateTime.now())) {
            throw new ServiceException("出款正在执行，请先查单后重试撤销");
        }
        if (payout.getFirstAttemptAt() != null && !"WECHAT".equals(payout.getProvider())) {
            throw new ServiceException("支付宝已发起出款不能撤销，请查询最终结果");
        }
        String target = payout.getFirstAttemptAt() == null ? "CLOSED" : "CANCELING";
        if (payoutMapper.update(null, new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getId, payout.getId()).eq(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, payout.getStatus())
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getCancelRequested, true)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, target)) != 1) {
            throw new ServiceException("出款状态已变化，请查单后重试撤销");
        }
        // 外部撤销仅记录意图。最终关闭后统一走 settleOnlinePayout，受理时不解冻。
    }

    private com.ruoyi.server.entity.domain.PayoutTransaction requireOnlinePayoutLocked(DistFinanceWithdrawal withdrawal) {
        if (withdrawal == null) throw new ServiceException("提现申请不存在");
        var payout = payoutMapper.selectByWithdrawalForUpdate(withdrawal.getId());
        if (payout == null || !Objects.equals(payout.getApplicantUserId(), withdrawal.getApplicantUserId())
            || !Objects.equals(payout.getAmountCents(), withdrawal.getApplyAmountCents())) throw new ServiceException("提现出款流水缺失或不一致");
        return payout;
    }

    private List<Long> assertOnlinePayoutEnvironment(com.ruoyi.server.entity.domain.PayoutTransaction payout) {
        List<DistFinanceWithdrawalItem> items = withdrawalItemMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, payout.getWithdrawalId()).eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved"));
        if (items.isEmpty()) throw new ServiceException("在线出款缺少冻结分配明细");
        List<DistFinanceLedger> ledgers = ledgerMapper.selectBatchIds(items.stream().map(DistFinanceWithdrawalItem::getLedgerId).distinct().toList());
        boolean production = payout.getPaymentEnvironment() != null && payout.getPaymentEnvironment().endsWith("_prod");
        String expected = production ? "production" : "test";
        if (ledgers.size() != items.stream().map(DistFinanceWithdrawalItem::getLedgerId).distinct().count()
            || ledgers.stream().anyMatch(l -> !expected.equals(l.getMoneyEnvironment()))) {
            throw new ServiceException("提现资金来源环境未核实或与出款渠道不一致");
        }
        var paymentIds = new TreeSet<Long>();
        for (DistFinanceLedger ledger : ledgers) {
            var evidence = moneySourceEnvironment == null ? null : moneySourceEnvironment.evidenceForPayout(ledger.getSourceType(), ledger.getSourceId());
            if (evidence == null || !expected.equals(evidence.environment()) || evidence.paymentTransactionIds() == null
                || evidence.paymentTransactionIds().isEmpty() || evidence.paymentTransactionIds().stream().anyMatch(id -> id == null || id <= 0)) {
                throw new ServiceException("提现资金来源证据缺失或环境已变化，请核查");
            }
            paymentIds.addAll(evidence.paymentTransactionIds());
        }
        long allocated = items.stream().mapToLong(i -> i.getAllocatedAmountCents() == null ? 0L : i.getAllocatedAmountCents()).sum();
        if (allocated != payout.getAmountCents()) throw new ServiceException("冻结分配金额与出款金额不一致");
        return List.copyOf(paymentIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleOnlinePayout(Long payoutId) {
        var observed = payoutMapper.selectById(payoutId);
        if (observed == null) throw new ServiceException("出款流水不存在");
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectForPayoutUpdate(observed.getWithdrawalId());
        var payout = requireOnlinePayoutLocked(withdrawal);
        if (!Objects.equals(payout.getId(), payoutId)) throw new ServiceException("出款流水关联不一致");
        if (Boolean.TRUE.equals(payout.getBusinessSettled())) return;
        String state = payout.getStatus();
        boolean terminal = Set.of("SUCCESS", "FAILED", "CLOSED").contains(state);
        if (!terminal) {
            withdrawalMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawal>().eq(DistFinanceWithdrawal::getId, withdrawal.getId())
                .set(DistFinanceWithdrawal::getPayoutStatus, state.toLowerCase(Locale.ROOT))
                .set(DistFinanceWithdrawal::getWechatTransferBillNo, "WECHAT".equals(payout.getProvider()) ? payout.getChannelTransferNo() : null));
            if ("WAITING_USER_CONFIRM".equals(state)) appendWithdrawalPersonalNotificationEvent(withdrawal, "withdrawal",
                withdrawal.getApplicantUserId(), "payout-wait-confirm:" + payoutId, "提现待确认收款", "提现打款已发起，请在提现记录中确认微信收款。");
            return;
        }
        if (!"approved".equals(withdrawal.getAuditStatus())) throw new ServiceException("出款终态与申请审核状态冲突，请核查");
        List<DistFinanceWithdrawalItem> reservedItems = withdrawalItemMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawal.getId()).eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved").last("FOR UPDATE"));
        long reserved = reservedItems.stream().mapToLong(i -> i.getAllocatedAmountCents() == null ? 0L : i.getAllocatedAmountCents()).sum();
        if (reserved != payout.getAmountCents()) throw new ServiceException("出款终态缺少等额冻结分配，保留渠道事实待核查");
        // 旧 withdrawal_id 表示整条台账占用，必须与新分配等额，不能把部分出款核销成整条收益。
        Map<Long, Long> allocations = reservedItems.stream().collect(Collectors.toMap(DistFinanceWithdrawalItem::getLedgerId,
            item -> item.getAllocatedAmountCents() == null ? 0L : item.getAllocatedAmountCents(), Long::sum));
        List<DistFinanceLedger> legacyLinked = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawal.getId()).last("FOR UPDATE"));
        if (legacyLinked.stream().anyMatch(ledger -> !Set.of(STATUS_WITHDRAWING, STATUS_SETTLED).contains(String.valueOf(ledger.getLedgerStatus()))
            || !Objects.equals(ledger.getBeneficiaryUserId(), withdrawal.getApplicantUserId())
            || ledger.getAmountCents() == null || !Objects.equals(ledger.getAmountCents(), allocations.get(ledger.getId())))) {
            throw new ServiceException("整笔台账占用与提现分配不一致，保留冻结和渠道事实待复核");
        }
        String target = "SUCCESS".equals(state) ? "paid" : "cancelled";
        int handled;
        if ("SUCCESS".equals(state)) {
            if (payout.getChannelTransferNo() == null || payout.getChannelTransferNo().isBlank()) throw new ServiceException("成功出款缺少渠道凭证");
            handled = updateWithdrawalLedgers(withdrawal.getId(), STATUS_WITHDRAWN) + markWithdrawalItemsPaid(withdrawal.getId());
        } else handled = releaseWithdrawalLedgers(withdrawal.getId()) + releaseWithdrawalItems(withdrawal.getId());
        if (handled == 0) throw new ServiceException("提现冻结分配未处理，保留渠道事实重试");
        refundPayoutInterlock.settle(payout);
        if (withdrawalMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawal>().eq(DistFinanceWithdrawal::getId, withdrawal.getId())
            .eq(DistFinanceWithdrawal::getAuditStatus, "approved").set(DistFinanceWithdrawal::getAuditStatus, target)
            .set(DistFinanceWithdrawal::getPayoutStatus, state.toLowerCase(Locale.ROOT)).set(DistFinanceWithdrawal::getPaidBy, payout.getAuthorizedBy())
            .set(DistFinanceWithdrawal::getPaidTime, "SUCCESS".equals(state) ? LocalDateTime.now() : null)
            .set(DistFinanceWithdrawal::getPaymentVoucherNo, payout.getChannelTransferNo())
            .set(DistFinanceWithdrawal::getPaymentChannel, payout.getProvider().toLowerCase(Locale.ROOT))) != 1) throw new ServiceException("提现核销状态竞争，请重试");
        if (payoutMapper.update(null, new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getId, payoutId).eq(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, state)
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getBusinessSettled, false)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getBusinessSettled, true)) != 1) throw new ServiceException("出款核销状态竞争，请重试");
        FinanceAuditDTO notification = new FinanceAuditDTO(); notification.setPaymentVoucherNo(payout.getChannelTransferNo());
        notification.setPaymentChannel("WECHAT".equals(payout.getProvider()) ? "wechat_pay" : "alipay");
        String remark = "SUCCESS".equals(state) ? null : "渠道确认出款失败或已关闭";
        publishWithdrawalResultNotification(withdrawal, target, remark, notification);
        syncWithdrawalBusinessNotification(withdrawal, target, remark);
    }

    private DistFinanceWithdrawal requireApplicantWechatWithdrawal(Long id, Long applicantUserId) {
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        if (applicantUserId == null || !applicantUserId.equals(withdrawal.getApplicantUserId())) throw new ServiceException("无权访问该提现申请");
        return withdrawal;
    }

    private WechatMerchantTransferProvider activeWechatTransferProvider() {
        return wechatTransferProviders.stream().filter(WechatMerchantTransferProvider::isAvailable).findFirst()
            .orElseThrow(() -> new ServiceException("微信提现暂不可用，请选择银行卡提现"));
    }

    private WithdrawalTransferRequest toWechatTransferRequest(DistFinanceWithdrawal withdrawal) {
        return WithdrawalTransferRequest.builder().withdrawalId(withdrawal.getId()).withdrawalNo(withdrawal.getWithdrawalNo())
            .requestId(withdrawal.getPayoutRequestId()).appId(withdrawal.getWechatAppId()).openid(withdrawal.getWechatOpenid())
            .amountCents(withdrawal.getApplyAmountCents()).userName(withdrawal.getApplicantName()).build();
    }

    private String normalizeWechatPayoutStatus(String status) {
        String normalized = WithdrawalPayoutStatus.fromValue(status).getValue();
        if (WithdrawalPayoutStatus.NOT_STARTED.getValue().equals(normalized)) throw new ServiceException("微信转账状态不合法");
        return normalized;
    }

    private void applyWechatProviderResult(DistFinanceWithdrawal withdrawal, WithdrawalTransferResult result, String closeReason) {
        String current = WithdrawalPayoutStatus.fromValue(withdrawal.getPayoutStatus()).getValue();
        // 撤销接口成功可能仅代表受理；只能依据渠道终态核销或解冻，不能以操作原因替代结果。
        String target = normalizeWechatPayoutStatus(result.getStatus());
        if (WithdrawalPayoutStatus.SUCCESS.getValue().equals(current) && !WithdrawalPayoutStatus.SUCCESS.getValue().equals(target)) return;
        int changed = withdrawalMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getId, withdrawal.getId()).eq(DistFinanceWithdrawal::getPayoutStatus, current)
            .set(DistFinanceWithdrawal::getPayoutStatus, target).set(DistFinanceWithdrawal::getWechatLastQueryTime, LocalDateTime.now())
            .set(DistFinanceWithdrawal::getWechatFailureCode, result.getFailureCode())
            .set(DistFinanceWithdrawal::getWechatFailureReason, closeReason == null ? result.getFailureReason() : closeReason));
        if (changed != 1) return;
        if (WithdrawalPayoutStatus.SUCCESS.getValue().equals(target)) {
            int withdrawn = updateWithdrawalLedgers(withdrawal.getId(), STATUS_WITHDRAWN);
            int paid = markWithdrawalItemsPaid(withdrawal.getId());
            if (withdrawn + paid == 0) throw new ServiceException("微信提现未找到可核销的台账分配");
        } else if (WithdrawalPayoutStatus.FAILED.getValue().equals(target) || WithdrawalPayoutStatus.CLOSED.getValue().equals(target)) {
            releaseWithdrawalLedgers(withdrawal.getId()); releaseWithdrawalItems(withdrawal.getId());
        }
    }

    private AppWithdrawalPayoutActionVO payoutAction(DistFinanceWithdrawal withdrawal, String confirmationInfo) {
        String status = WithdrawalPayoutStatus.fromValue(withdrawal.getPayoutStatus()).getValue();
        String nextAction = WithdrawalPayoutStatus.WAITING_USER_CONFIRM.getValue().equals(status) ? "confirm_wechat_receipt"
            : (WithdrawalPayoutStatus.PROCESSING.getValue().equals(status) ? "refresh_payout_status" : "none");
        return AppWithdrawalPayoutActionVO.builder().withdrawalId(withdrawal.getId()).withdrawalNo(withdrawal.getWithdrawalNo())
            .payoutChannel(withdrawal.getPayoutChannel()).payoutStatus(status).nextAction(nextAction).payoutExpiresAt(withdrawal.getPayoutExpiresAt())
            .wechatTransferBillNo(withdrawal.getWechatTransferBillNo()).failureReason(withdrawal.getWechatFailureReason())
            .confirmationInfo(confirmationInfo).build();
    }

    /**
     * 提现状态迁移由审核和付款两个入口共用，但动作白名单由各自的公开方法先行校验。
     * 这里仍保留状态 CAS，防止审核或付款请求并发到达时覆盖已落库的结论。
     */
    private void transitionWithdrawal(Long id, FinanceAuditDTO dto) {
        // 与授权/核销使用相同的锁顺序，拒绝申请与出款授权不能同时生效。
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectForPayoutUpdate(id);
        if (withdrawal == null) {
            throw new ServiceException("提现申请不存在");
        }
        String operator = SecurityUtils.getUsername();
        String action = normalizeWithdrawalAction(dto);
        String expectedStatus = withdrawal.getAuditStatus();
        String targetStatus;
        if ("approve".equals(action) && "pending".equals(withdrawal.getAuditStatus())) {
            targetStatus = "approved";
        } else if ("reject".equals(action) && "pending".equals(withdrawal.getAuditStatus())) {
            targetStatus = "rejected";
        } else if ("pay".equals(action) && "approved".equals(withdrawal.getAuditStatus())) {
            targetStatus = "paid";
        } else if ("cancel".equals(action) && "approved".equals(withdrawal.getAuditStatus())) {
            // 付款人拒绝付款或发现异常时，允许把已审核通过的提现单取消，释放台账回到 available。
            // 避免提现单永久卡在 approved，关联台账锁死在 WITHDRAWING 状态。
            targetStatus = "cancelled";
        } else {
            throw new ServiceException("当前提现申请不支持该操作");
        }
        String auditRemark = trimToNull(dto.getRemark());
        if ("reject".equals(action) && auditRemark == null) {
            throw new ServiceException("驳回原因不能为空");
        }
        if ("pay".equals(action)) {
            requirePaymentVoucher(dto);
            String auditOperator = trimToNull(withdrawal.getAuditBy());
            if (auditOperator == null) {
                throw new ServiceException("提现申请缺少审核人，不能登记付款");
            }
            // 退款可能发生在审核通过之后。资金实际出款前必须逐项复核申请锁定的来源，
            // 不能仅依赖提现单的 approved 状态。
            assertWithdrawalSourcesEligible(id);
            assertWithdrawalRecoveryReady(id);
        }
        LambdaUpdateWrapper<DistFinanceWithdrawal> update = new LambdaUpdateWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getId, id)
            .eq(DistFinanceWithdrawal::getAuditStatus, expectedStatus)
            .set(DistFinanceWithdrawal::getAuditStatus, targetStatus)
            .set(DistFinanceWithdrawal::getAuditRemark, auditRemark)
            .set(DistFinanceWithdrawal::getUpdateBy, operator);
        LocalDateTime operatedTime = LocalDateTime.now();
        if ("approve".equals(action) || "reject".equals(action)) {
            update.set(DistFinanceWithdrawal::getAuditBy, operator)
                .set(DistFinanceWithdrawal::getAuditTime, operatedTime);
        } else if ("pay".equals(action)) {
            update.set(DistFinanceWithdrawal::getPaidBy, operator)
                .set(DistFinanceWithdrawal::getPaidTime, operatedTime)
                .set(DistFinanceWithdrawal::getPaymentVoucherNo, dto.getPaymentVoucherNo().trim())
                .set(DistFinanceWithdrawal::getPaymentChannel, trimToNull(dto.getPaymentChannel()));
            update.set(DistFinanceWithdrawal::getPayoutStatus, WithdrawalPayoutStatus.SUCCESS.getValue());
        }
        /* 提现审核同样使用旧状态作为 CAS 条件，保证审核结论与后续台账动作来自同一次成功迁移。 */
        if (withdrawalMapper.update(null, update) != 1) {
            throw new ServiceException("提现申请状态已变化，请刷新后重试");
        }
        if ("reject".equals(action) || "cancel".equals(action)) {
            closeUnstartedPayoutForAudit(id);
            // 驳回（pending→rejected）和取消（approved→cancelled）都需要释放台账回到 settled，
            // 让业务员可以重新发起提现。
            Set<Long> releasedSourceIds = withdrawalLedgerIds(id);
            int releasedLedgers = releaseWithdrawalLedgers(id);
            int releasedItems = releaseWithdrawalItems(id);
            if (releasedLedgers + releasedItems == 0) {
                throw new ServiceException("提现未找到可释放的台账分配，操作已回滚");
            }
            if (commissionRecoveryService != null) {
                if (!releasedSourceIds.isEmpty()) collectCommissionRecovery(ledgerMapper.selectBatchIds(releasedSourceIds));
            }
        } else if ("pay".equals(action)) {
            int withdrawnLedgers = updateWithdrawalLedgers(id, STATUS_WITHDRAWN);
            int paidItems = markWithdrawalItemsPaid(id);
            if (withdrawnLedgers + paidItems == 0) {
                throw new ServiceException("提现未找到可付款的台账分配，操作已回滚");
            }
        }
        publishWithdrawalResultNotification(withdrawal, targetStatus, auditRemark, dto);
        syncWithdrawalBusinessNotification(withdrawal, targetStatus, auditRemark);
    }

    private void closeUnstartedPayoutForAudit(Long withdrawalId) {
        if (payoutMapper == null) return;
        var payout = payoutMapper.selectByWithdrawalForUpdate(withdrawalId);
        if (payout == null) return; // 银行卡和历史申请没有新网关流水。
        if (!"NOT_STARTED".equals(payout.getStatus()) || payout.getFirstAttemptAt() != null || payout.getAuthorizedAt() != null) {
            throw new ServiceException("在线出款已授权，请使用渠道撤销或查询入口");
        }
        // 审核拒绝和分配释放属于同一事务，这种本地关闭无需执行器再次核销。
        if (payoutMapper.update(null, new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.PayoutTransaction>()
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getId, payout.getId())
            .eq(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, "NOT_STARTED")
            .isNull(com.ruoyi.server.entity.domain.PayoutTransaction::getFirstAttemptAt)
            .isNull(com.ruoyi.server.entity.domain.PayoutTransaction::getAuthorizedAt)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getStatus, "CLOSED")
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getBusinessSettled, true)
            .set(com.ruoyi.server.entity.domain.PayoutTransaction::getUpdateTime, LocalDateTime.now())) != 1) {
            throw new ServiceException("出款指令已变化，拒绝操作已回滚");
        }
    }

    /**
     * 审核入口和付款入口分别限定可处理动作，即使 Service 被其他模块直接调用，
     * 也不能把审核权限等价为付款权限。
     */
    private void requireWithdrawalAction(FinanceAuditDTO dto, String... supportedActions) {
        String action = normalizeWithdrawalAction(dto);
        for (String supportedAction : supportedActions) {
            if (supportedAction.equals(action)) {
                return;
            }
        }
        throw new ServiceException("当前入口不支持该提现操作");
    }

    private String normalizeWithdrawalAction(FinanceAuditDTO dto) {
        if (dto == null || StringUtils.isEmpty(trimToNull(dto.getAction()))) {
            throw new ServiceException("提现操作不能为空");
        }
        return dto.getAction().trim().toLowerCase(Locale.ROOT);
    }

    private void syncWithdrawalBusinessNotification(DistFinanceWithdrawal withdrawal, String targetStatus, String remark) {
        if ("approved".equals(targetStatus)) {
            // 审核通过只完成审核阶段。付款待办必须作为新的业务事件投递给付款岗，不能沿用审核岗的收件记录。
            appendWithdrawalBackendProcessEvent(withdrawal,
                "withdrawal:audit:" + withdrawal.getId(), "completed", "审核通过，已转付款处理");
            // 旧版本使用 withdrawal:{id} 作为单一待办键；新旧事件并存期间同时关闭旧记录，
            // 防止已审核的存量提现在后台持续被统计为待处理。
            appendWithdrawalBackendProcessEvent(withdrawal,
                "withdrawal:" + withdrawal.getId(), "completed", "审核通过，已转付款处理");
            appendWithdrawalBackendPublishEvent(withdrawal, "withdrawal:payment:" + withdrawal.getId(), Map.of(
                    "withdrawalNo", StringUtils.defaultString(withdrawal.getWithdrawalNo(), "-"),
                    "applicantName", StringUtils.defaultString(withdrawal.getApplicantName(), "-"),
                    "amount", BigDecimal.valueOf(withdrawal.getApplyAmountCents() == null ? 0L : withdrawal.getApplyAmountCents())
                        .movePointLeft(2).setScale(2, RoundingMode.HALF_UP).toPlainString()
                ));
            return;
        }
        String processStatus;
        String processRemark;
        if ("approved".equals(targetStatus)) {
            processStatus = "processing";
            processRemark = "审核通过，待付款";
        } else if ("paid".equals(targetStatus)) {
            processStatus = "completed";
            processRemark = "付款已完成";
        } else {
            processStatus = "closed";
            processRemark = "rejected".equals(targetStatus) ? "审核已驳回" : "付款已取消";
        }
        if (StringUtils.isNotEmpty(remark)) {
            processRemark = processRemark + "：" + remark;
        }
        String taskPhase = "rejected".equals(targetStatus) ? "audit" : "payment";
        appendWithdrawalBackendProcessEvent(withdrawal, "withdrawal:" + taskPhase + ":" + withdrawal.getId(),
            processStatus, processRemark);
        // 兼容阶段拆分上线前的单一提现待办键；对不存在的旧事件是幂等空操作。
        appendWithdrawalBackendProcessEvent(withdrawal, "withdrawal:" + withdrawal.getId(),
            processStatus, processRemark);
    }

    private void appendWithdrawalBackendPublishEvent(DistFinanceWithdrawal withdrawal, String outId,
                                                     Map<String, String> templateParams) {
        businessOutboxService.append("finance_withdrawal", withdrawal.getId(),
            DistMessageNotifyService.EVENT_BACKEND_SCENE_PUBLISH,
            "withdrawal-backend-publish:" + outId,
            Map.of("sceneCode", "withdrawal", "outId", outId, "templateParams", templateParams));
    }

    private void appendWithdrawalBackendProcessEvent(DistFinanceWithdrawal withdrawal, String outId,
                                                     String processStatus, String remark) {
        businessOutboxService.append("finance_withdrawal", withdrawal.getId(),
            DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS,
            "withdrawal-backend-process:" + outId + ":" + processStatus,
            Map.of("sceneCode", "withdrawal", "outId", outId,
                "processStatus", processStatus, "remark", remark == null ? "" : remark));
    }

    private void appendWithdrawalPersonalNotificationEvent(DistFinanceWithdrawal withdrawal, String sceneCode,
                                                            Long receiverUserId, String outId, String title,
                                                            String content) {
        // Personal inbox delivery is a separate side effect and must not block the finance backend
        // workflow when an App channel is unavailable or reaches dead-letter.
        businessOutboxService.append("finance_withdrawal_personal", withdrawal.getId(),
            DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH,
            "withdrawal-personal:" + outId,
            Map.of("sceneCode", sceneCode, "receiverUserId", receiverUserId,
                "outId", outId, "title", title == null ? "" : title,
                "content", content == null ? "" : content,
                // 只携带原申请主键；App 再读取本人申请，不能从消息正文或渠道状态推断到账。
                "businessTargetType", Set.of("alipay_transfer", "wechat_transfer").contains(String.valueOf(withdrawal.getPayoutChannel())) ? "ONLINE_WITHDRAWAL" : "WITHDRAWAL",
                "businessOrderId", withdrawal.getId()));
    }

    /**
     * 提现申请每次成功状态迁移都告知原申请人，并使用“提现单 + 目标状态”作为稳定业务键。
     *
     * <p>审核通过只表示进入付款环节，不能写成“已到账”；只有 paid 状态才表示财务已经完成付款登记。
     * 驳回和取消优先展示财务填写的原因，缺少原因时使用明确兜底文案。通知服务会等当前事务提交后再落库，
     * 因此状态更新或关联台账处理回滚时不会产生与真实状态不一致的个人消息。</p>
     */
    private void publishWithdrawalResultNotification(DistFinanceWithdrawal withdrawal, String targetStatus,
                                                     String auditRemark, FinanceAuditDTO dto) {
        if (withdrawal.getApplicantUserId() == null) {
            return;
        }
        String withdrawalNo = StringUtils.defaultString(withdrawal.getWithdrawalNo(), "-");
        String amount = BigDecimal.valueOf(withdrawal.getApplyAmountCents() == null ? 0L : withdrawal.getApplyAmountCents())
            .movePointLeft(2).setScale(2, RoundingMode.HALF_UP).toPlainString();
        String title;
        String content;
        if ("approved".equals(targetStatus)) {
            title = "提现审核已通过";
            content = "您的提现申请 " + withdrawalNo + " 已审核通过，金额 " + amount + " 元，财务将继续办理付款。";
        } else if ("rejected".equals(targetStatus)) {
            title = "提现申请已驳回";
            content = "您的提现申请 " + withdrawalNo + " 已被驳回，金额 " + amount + " 元。原因："
                + StringUtils.defaultIfEmpty(auditRemark, "请查看提现记录或联系财务人员") + "。";
        } else if ("paid".equals(targetStatus)) {
            title = "提现已完成付款";
            String paymentChannel = withdrawalPaymentChannelLabel(trimToNull(dto.getPaymentChannel()));
            content = "您的提现申请 " + withdrawalNo + " 已完成付款，金额 " + amount + " 元，付款渠道："
                + paymentChannel + "，付款凭证号：" + dto.getPaymentVoucherNo().trim() + "，请注意查收。";
        } else if ("cancelled".equals(targetStatus)) {
            title = "提现付款已取消";
            content = "您的提现申请 " + withdrawalNo + " 已取消付款，金额 " + amount + " 元。原因："
                + StringUtils.defaultIfEmpty(auditRemark, "请查看提现记录或联系财务人员") + "。";
        } else {
            return;
        }
        appendWithdrawalPersonalNotificationEvent(withdrawal,
            "withdrawal", withdrawal.getApplicantUserId(),
            "withdrawal-result:" + withdrawal.getId() + ":" + targetStatus, title, content);
    }

    /** 通知文案使用用户可读名称；未知的自定义渠道保持财务人员录入的原值。 */
    private String withdrawalPaymentChannelLabel(String paymentChannel) {
        if (paymentChannel == null) {
            return "线下转账";
        }
        return switch (paymentChannel) {
            case "bank_transfer" -> "银行转账";
            case "wechat_pay" -> "微信支付";
            case "alipay" -> "支付宝";
            case "other" -> "其他";
            default -> paymentChannel;
        };
    }

    /**
     * 结算状态与通知事件在同一事务中写入 Outbox。通知渠道故障或进程重启时，状态成功不会造成通知永久丢失。
     */
    private void appendCommissionSettlementNotification(DistFinanceSettlement settlement, String eventType) {
        businessOutboxService.append(
            "finance_settlement",
            settlement.getId(),
            eventType,
            eventType + ":" + settlement.getId() + ":" + settlement.getBeneficiaryUserId(),
            Map.of(
                "settlementId", settlement.getId(),
                "beneficiaryUserId", settlement.getBeneficiaryUserId(),
                "settlementNo", StringUtils.isEmpty(settlement.getSettlementNo()) ? "-" : settlement.getSettlementNo(),
                "amountCents", settlement.getTotalAmountCents() == null ? 0L : settlement.getTotalAmountCents()
            )
        );
    }

    /** 交付事件与历史补偿共用此入口，只有已释放的固定直推台账才进入自动核税流程。 */
    private void enqueueDirectCommissionAutoSettlementForOrder(Long orderId) {
        if (orderId == null) return;
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
        if (snapshot == null || !"fixed".equals(snapshot.getCommissionMode())) return;
        List<DistIncomeAllocation> allocations = financeComplianceService.listOrderFixedAllocations(orderId);
        for (DistIncomeAllocation allocation : allocations) {
            enqueueDirectCommissionAutoSettlement(allocation);
        }
    }

    /** 兼容交付事件已消费、但佣金仍处于旧版 pending/eligible 状态的历史订单。 */
    private void enqueueDirectCommissionAutoSettlementForCandidates(int limit) {
        for (DistIncomeAllocation allocation : financeComplianceService.listDirectCommissionSettlementCandidates(limit)) {
            enqueueDirectCommissionAutoSettlement(allocation);
        }
    }

    private void enqueueDirectCommissionAutoSettlement(DistIncomeAllocation allocation) {
        if (allocation == null || allocation.getId() == null || allocation.getOrderId() == null
            || allocation.getLedgerId() == null
            || !("store_direct".equals(allocation.getBenefitType())
                || "salesman_direct".equals(allocation.getBenefitType()))
            || !"eligible".equals(allocation.getAllocationStatus())) {
            return;
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find(
            "car_order_commission", allocation.getOrderId());
        if (snapshot == null || !"fixed".equals(snapshot.getCommissionMode())) return;
        DistFinanceLedger ledger = ledgerMapper.selectById(allocation.getLedgerId());
        if (ledger == null || ledger.getSettlementId() != null || ledger.getWithdrawalId() != null) {
            return;
        }
        if (STATUS_AVAILABLE.equals(ledger.getLedgerStatus())) {
            // 固定佣金必须先离开可提现状态，再排队核税。条件更新同时防止财务结算或提现并发抢占同一台账。
            int frozen = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getId, ledger.getId())
                .eq(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                .isNull(DistFinanceLedger::getSettlementId)
                .isNull(DistFinanceLedger::getWithdrawalId)
                .set(DistFinanceLedger::getLedgerStatus, STATUS_PENDING)
                .set(DistFinanceLedger::getAvailableTime, null)
                .set(DistFinanceLedger::getUpdateBy, AUTO_COMMISSION_SETTLEMENT_OPERATOR));
            if (frozen != 1) return;
            ledger.setLedgerStatus(STATUS_PENDING);
            ledger.setAvailableTime(null);
        } else if (!STATUS_PENDING.equals(ledger.getLedgerStatus())) {
            return;
        }
        businessOutboxService.append("finance_ledger", ledger.getId(),
            BusinessEventTypes.DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED,
            "DIRECT-COMMISSION-AUTO-SETTLE:" + ledger.getId() + ":v1",
            Map.of("orderId", allocation.getOrderId(), "allocationId", allocation.getId(),
                "ledgerId", ledger.getId()));
    }

    /** 单笔自动核税使用正常结算单和税款台账；paid 只表示已进入可提现余额。 */
    private void autoSettleDirectCommission(Long ledgerId, Long allocationId, Long orderId) {
        if (ledgerId == null || ledgerId <= 0 || allocationId == null || allocationId <= 0
            || orderId == null || orderId <= 0) {
            throw new ServiceException("固定佣金自动结算事件缺少订单、归属或台账编号");
        }
        List<DistFinanceLedger> lockedLedgers = loadLedgersForUpdate(List.of(ledgerId));
        DistFinanceLedger ledger = lockedLedgers.get(0);
        if (STATUS_SETTLED.equals(ledger.getLedgerStatus())) return;
        if (!(STATUS_PENDING.equals(ledger.getLedgerStatus()) || STATUS_AVAILABLE.equals(ledger.getLedgerStatus()))
            || ledger.getSettlementId() != null || ledger.getWithdrawalId() != null) {
            // 已被财务手工结算、撤销或提现流程占用时，不覆盖既有资金状态。
            return;
        }
        if (!"income_allocation".equals(ledger.getSourceType())
            || !Objects.equals(ledger.getSourceId(), allocationId)
            || !TYPE_COMMISSION.equals(ledger.getLedgerType())) {
            throw new ServiceException("自动结算事件与固定佣金台账来源不匹配");
        }
        DistIncomeAllocation allocation = financeComplianceService.listOrderFixedAllocations(orderId).stream()
            .filter(item -> Objects.equals(item.getId(), allocationId))
            .findFirst().orElse(null);
        if (allocation == null || !Objects.equals(allocation.getLedgerId(), ledgerId)
            || !Objects.equals(allocation.getBeneficiaryUserId(), ledger.getBeneficiaryUserId())
            || !("store_direct".equals(allocation.getBenefitType())
                || "salesman_direct".equals(allocation.getBenefitType()))
            || !"eligible".equals(allocation.getAllocationStatus())) {
            throw new ServiceException("自动结算来源不是已生效的门店/业务员固定直推佣金");
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
        if (snapshot == null || !"fixed".equals(snapshot.getCommissionMode())
            || !financeComplianceService.isAllocationSourceEligible(allocationId)) {
            throw new ServiceException("固定佣金来源订单尚未满足交付结算条件");
        }

        cancelOpenDuplicateReferralRewards(orderId, ledger.getBeneficiaryUserId());
        if (commissionRecoveryService != null) {
            commissionRecoveryService.assertNoPendingRecovery(
                ledger.getBeneficiaryUserId(), CommissionRecoveryService.WALLET_HIERARCHY);
            commissionRecoveryService.assertNoOutstandingRecovery(
                ledger.getBeneficiaryUserId(), CommissionRecoveryService.WALLET_HIERARCHY);
        }
        FinanceSettlementCreateDTO create = new FinanceSettlementCreateDTO();
        create.setLedgerIds(List.of(ledgerId));
        LocalDate today = LocalDate.now();
        create.setPeriodStart(today.withDayOfMonth(1));
        create.setPeriodEnd(today);
        create.setRemark("车辆交付后按订单冻结的固定佣金自动核税入账");
        Long settlementId = createSettlementInternal(create, lockedLedgers, AUTO_COMMISSION_SETTLEMENT_OPERATOR);
        DistFinanceSettlement settlement = settlementMapper.selectById(settlementId);
        if (settlement == null) throw new ServiceException("固定佣金自动结算单创建失败");
        List<DistFinanceLedger> settlementLedgers = settlementLedgers(settlementId);
        FinanceComplianceService.TaxResult tax = financeComplianceService.calculateSettlementTax(
            settlement, settlementLedgers, 0L, null, AUTO_COMMISSION_SETTLEMENT_OPERATOR);
        LocalDateTime settledTime = LocalDateTime.now();
        settlement.setGrossAmountCents(settlement.getTotalAmountCents());
        settlement.setComputedTaxCents(tax.computedTaxCents());
        settlement.setTaxAdjustmentCents(0L);
        settlement.setFinalTaxCents(tax.finalTaxCents());
        settlement.setNetAmountCents(tax.netAmountCents());
        settlement.setTaxRuleSnapshotJson(tax.snapshotJson());
        int updated = settlementMapper.update(null, new LambdaUpdateWrapper<DistFinanceSettlement>()
            .eq(DistFinanceSettlement::getId, settlementId)
            .eq(DistFinanceSettlement::getSettlementStatus, "draft")
            .set(DistFinanceSettlement::getSettlementStatus, "paid")
            .set(DistFinanceSettlement::getGrossAmountCents, settlement.getGrossAmountCents())
            .set(DistFinanceSettlement::getComputedTaxCents, settlement.getComputedTaxCents())
            .set(DistFinanceSettlement::getTaxAdjustmentCents, 0L)
            .set(DistFinanceSettlement::getFinalTaxCents, settlement.getFinalTaxCents())
            .set(DistFinanceSettlement::getNetAmountCents, settlement.getNetAmountCents())
            .set(DistFinanceSettlement::getTaxRuleSnapshotJson, settlement.getTaxRuleSnapshotJson())
            .set(DistFinanceSettlement::getConfirmedBy, AUTO_COMMISSION_SETTLEMENT_OPERATOR)
            .set(DistFinanceSettlement::getConfirmedTime, settledTime)
            .set(DistFinanceSettlement::getPaidBy, AUTO_COMMISSION_SETTLEMENT_OPERATOR)
            .set(DistFinanceSettlement::getPaidTime, settledTime)
            .set(DistFinanceSettlement::getPaymentChannel, "internal_wallet_credit")
            .set(DistFinanceSettlement::getRemark, create.getRemark())
            .set(DistFinanceSettlement::getUpdateBy, AUTO_COMMISSION_SETTLEMENT_OPERATOR));
        if (updated != 1) throw new ServiceException("固定佣金自动结算单状态已变化");
        settlement.setSettlementStatus("paid");
        settlement.setConfirmedBy(AUTO_COMMISSION_SETTLEMENT_OPERATOR);
        settlement.setConfirmedTime(settledTime);
        settlement.setPaidBy(AUTO_COMMISSION_SETTLEMENT_OPERATOR);
        settlement.setPaidTime(settledTime);

        updateSettlementLedgers(settlementId, STATUS_SETTLED);
        assertSettlementSourcesEligible(settlementId);
        markSettlementReferralIncomesSettled(settlementLedgers);
        financeComplianceService.markSettlementPaid(settlement, settlementLedgers,
            AUTO_COMMISSION_SETTLEMENT_OPERATOR);
        collectCommissionRecovery(settlementLedgers);
        updateFixedReferralRecordSettlement(orderId, allocation, settledTime);
        log.info("门店/业务员固定佣金已自动核税入账，orderId={}, allocationId={}, ledgerId={}, settlementId={}, grossCents={}, netCents={}",
            orderId, allocationId, ledgerId, settlementId, settlement.getGrossAmountCents(), settlement.getNetAmountCents());
    }

    /** 未结算的旧两段推荐收益由固定佣金替代；已付款或已提现的历史收益阻止重复发放。 */
    private void cancelOpenDuplicateReferralRewards(Long orderId, Long beneficiaryUserId) {
        List<DistReferralIncomeDetail> incomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getOrderId, orderId)
                .eq(DistReferralIncomeDetail::getUserId, beneficiaryUserId)
                .eq(DistReferralIncomeDetail::getBusinessType, "referral")
                .in(DistReferralIncomeDetail::getIncomeType, "car_order_bonus", "car_delivery_bonus")
                .in(DistReferralIncomeDetail::getIncomeStatus, "pending", "available", "settled")
                .last("FOR UPDATE"));
        for (DistReferralIncomeDetail income : incomes) {
            DistFinanceLedger referralLedger = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSourceType, "referral_income")
                .eq(DistFinanceLedger::getSourceId, income.getId())
                .last("FOR UPDATE"));
            if ("settled".equals(income.getIncomeStatus()) || (referralLedger != null
                && (STATUS_SETTLING.equals(referralLedger.getLedgerStatus())
                    || STATUS_SETTLED.equals(referralLedger.getLedgerStatus())
                    || STATUS_WITHDRAWING.equals(referralLedger.getLedgerStatus())
                    || STATUS_WITHDRAWN.equals(referralLedger.getLedgerStatus())
                    || referralLedger.getSettlementId() != null || referralLedger.getWithdrawalId() != null))) {
                throw new ServiceException("该订单已有已结算或提现中的推荐奖励，固定佣金需人工核查后再入账");
            }
            if (referralLedger != null && !"reversed".equals(referralLedger.getLedgerStatus())) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, referralLedger.getId())
                    .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE)
                    .isNull(DistFinanceLedger::getSettlementId)
                    .isNull(DistFinanceLedger::getWithdrawalId)
                    .set(DistFinanceLedger::getLedgerStatus, "reversed")
                    .set(DistFinanceLedger::getReversalReason, "门店/业务员固定佣金替代重复推荐奖励")
                    .set(DistFinanceLedger::getReversedBy, AUTO_COMMISSION_SETTLEMENT_OPERATOR)
                    .set(DistFinanceLedger::getReversedTime, LocalDateTime.now())
                    .set(DistFinanceLedger::getUpdateBy, AUTO_COMMISSION_SETTLEMENT_OPERATOR));
            }
            income.setIncomeStatus("reversed");
            income.setReversedTime(LocalDateTime.now());
            income.setUpdateBy(AUTO_COMMISSION_SETTLEMENT_OPERATOR);
            referralIncomeService.updateById(income);
        }
    }

    private void updateFixedReferralRecordSettlement(Long orderId, DistIncomeAllocation allocation,
                                                     LocalDateTime settledTime) {
        DistReferralRecord referral = referralRecordService.getOne(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getOrderId, orderId)
            .eq(DistReferralRecord::getReferrerId, allocation.getBeneficiaryUserId())
            .eq(DistReferralRecord::getReferralType, "car")
            .last("LIMIT 1"), false);
        if (referral == null) return;
        CarOrder order = carOrderService.getById(orderId);
        referral.setRewardMode("FIXED_COMMISSION");
        referral.setTotalBonusCents(allocation.getAdjustedAmountCents());
        referral.setOrderBonusCents(null);
        referral.setDeliveryBonusCents(null);
        referral.setStatus("completed");
        referral.setDeliveryTime(order == null ? settledTime : order.getDeliveredTime());
        referral.setSettleStatus(STATUS_SETTLED);
        referral.setBonusPaid(1);
        referral.setPaidAt(settledTime);
        referral.setUpdateBy(AUTO_COMMISSION_SETTLEMENT_OPERATOR);
        referralRecordService.updateById(referral);
    }

    private void syncSourceLedgers() {
        reverseInvalidOpenLedgers();
        synchronizeManualAdjustments();
        List<DistReferralIncomeDetail> incomes = referralIncomeService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .in(DistReferralIncomeDetail::getIncomeStatus, STATUS_PENDING, STATUS_AVAILABLE, STATUS_SETTLED));
        Map<Long, DistUser> userMap = loadUsers(incomes.stream().map(DistReferralIncomeDetail::getUserId).toList());
        for (DistReferralIncomeDetail income : incomes) {
            if ("new_car".equals(income.getBusinessType()) && income.getOrderId() != null
                && isFixedNewCarCommissionEnabled(income.getOrderId())) {
                continue;
            }
            if (income.getUserId() == null || income.getAmountCents() == null || income.getAmountCents() == 0) {
                continue;
            }
            DistUser user = userMap.get(income.getUserId());
            upsertSourceLedger(TYPE_COMMISSION, income.getBusinessType(), "referral_income", income.getId(), income.getBusinessNo(),
                income.getUserId(), user == null ? null : displayName(user), income.getStoreId(), income.getAmountCents(),
                normalizeIncomeStatus(income.getIncomeStatus()), DateUtils.toLocalDateTime(income.getCreateTime()), income.getAvailableTime());
        }
        int repairedAllocations = financeComplianceService.reconcileUnledgeredOrderAllocations();
        if (repairedAllocations > 0) {
            log.info("已补偿订单收益归属现金台账，count={}", repairedAllocations);
        }
        enqueueDirectCommissionAutoSettlementForCandidates(200);
        /*
         * 车辆销售订单尾款和交付已经在业务事务中写入 Outbox，正常与补偿任务都按订单 ID 定点处理。
         * 这里继续保留尚未完成事件化改造的配件、充电、维保、救援和保险兼容补偿，但不能再把车辆销售订单
         * 混入全量列表，否则订单规模增长后会恢复本次要消除的扫描和重复规则告警。
         */
        Map<Long, DistUser> commissionUserIndex = distUserService.list().stream()
            .collect(Collectors.toMap(DistUser::getId, Function.identity()));
        syncOtherBusinessCommissions(commissionUserIndex);
        financeComplianceService.syncIndependentProfitDrafts();
    }

    private void synchronizeManualAdjustments() {
        List<DistFinanceLedger> adjustments = ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSourceType, "manual_adjustment")
                .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE));
        for (DistFinanceLedger adjustment : adjustments) {
            moneySourceEnvironment.refreshUnknown(adjustment);
            DistFinanceLedger target = ledgerMapper.selectById(adjustment.getSourceId());
            if (target == null || "reversed".equals(target.getLedgerStatus())) {
                updateLedgerStatus(adjustment.getId(), "reversed");
            } else if (STATUS_PENDING.equals(adjustment.getLedgerStatus())
                && STATUS_AVAILABLE.equals(target.getLedgerStatus())) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, adjustment.getId())
                    .eq(DistFinanceLedger::getLedgerStatus, STATUS_PENDING)
                    .set(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                    .set(DistFinanceLedger::getAvailableTime, target.getAvailableTime()));
            }
        }
    }

    /**
     * 来源订单取消、退款或收入明细冲正后，尚未冻结的台账不得继续参与结算。
     * 已进入结算、提现或付款流程的数据保留原状态，必须通过人工冲正处理，避免后台同步绕过审计流程。
     */
    private void reverseInvalidOpenLedgers() {
        List<DistFinanceLedger> openLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE));
        for (DistFinanceLedger ledger : openLedgers) {
            if (!isSourceEligible(ledger)) {
                updateLedgerStatus(ledger.getId(), "reversed");
            }
        }
    }

    private boolean isSourceEligible(DistFinanceLedger ledger) {
        if (ledger.getSourceId() == null || StringUtils.isEmpty(ledger.getSourceType())) {
            return false;
        }
        return switch (ledger.getSourceType()) {
            case "referral_income" -> {
                DistReferralIncomeDetail income = referralIncomeService.getById(ledger.getSourceId());
                if (income == null || !(STATUS_PENDING.equals(income.getIncomeStatus())
                    || STATUS_AVAILABLE.equals(income.getIncomeStatus()) || STATUS_SETTLED.equals(income.getIncomeStatus()))) {
                    yield false;
                }
                // 已结算的推荐收益退款时保留原流水并另建负向追偿。原流水状态仍是 settled，
                // 因此必须显式识别追偿记录，否则已审核提现会绕过退款拦截直接付款。
                boolean recovered = referralIncomeService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
                    .likeRight(DistReferralIncomeDetail::getBusinessNo, income.getBusinessNo() + ":REFUND_RECOVERY:")
                    .eq(DistReferralIncomeDetail::getSourceRole, "refund_recovery")) > 0;
                CarOrder sourceOrder = income.getOrderId() == null ? null : carOrderService.getById(income.getOrderId());
                yield !recovered && (sourceOrder == null || (sourceOrder.getCancelledTime() == null
                    && !Boolean.FALSE.equals(sourceOrder.getCommissionEligible())));
            }
            case "car_order_service_fee" -> {
                CarOrder order = carOrderService.getById(ledger.getSourceId());
                yield order != null && order.getServiceFee() != null && order.getServiceFee() > 0
                    && order.getDeliveryBeneficiaryUserId() != null && order.getDeliveredTime() != null
                    && !Boolean.FALSE.equals(order.getCommissionEligible());
            }
            case "car_order_commission" -> {
                CarOrder order = carOrderService.getById(ledger.getSourceId());
                yield isCompletedDeliveredVehicleOrder(order)
                    && order.getTotalAmount() != null && order.getTotalAmount() > 0
                    && carOrderCommissionBaseAmount(order) > 0;
            }
            case "income_allocation", "income_allocation_recovery" ->
                financeComplianceService.isAllocationSourceEligible(ledger.getSourceId());
            case "accessory_order_commission" -> {
                DistAccessoryOrder order = accessoryOrderService.getById(ledger.getSourceId());
                // 配件订单支付成功后即产生分佣，发货、安装、完成属于后续履约状态。
                yield order != null && order.getPaidAt() != null
                    && order.getOrderStatus() != null
                    && !AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())
                    && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())
                    && order.getPayAmount() != null && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0;
            }
            case "charging_order_commission" -> {
                DistChargingOrder order = chargingOrderService.getById(ledger.getSourceId());
                // 使用枚举常量替代 getCode()==2 硬编码，避免枚举重排或 null 拆箱 NPE。
                yield order != null && OrderStatus.COMPLETED.equals(order.getOrderStatus())
                    && order.getPayStatus() != null && order.getPayStatus().getCode() == 1;
            }
            case "maintenance_order_commission" -> {
                DistMaintenanceOrder order = maintenanceOrderService.getById(ledger.getSourceId());
                    yield order != null && MaintenanceOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus())
                        && "1".equals(order.getPayStatus());
            }
            case "rescue_order_commission" -> {
                DistRescueOrder order = rescueOrderService.getById(ledger.getSourceId());
                yield isRescueCommissionEligible(order);
            }
            case "insurance_policy_commission" -> {
                CarInsurancePolicy policy = insurancePolicyMapper.selectById(ledger.getSourceId());
                yield policy != null && isInsurancePolicyPaid(policy)
                    && policy.getPremiumCents() != null && policy.getPremiumCents() > 0;
            }
            case "manual_adjustment", "manual_recovery" -> {
                DistFinanceLedger target = ledgerMapper.selectById(ledger.getSourceId());
                yield target != null && !"reversed".equals(target.getLedgerStatus());
            }
            default -> true;
        };
    }

    /** 其余业务沿用同一分销链和规则快照，完成条件由各自订单状态决定。 */
    private void syncOtherBusinessCommissions(Map<Long, DistUser> commissionUserIndex) {
        Map<String, CommissionBusinessRuleDTO> rules = deliveryRuleConfigService.getConfig().getBusinessRules().stream()
            .filter(item -> Boolean.TRUE.equals(item.getEnabled()))
            .collect(Collectors.toMap(CommissionBusinessRuleDTO::getBusinessType, Function.identity(), (left, right) -> left));
        CommissionBusinessRuleDTO accessoryRule = rules.get("accessory");
        if (accessoryRule != null) {
            for (DistAccessoryOrder order : accessoryOrderService.list()) {
                if (order.getUserId() != null && order.getPayAmount() != null && order.getPayAmount().compareTo(BigDecimal.ZERO) > 0
                    && order.getPaidAt() != null && order.getOrderStatus() != null
                    && !AccessoryOrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())
                    && !AccessoryOrderStatus.CANCELED.getCode().equals(order.getOrderStatus())) {
                    syncBusinessCommission("accessory", "accessory_order_commission", order.getId(), order.getOrderNo(), order.getUserId(),
                        yuanToCents(order.getPayAmount()), order.getPaidAt() == null
                ? DateUtils.toLocalDateTime(order.getUpdateTime()) : order.getPaidAt(), accessoryRule, commissionUserIndex);
                }
            }
        }
        CommissionBusinessRuleDTO chargingRule = rules.get("charging");
        if (chargingRule != null) {
            for (DistChargingOrder order : chargingOrderService.list()) {
                if (order.getUserId() != null && order.getTotalAmount() != null
                    && OrderStatus.COMPLETED.equals(order.getOrderStatus())
                    && order.getPayStatus() != null && order.getPayStatus().getCode() == 1) {
                    syncBusinessCommission("charging", "charging_order_commission", order.getId(), order.getOrderNo(), order.getUserId(),
            yuanToCents(order.getTotalAmount()), order.getPayTime() == null ? DateUtils.toLocalDateTime(order.getCreateTime()) : order.getPayTime(), chargingRule, commissionUserIndex);
                }
            }
        }
        CommissionBusinessRuleDTO afterSaleRule = rules.get("after_sale");
        if (afterSaleRule != null) {
            for (DistMaintenanceOrder order : maintenanceOrderService.list()) {
                if (isMaintenanceCommissionEligible(order)) {
                    syncBusinessCommission("after_sale", "maintenance_order_commission", order.getId(), order.getOrderNo(), order.getUserId(),
            yuanToCents(order.getTotalAmount()), order.getFinishTime() == null
                ? DateUtils.toLocalDateTime(order.getUpdateTime()) : order.getFinishTime(), afterSaleRule, commissionUserIndex);
                }
            }
            for (DistRescueOrder order : rescueOrderService.list()) {
                if (order.getUserId() != null && order.getTotalAmount() != null && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0
                    && isRescueCommissionEligible(order)) {
                    syncBusinessCommission("after_sale", "rescue_order_commission", order.getId(), order.getOrderNo(), order.getUserId(),
            yuanToCents(order.getTotalAmount()), order.getFinishTime() == null ? DateUtils.toLocalDateTime(order.getCreateTime()) : order.getFinishTime(), afterSaleRule, commissionUserIndex);
                }
            }
        }
        syncInsuranceCommissions(rules.get("insurance"), commissionUserIndex);
    }

    /**
     * 保险保单以“已支付且已生效”为成交条件，不能仅凭录入草稿或报价就生成分佣。
     * 保单佣金字段是保险公司结算信息，分销链路仍按保险业务规则和实收保费计算，
     * 以便与其他车辆销售、配件等业务保持统一的角色分佣口径。
     */
    private void syncInsuranceCommissions(CommissionBusinessRuleDTO insuranceRule,
                                          Map<Long, DistUser> commissionUserIndex) {
        if (insuranceRule == null) {
            return;
        }
        List<CarInsurancePolicy> policies = insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .in(CarInsurancePolicy::getStatus, "effective", "expired"));
        if (policies.isEmpty()) {
            return;
        }
        List<Long> orderIds = policies.stream().map(CarInsurancePolicy::getOrderId)
            .filter(java.util.Objects::nonNull).distinct().toList();
        if (orderIds.isEmpty()) {
            return;
        }
        Map<Long, CarOrder> orderIndex = carOrderService.list().stream()
            .filter(order -> orderIds.contains(order.getId()))
            .collect(Collectors.toMap(CarOrder::getId, Function.identity()));
        for (CarInsurancePolicy policy : policies) {
            CarOrder order = orderIndex.get(policy.getOrderId());
            Long buyerUserId = order == null ? null : order.getCustomerUserId();
            if (order == null || buyerUserId == null || !isInsurancePolicyPaid(policy)
                || policy.getPremiumCents() == null
                || policy.getPremiumCents() <= 0) {
                continue;
            }
            syncBusinessCommission("insurance", "insurance_policy_commission", policy.getId(), policy.getPolicyNo(),
                buyerUserId, policy.getPremiumCents(), insurancePaidTime(policy, order), insuranceRule, commissionUserIndex);
        }
    }

    private void syncBusinessCommission(String businessType, String sourceType, Long sourceId, String sourceNo, Long userId,
                                        long amountCents, LocalDateTime occurredTime, CommissionBusinessRuleDTO rule,
                                        Map<Long, DistUser> commissionUserIndex) {
        syncBusinessCommission(businessType, sourceType, sourceId, sourceNo, userId, amountCents,
            occurredTime, rule, commissionUserIndex, STATUS_AVAILABLE);
    }

    private void syncBusinessCommission(String businessType, String sourceType, Long sourceId, String sourceNo, Long userId,
                                        long amountCents, LocalDateTime occurredTime, CommissionBusinessRuleDTO rule,
                                        Map<Long, DistUser> commissionUserIndex, String ledgerStatus) {
        syncBusinessCommission(businessType, sourceType, sourceId, sourceNo, userId, amountCents, occurredTime, rule,
            commissionUserIndex, ledgerStatus, false);
    }

    /**
     * 创建佣金台账的统一入口。
     * 尾款事件是首次冻结佣金的事实事件，即使历史归属快照早于当前规则启用时间，也必须按当前规则落账；
     * 其他低频兼容扫描仍沿用规则启用时间校验，避免把旧数据自动套用新规则。
     */
    private void syncBusinessCommission(String businessType, String sourceType, Long sourceId, String sourceNo, Long userId,
                                        long amountCents, LocalDateTime occurredTime, CommissionBusinessRuleDTO rule,
                                        Map<Long, DistUser> commissionUserIndex, String ledgerStatus,
                                        boolean allowHistoricalSnapshot) {
        if (amountCents <= 0) {
            return;
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find(sourceType, sourceId);
        if (!allowHistoricalSnapshot && !isRuleEffectiveForSnapshot(rule, snapshot)) {
            return;
        }
        String appliedCommissionRuleVersion = resolveCurrentRuleVersion(rule);
        Map<String, DistBusinessAttributionSnapshotServiceImpl.AttributionNode> nodeByLevel =
            attributionSnapshotService.readNodes(snapshot).stream().collect(Collectors.toMap(
                DistBusinessAttributionSnapshotServiceImpl.AttributionNode::getLevelKey,
                Function.identity(),
                (left, right) -> left
            ));
        long retainedCents = 0L;
        for (String levelKey : commissionLevelKeys()) {
            BigDecimal rate = resolveRate(rule.getLevelRates(), levelKey);
            long commission = calculateCommission(amountCents, rate);
            if (commission <= 0) {
                continue;
            }
            DistBusinessAttributionSnapshotServiceImpl.AttributionNode node = nodeByLevel.get(levelKey);
            if (node == null || !Boolean.TRUE.equals(node.getEligible()) || node.getBeneficiaryUserId() == null) {
                retainedCents += commission;
                continue;
            }
            DistUser beneficiary = commissionUserIndex.get(node.getBeneficiaryUserId());
            if (beneficiary == null || Boolean.TRUE.equals(beneficiary.getStatus())) {
                retainedCents += commission;
                continue;
            }
            if (Set.of("car_order_commission", "accessory_order_commission", "charging_order_commission",
                "maintenance_order_commission", "rescue_order_commission", "insurance_policy_commission").contains(sourceType)
                && Set.of(IDistBusinessAttributionSnapshotService.LEVEL_PROVINCE,
                IDistBusinessAttributionSnapshotService.LEVEL_CITY,
                IDistBusinessAttributionSnapshotService.LEVEL_DISTRICT).contains(levelKey)) {
                financeComplianceService.upsertRegionalAllocation(businessType, sourceType, sourceId, sourceNo, node,
                    displayName(beneficiary), commission, occurredTime, appliedCommissionRuleVersion,
                    commissionSnapshot(rate, levelKey, amountCents, snapshot, appliedCommissionRuleVersion));
                continue;
            }
            upsertSourceLedger(TYPE_COMMISSION, businessType, sourceType, sourceId, sourceNo, beneficiary.getId(), displayName(beneficiary),
                // 台账门店必须使用订单归属快照，不能因业务员后续转店改写历史分佣。
                node.getBeneficiaryStoreId(), commission, ledgerStatus, occurredTime,
                STATUS_AVAILABLE.equals(ledgerStatus) ? occurredTime : null,
                commissionSnapshot(rate, levelKey, amountCents, snapshot, appliedCommissionRuleVersion));
        }
        if (retainedCents > 0) {
            upsertSourceLedger("platform_retained", businessType, sourceType, sourceId, sourceNo,
                0L, "总部平台留存总账户", null, retainedCents, ledgerStatus, occurredTime,
                STATUS_AVAILABLE.equals(ledgerStatus) ? occurredTime : null,
                platformRetainedSnapshot(amountCents, retainedCents, snapshot, appliedCommissionRuleVersion));
        }
    }

    /**
     * 道路救援只有同时满足完工和已支付才具备分佣资格。
     *
     * <p>来源有效性校验和新增台账扫描必须共用同一判定，避免一边生成未支付佣金、
     * 另一边又立即把它冲正。</p>
     */
    static boolean isRescueCommissionEligible(DistRescueOrder order) {
        return order != null && RescueOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus())
            && "1".equals(order.getPayStatus());
    }

    static boolean isMaintenanceCommissionEligible(DistMaintenanceOrder order) {
        return order != null && order.getUserId() != null && order.getTotalAmount() != null
            && order.getTotalAmount().compareTo(BigDecimal.ZERO) > 0
            && MaintenanceOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus())
            && "1".equals(order.getPayStatus());
    }

    /**
     * 规则只作用于本轮启用后创建并冻结归属的业务订单。
     *
     * <p>历史兼容规则可能没有启用时间，此时维持旧行为；一旦规则保存过启用时间，缺少归属快照
     * 或快照创建时间的历史数据都不能自动发佣，只能留给人工核查。</p>
     */
    static boolean isRuleEffectiveForSnapshot(CommissionBusinessRuleDTO rule,
                                              DistBusinessAttributionSnapshot snapshot) {
        // A missing attribution snapshot must never redirect personnel commission into platform-retained income.
        if (snapshot == null) {
            return false;
        }
        if (rule == null || rule.getEnabledFrom() == null) {
            return true;
        }
        LocalDateTime snapshotTime = DateUtils.toLocalDateTime(snapshot.getCreateTime());
        return snapshotTime != null && !snapshotTime.isBefore(rule.getEnabledFrom());
    }

    private long yuanToCents(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    /**
     * 冻结佣金比例、计算基数和规则版本，营业查询不得再依赖会被改价、退款或删除的订单金额。
     * 旧字段 ruleVersion 继续表示归属快照版本，避免破坏历史读取方；
     * attributionRuleVersion 与 appliedCommissionRuleVersion 分别记录归属关系和实际金额计算所用的规则版本。
     */
    static String commissionSnapshot(BigDecimal rate, String levelKey, long commissionBaseAmountCents,
                                     DistBusinessAttributionSnapshot snapshot,
                                     String appliedCommissionRuleVersion) {
        String attributionRuleVersion = snapshot == null ? "legacy_missing_snapshot" : snapshot.getRuleVersion();
        return "{\"ratePercent\":\"" + rate + "\",\"levelKey\":\"" + levelKey
            + "\",\"commissionBaseAmountCents\":" + commissionBaseAmountCents
            + ",\"attributionSnapshotId\":" + (snapshot == null ? "null" : snapshot.getId())
            + ",\"ruleVersion\":" + nullableJsonString(attributionRuleVersion)
            + ",\"attributionRuleVersion\":" + nullableJsonString(attributionRuleVersion)
            + ",\"appliedCommissionRuleVersion\":" + nullableJsonString(appliedCommissionRuleVersion) + "}";
    }

    private String platformRetainedSnapshot(long baseAmountCents, long retainedCents,
                                            DistBusinessAttributionSnapshot snapshot,
                                            String appliedCommissionRuleVersion) {
        String attributionRuleVersion = snapshot == null ? "legacy_missing_snapshot" : snapshot.getRuleVersion();
        return "{\"reason\":\"missing_or_ineligible_level\",\"commissionBaseAmountCents\":" + baseAmountCents
            + ",\"retainedAmountCents\":" + retainedCents
            + ",\"attributionSnapshotId\":" + (snapshot == null ? "null" : snapshot.getId())
            + ",\"ruleVersion\":" + nullableJsonString(attributionRuleVersion)
            + ",\"attributionRuleVersion\":" + nullableJsonString(attributionRuleVersion)
            + ",\"appliedCommissionRuleVersion\":" + nullableJsonString(appliedCommissionRuleVersion) + "}";
    }

    private static String nullableJsonString(String value) {
        return value == null ? "null" : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /**
     * 车辆销售尾款事件首次冻结百分比佣金。
     *
     * <p>归属关系来自下单时快照，比例沿用现有“首次计佣时读取生效规则”的业务口径。事件重放时台账唯一键
     * 会阻止重复入账；规则版本差异只在该订单尚无任何佣金台账时记录一次，避免补偿任务重复刷告警。</p>
     */
    private void syncCarOrderCommissionOnFinalPayment(Long orderId) {
        CarOrder order = carOrderService.getById(orderId);
        if (order == null) {
            throw new ServiceException("尾款事件对应订单不存在，orderId=" + orderId);
        }
        if (Boolean.FALSE.equals(order.getCommissionEligible())) {
            // 免费赠车等特殊订单仍允许正常推进交付，但不得创建车辆销售分佣台账。
            return;
        }
        long commissionBase = carOrderCommissionBaseAmount(order);
        if (!("new_car".equals(order.getOrderType()) || "used_car".equals(order.getOrderType())) || order.getContractSignedTime() == null
            || order.getFinalPaymentPaidTime() == null || order.getTotalAmount() == null
            || order.getTotalAmount() <= 0 || commissionBase <= 0 || order.getUserId() == null) {
            throw new ServiceException("尾款事件订单事实不完整，orderNo=" + order.getOrderNo());
        }
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        CommissionBusinessRuleDTO rule = config.getBusinessRules().stream()
            .filter(item -> "new_car".equals(item.getBusinessType()) && Boolean.TRUE.equals(item.getEnabled()))
            .findFirst().orElse(null);
        if (rule == null) {
            // 尾款已支付是必须落账的财务事实；规则缺失时不能把事件标记为已发布，应进入重试和告警流程。
            throw new ServiceException("车辆销售佣金规则未启用，订单 " + order.getOrderNo() + " 无法冻结佣金");
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", order.getId());
        boolean hasCommissionLedger = hasSourceLedger("car_order_commission", order.getId());
        if (hasCommissionLedger) {
            // 任意佣金台账一旦生成，就代表该订单已经冻结过计佣口径；事件重放不得按当前规则补层级或改金额。
            if (isCompletedDeliveredVehicleOrder(order)) {
                financeComplianceService.syncCarOrder(orderId);
                releasePendingPercentageCarOrderLedgers(order);
            }
            return;
        }
        if (snapshot == null) {
            // 缺少归属快照时无法确认受益层级，不能静默把全部佣金记为平台留存；抛错让 Outbox 进入重试和告警流程。
            throw new ServiceException("订单 " + order.getOrderNo() + " 缺少归属快照，无法冻结佣金");
        }
        String currentRuleVersion = resolveCurrentRuleVersion(rule);
        if (currentRuleVersion != null && !currentRuleVersion.equals(snapshot.getRuleVersion())) {
            log.warn("订单 {} 的归属快照规则版本({})与计佣规则版本({})不一致，本次尾款事件将首次冻结佣金金额",
                order.getOrderNo(), snapshot.getRuleVersion(), currentRuleVersion);
        }
        Map<Long, DistUser> commissionUsers = loadUsers(attributionSnapshotService.readNodes(snapshot).stream()
            .map(DistBusinessAttributionSnapshotServiceImpl.AttributionNode::getBeneficiaryUserId)
            .toList());
        syncBusinessCommission(order.getOrderType(), "car_order_commission", order.getId(), order.getOrderNo(),
            order.getUserId(), commissionBase, order.getFinalPaymentPaidTime(), rule, commissionUsers,
            STATUS_PENDING, true);
        // 尾款事件可能在交付事件之后才被消费；此时立即释放新建的归属和待生效百分比台账。
        if (isCompletedDeliveredVehicleOrder(order)) {
            financeComplianceService.syncCarOrder(orderId);
            releasePendingPercentageCarOrderLedgers(order);
        }
    }

    /** 车辆销售佣金基数剔除订单中已包含的初保保费，牌证、GPS及客户服务费仍属于购车订单口径。 */
    private long carOrderCommissionBaseAmount(CarOrder order) {
        long total = order == null || order.getTotalAmount() == null ? 0L : order.getTotalAmount();
        if (total <= 0 || order.getId() == null) {
            return total;
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        if (info == null) {
            return total;
        }
        Long insurance = info.getConfirmedInsuranceCents() != null
            ? info.getConfirmedInsuranceCents() : info.getQuotedInsuranceCents();
        if (insurance == null || insurance <= 0) {
            return total;
        }
        return Math.max(0L, total - insurance);
    }

    /**
     * 交付事件只释放尾款阶段已冻结的百分比佣金，并单独写入交付服务费。
     *
     * <p>这里禁止再次调用分佣规则计算。否则尾款到交付期间修改比例或新增层级时，会在交付日凭空产生一笔
     * 不属于原始尾款快照的佣金。</p>
     */
    private void syncCarOrderOnDelivery(Long orderId) {
        CarOrder order = carOrderService.getById(orderId);
        if (order == null) {
            throw new ServiceException("交付事件对应订单不存在，orderId=" + orderId);
        }
        if (order.getDeliveredTime() == null) {
            throw new ServiceException("交付事件订单尚未写入交付时间，orderNo=" + order.getOrderNo());
        }
        if (Boolean.FALSE.equals(order.getCommissionEligible())) {
            return;
        }
        releasePendingPercentageCarOrderLedgers(order);
        // 固定佣金由收益归属服务释放；百分比台账只推进已冻结状态，这里再同步实际交付服务费。

        if (order.getDeliveryBeneficiaryUserId() == null || order.getServiceFee() == null
            || order.getServiceFee() <= 0) {
            return;
        }
        DistUser beneficiary = loadUsers(List.of(order.getDeliveryBeneficiaryUserId()))
            .get(order.getDeliveryBeneficiaryUserId());
        upsertSourceLedger(TYPE_DELIVERY, order.getOrderType(), "car_order_service_fee", order.getId(), order.getOrderNo(),
            order.getDeliveryBeneficiaryUserId(), beneficiary == null ? null : displayName(beneficiary),
            order.getStoreId(), order.getServiceFee(),
            "settled".equals(String.valueOf(order.getServiceFeeStatus()).toLowerCase())
                ? STATUS_SETTLED : STATUS_AVAILABLE,
            order.getDeliveredTime(), order.getDeliveredTime());
    }

    /** 同一购车事件产生的推荐收益按订单 ID 定点同步，避免每条 Outbox 事件扫描全部收益明细。 */
    private void syncReferralIncomesForOrder(Long orderId) {
        List<DistReferralIncomeDetail> incomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getOrderId, orderId)
                .in(DistReferralIncomeDetail::getIncomeStatus, STATUS_PENDING, STATUS_AVAILABLE, STATUS_SETTLED));
        Map<Long, DistUser> users = loadUsers(incomes.stream().map(DistReferralIncomeDetail::getUserId).toList());
        for (DistReferralIncomeDetail income : incomes) {
            if ("new_car".equals(income.getBusinessType()) && isFixedNewCarCommissionEnabled(orderId)) {
                continue;
            }
            if (income.getUserId() == null || income.getAmountCents() == null || income.getAmountCents() == 0) {
                continue;
            }
            DistUser user = users.get(income.getUserId());
            upsertSourceLedger(TYPE_COMMISSION, income.getBusinessType(), "referral_income", income.getId(),
                income.getBusinessNo(), income.getUserId(), user == null ? null : displayName(user),
                income.getStoreId(), income.getAmountCents(), normalizeIncomeStatus(income.getIncomeStatus()),
                DateUtils.toLocalDateTime(income.getCreateTime()), income.getAvailableTime());
        }
    }

    private boolean hasSourceLedger(String sourceType, Long sourceId) {
        return ledgerMapper.selectCount(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, sourceType)
            .eq(DistFinanceLedger::getSourceId, sourceId)) > 0;
    }

    /**
     * 计算当前业务规则的版本标识，与 IDistBusinessAttributionSnapshotService.resolveRuleVersion 保持一致。
     * 用于在同步时检测归属快照冻结的规则版本与当前规则是否一致。
     * 必须复用注入的 ObjectMapper（注册了 JavaTimeModule），否则 LocalDateTime 序列化失败会导致哈希不一致。
     */
    private String resolveCurrentRuleVersion(CommissionBusinessRuleDTO rule) {
        if (rule == null) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(rule);
            return "RULE-" + Integer.toUnsignedString(json.hashCode(), 16).toUpperCase();
        } catch (JsonProcessingException exception) {
            log.warn("规则版本哈希计算失败", exception);
            return null;
        }
    }

    private List<String> commissionLevelKeys() {
        return List.of(
            IDistBusinessAttributionSnapshotService.LEVEL_PROVINCE,
            IDistBusinessAttributionSnapshotService.LEVEL_CITY,
            IDistBusinessAttributionSnapshotService.LEVEL_DISTRICT,
            IDistBusinessAttributionSnapshotService.LEVEL_STORE,
            IDistBusinessAttributionSnapshotService.LEVEL_SALESMAN
        );
    }

    private BigDecimal resolveRate(CommissionLevelRateDTO rates, String levelKey) {
        if (rates == null || levelKey == null) {
            return BigDecimal.ZERO;
        }
        return switch (levelKey) {
            case IDistBusinessAttributionSnapshotService.LEVEL_PROVINCE -> rates.getProvinceRate();
            case IDistBusinessAttributionSnapshotService.LEVEL_CITY -> rates.getCityRate();
            case IDistBusinessAttributionSnapshotService.LEVEL_DISTRICT -> rates.getDistrictRate();
            case IDistBusinessAttributionSnapshotService.LEVEL_STORE -> rates.getStoreRate();
            case IDistBusinessAttributionSnapshotService.LEVEL_SALESMAN -> rates.getSalesmanRate();
            default -> BigDecimal.ZERO;
        };
    }

    private long calculateCommission(Long totalAmountCents, BigDecimal rate) {
        if (rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) {
            return 0L;
        }
        return BigDecimal.valueOf(totalAmountCents).multiply(rate).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
    }

    private BigDecimal nullSafe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void upsertSourceLedger(String ledgerType, String businessType, String sourceType, Long sourceId, String sourceNo,
                                    Long beneficiaryId, String beneficiaryName, Long storeId, Long amount, String status,
                                    LocalDateTime occurredTime, LocalDateTime availableTime) {
        upsertSourceLedger(ledgerType, businessType, sourceType, sourceId, sourceNo, beneficiaryId, beneficiaryName, storeId,
            amount, status, occurredTime, availableTime, null);
    }

    private void upsertSourceLedger(String ledgerType, String businessType, String sourceType, Long sourceId, String sourceNo,
                                    Long beneficiaryId, String beneficiaryName, Long storeId, Long amount, String status,
                                    LocalDateTime occurredTime, LocalDateTime availableTime, String snapshotJson) {
        String idempotencyKey = ledgerIdempotencyKey(
            ledgerType, sourceType, sourceId, beneficiaryId, snapshotJson);
        DistFinanceLedger existing = ledgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getIdempotencyKey, idempotencyKey)
            .last("LIMIT 1"));
        if (existing != null) {
            // 进入结算或提现流程后状态由财务动作维护，不能被来源表的旧状态回写覆盖。
            moneySourceEnvironment.refreshUnknown(existing);
            // 订单层级佣金还额外冻结了比例快照，即使尚未结算也不能因后台改规则而重算历史订单。
            // 注意：必须用 CAS 条件更新，避免与 reverseInvalidOpenLedgers 并发时把 reversed 覆盖回 available。
            if (sourceType.endsWith("_commission")
                && STATUS_PENDING.equals(existing.getLedgerStatus())
                && STATUS_AVAILABLE.equals(status)) {
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, existing.getId())
                    .eq(DistFinanceLedger::getLedgerStatus, STATUS_PENDING)
                    .set(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                    .set(DistFinanceLedger::getAvailableTime, availableTime));
            } else if (!sourceType.endsWith("_commission")
                && (STATUS_PENDING.equals(existing.getLedgerStatus()) || STATUS_AVAILABLE.equals(existing.getLedgerStatus()))) {
                // 状态条件与更新必须在同一条 SQL 中执行，避免结算或提现已推进后被来源同步回写。
                ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, existing.getId())
                    .in(DistFinanceLedger::getLedgerStatus, STATUS_PENDING, STATUS_AVAILABLE)
                    .set(DistFinanceLedger::getAmountCents, amount)
                    .set(DistFinanceLedger::getLedgerStatus, status)
                    .set(DistFinanceLedger::getAvailableTime, availableTime)
                    .set(DistFinanceLedger::getSnapshotJson, snapshotJson));
            }
            return;
        }
        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setLedgerNo("FL" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        ledger.setIdempotencyKey(idempotencyKey);
        ledger.setLedgerType(ledgerType);
        ledger.setBusinessType(StringUtils.isEmpty(businessType) ? "other" : businessType);
        ledger.setSourceType(sourceType);
        ledger.setSourceId(sourceId);
        moneySourceEnvironment.stampNew(ledger);
        ledger.setSourceNo(sourceNo);
        ledger.setBeneficiaryUserId(beneficiaryId);
        ledger.setBeneficiaryName(beneficiaryName);
        ledger.setStoreId(storeId);
        ledger.setAmountCents(amount);
        ledger.setLedgerStatus(status);
        ledger.setOccurredTime(occurredTime == null ? LocalDateTime.now() : occurredTime);
        ledger.setAvailableTime(availableTime);
        ledger.setSnapshotJson(snapshotJson);
        ledger.setCreateBy("finance-sync");
        try {
            ledgerMapper.insert(ledger);
        } catch (DuplicateKeyException exception) {
            /*
             * 同一来源被两个并发的列表/总览请求首次同步时，唯一索引会由其中一个事务完成落账。
             * 此处不把已由另一事务成功写入的同一笔台账误报为页面错误。
             */
        }
    }

    private String ledgerIdempotencyKey(String ledgerType, String sourceType, Long sourceId,
                                        Long beneficiaryId, String snapshotJson) {
        String level = "";
        if (snapshotJson != null) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\\"levelKey\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"")
                .matcher(snapshotJson);
            if (matcher.find()) {
                level = ":" + matcher.group(1);
            }
        }
        return ledgerType + ":" + sourceType + ":" + sourceId + ":" + beneficiaryId + level;
    }

    private String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private Set<Long> normalizedIds(Collection<Long> ids) {
        if (ids == null) return Set.of();
        return ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private List<DistFinanceLedger> loadLedgersForUpdate(Collection<Long> ids) {
        Set<Long> normalized = normalizedIds(ids);
        if (normalized.isEmpty() || (ids != null && normalized.size() != ids.size())) {
            throw new ServiceException("台账选择不合法");
        }
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .in(DistFinanceLedger::getId, normalized).last("FOR UPDATE"));
        if (ledgers.size() != normalized.size()) throw new ServiceException("存在不存在的台账记录");
        return ledgers;
    }

    private List<DistFinanceLedger> loadLedgers(Collection<Long> ids, String expectedStatus) {
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(item -> item == null)) {
            throw new ServiceException("台账选择不合法");
        }
        List<DistFinanceLedger> ledgers = ledgerMapper.selectBatchIds(ids);
        if (ledgers.size() != ids.stream().distinct().count() || ledgers.stream().anyMatch(item -> !expectedStatus.equals(item.getLedgerStatus()))) {
            throw new ServiceException("存在状态不允许操作的台账记录");
        }
        return ledgers;
    }

    private DistFinanceSettlement findReusableSettlement(List<DistFinanceLedger> selected, Set<Long> requested) {
        if (selected.isEmpty()) return null;
        DistFinanceLedger first = selected.get(0);
        List<DistFinanceSettlement> candidates = settlementMapper.selectList(new LambdaQueryWrapper<DistFinanceSettlement>()
            .eq(DistFinanceSettlement::getBeneficiaryUserId, first.getBeneficiaryUserId())
            .eq(DistFinanceSettlement::getLedgerType, first.getLedgerType())
            .in(DistFinanceSettlement::getSettlementStatus, "draft", "confirmed", "paid")
            .orderByDesc(DistFinanceSettlement::getId).last("FOR UPDATE"));
        for (DistFinanceSettlement candidate : candidates) {
            Set<Long> linked = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSettlementId, candidate.getId())
                .ne(DistFinanceLedger::getSourceType, "settlement_tax"))
                .stream().map(DistFinanceLedger::getId).collect(Collectors.toSet());
            if (linked.equals(requested)) return candidate;
        }
        return null;
    }

    private DistFinanceWithdrawal findReusableWithdrawal(Long applicantUserId, Set<Long> requested) {
        List<DistFinanceWithdrawal> candidates = withdrawalMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, applicantUserId)
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved", "paid")
            .orderByDesc(DistFinanceWithdrawal::getId).last("FOR UPDATE"));
        for (DistFinanceWithdrawal candidate : candidates) {
            Set<Long> linked = withdrawalLedgerIds(candidate.getId());
            if (linked.equals(requested)) return candidate;
        }
        return null;
    }

    private Set<Long> withdrawalLedgerIds(Long withdrawalId) {
        Set<Long> linked = new HashSet<>();
        if (withdrawalItemMapper != null) {
            linked.addAll(withdrawalItemMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
                .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawalId)
                .ne(DistFinanceWithdrawalItem::getAllocationStatus, "released"))
                .stream().map(DistFinanceWithdrawalItem::getLedgerId).filter(Objects::nonNull).toList());
        }
        if (linked.isEmpty()) {
            linked.addAll(ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getWithdrawalId, withdrawalId))
                .stream().map(DistFinanceLedger::getId).toList());
        }
        return linked;
    }

    private void appendRecoveryOffsets(List<DistFinanceLedger> ledgers, Long userId, String walletType) {
        if (commissionRecoveryService == null) return;
        Set<Long> selectedIds = ledgers.stream().map(DistFinanceLedger::getId).collect(Collectors.toSet());
        List<Long> positiveCreditIds = ledgers.stream()
            .filter(item -> item.getAmountCents() != null && item.getAmountCents() > 0)
            .filter(item -> !"settlement_tax".equals(item.getSourceType()))
            .map(DistFinanceLedger::getId).filter(Objects::nonNull).toList();
        for (DistFinanceLedger offset : commissionRecoveryService.withdrawalOffsets(userId, walletType, positiveCreditIds)) {
            if (selectedIds.add(offset.getId())) ledgers.add(offset);
        }
    }

    private String commissionWalletType(List<DistFinanceLedger> ledgers) {
        if (ledgers == null || ledgers.isEmpty()
            || ledgers.stream().anyMatch(item -> !TYPE_COMMISSION.equals(item.getLedgerType()))) return null;
        Set<String> wallets = ledgers.stream()
            .filter(item -> !"settlement_tax".equals(item.getSourceType()))
            .map(item -> "referral_income".equals(item.getSourceType())
                ? CommissionRecoveryService.WALLET_DIRECT_REFERRAL
                : ("commission_recovery".equals(item.getSourceType()) ? item.getBusinessType()
                    : CommissionRecoveryService.WALLET_HIERARCHY))
            .filter(Set.of(CommissionRecoveryService.WALLET_HIERARCHY,
                CommissionRecoveryService.WALLET_DIRECT_REFERRAL)::contains)
            .collect(Collectors.toSet());
        if (wallets.isEmpty()) return null;
        return wallets.size() == 1 ? wallets.iterator().next() : "mixed";
    }

    private void assertWithdrawalRecoveryReady(Long withdrawalId) {
        if (commissionRecoveryService == null) return;
        List<Long> ids = new ArrayList<>(withdrawalLedgerIds(withdrawalId));
        List<DistFinanceLedger> linked = ids.isEmpty() ? List.of() : ledgerMapper.selectBatchIds(ids);
        String wallet = commissionWalletType(linked);
        if (CommissionRecoveryService.WALLET_HIERARCHY.equals(wallet)
            || CommissionRecoveryService.WALLET_DIRECT_REFERRAL.equals(wallet)) {
            commissionRecoveryService.assertNoPendingRecovery(linked.get(0).getBeneficiaryUserId(), wallet);
            commissionRecoveryService.assertNoOutstandingRecovery(linked.get(0).getBeneficiaryUserId(), wallet);
        } else if ("mixed".equals(wallet) && !linked.isEmpty()) {
            Long userId = linked.get(0).getBeneficiaryUserId();
            commissionRecoveryService.assertNoPendingRecovery(userId, CommissionRecoveryService.WALLET_HIERARCHY);
            commissionRecoveryService.assertNoPendingRecovery(userId, CommissionRecoveryService.WALLET_DIRECT_REFERRAL);
            commissionRecoveryService.assertNoOutstandingRecovery(userId, CommissionRecoveryService.WALLET_HIERARCHY);
            commissionRecoveryService.assertNoOutstandingRecovery(userId, CommissionRecoveryService.WALLET_DIRECT_REFERRAL);
        }
    }

    private void collectCommissionRecovery(List<DistFinanceLedger> settledLedgers) {
        if (commissionRecoveryService == null) return;
        for (DistFinanceLedger ledger : settledLedgers) {
            if (!TYPE_COMMISSION.equals(ledger.getLedgerType()) || ledger.getAmountCents() == null
                || ledger.getAmountCents() <= 0 || "commission_recovery".equals(ledger.getSourceType())) continue;
            String wallet = commissionWalletType(List.of(ledger));
            if (wallet != null) commissionRecoveryService.collect(ledger.getBeneficiaryUserId(), wallet);
        }
    }

    private FinanceRecordResolutionVO resolution(String action, String type, Long id, String no,
                                                  String status, Set<Long> ledgerIds) {
        FinanceRecordResolutionVO result = new FinanceRecordResolutionVO();
        result.setAction(action); result.setRecordType(type); result.setRecordId(id); result.setRecordNo(no);
        result.setStatus(status); result.setLedgerIds(List.copyOf(ledgerIds));
        return result;
    }

    private FinanceWithdrawalCreateDTO copyWithdrawal(FinanceWithdrawalCreateDTO source, long amount) {
        FinanceWithdrawalCreateDTO target = new FinanceWithdrawalCreateDTO();
        target.setApplicantUserId(source.getApplicantUserId()); target.setApplyAmountCents(amount);
        target.setLedgerIds(source.getLedgerIds()); target.setClientRequestId(source.getClientRequestId());
        target.setPayoutChannel(source.getPayoutChannel()); target.setRemark(source.getRemark());
        target.setPayoutAccountId(source.getPayoutAccountId());
        return target;
    }

    private void ensureSameBeneficiaryAndType(List<DistFinanceLedger> ledgers, DistFinanceLedger first) {
        if (ledgers.stream().anyMatch(item -> !first.getBeneficiaryUserId().equals(item.getBeneficiaryUserId())
            || !first.getLedgerType().equals(item.getLedgerType()))) {
            throw new ServiceException("一张结算单只能包含同一对象、同一账目类型的台账");
        }
    }

    /** 常规佣金页按业务来源拆分直推奖励和普通层级佣金；人工流水继承原台账分类。 */
    private void applyCommissionCategoryFilter(LambdaQueryWrapper<DistFinanceLedger> wrapper,
                                                FinanceLedgerQueryDTO query) {
        if (!TYPE_COMMISSION.equals(query.getLedgerType())
            || StringUtils.isEmpty(query.getCommissionCategory())) {
            return;
        }
        String category = query.getCommissionCategory().trim();
        if (!Set.of("direct_referral", "hierarchy").contains(category)) {
            throw new ServiceException("佣金来源分类不合法");
        }
        String directPredicate = "(source_type = 'referral_income' OR "
            + "(source_type = 'commission_recovery' AND business_type = 'direct_referral') OR "
            + "(source_type IN ('manual_adjustment','manual_recovery') AND source_id IN "
            + "(SELECT id FROM dist_finance_ledger WHERE ledger_type = 'commission' "
            + "AND source_type = 'referral_income')))";
        if ("direct_referral".equals(category)) {
            wrapper.apply(directPredicate);
        } else {
            wrapper.apply("NOT " + directPredicate);
        }
    }

    private DistFinanceSettlement requireSettlement(Long id) {
        DistFinanceSettlement settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw new ServiceException("结算单不存在");
        }
        return settlement;
    }

    private void updateLedgerStatus(Long ledgerId, String status) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId).set(DistFinanceLedger::getLedgerStatus, status));
    }

    private void updateSettlementLedgers(Long settlementId, String status) {
        LambdaQueryWrapper<DistFinanceLedger> query = new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLING);
        long expected = ledgerMapper.selectCount(query);
        if (expected == 0L) {
            throw new ServiceException("结算单没有可入账的待结算台账");
        }
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLING)
            .set(DistFinanceLedger::getLedgerStatus, status));
        if (updated != expected) {
            throw new ServiceException("结算台账状态迁移不完整，操作已回滚");
        }
    }

    /** 取消草稿或确认中的结算单时，恢复候选台账并释放结算关联，以便重新编制结算单。 */
    private void releaseSettlementLedgers(Long settlementId) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLING)
            .set(DistFinanceLedger::getSettlementId, null)
            .set(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE));
    }

    private int updateWithdrawalLedgers(Long withdrawalId, String status) {
        LambdaQueryWrapper<DistFinanceLedger> query = new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .in(DistFinanceLedger::getLedgerStatus, STATUS_WITHDRAWING, STATUS_SETTLED);
        long expected = ledgerMapper.selectCount(query);
        if (expected == 0L) return 0;
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawalId)
            // 兼容旧提现单可能仍为 settled 但已写入 withdrawal_id 的历史数据。
            .in(DistFinanceLedger::getLedgerStatus, STATUS_WITHDRAWING, STATUS_SETTLED)
            .set(DistFinanceLedger::getLedgerStatus, status));
        if (updated != expected) {
            throw new ServiceException("提现台账状态迁移不完整，操作已回滚");
        }
        return updated;
    }

    /**
     * 推荐收益明细是代理端订单列表的展示事实。财务登记结算付款时，必须与财务台账同步
     * 从 available 迁移为 settled，避免“台账已结算、订单明细仍待结算”的双口径。
     */
    private void markSettlementReferralIncomesSettled(List<DistFinanceLedger> settlementLedgers) {
        LocalDateTime settledTime = LocalDateTime.now();
        List<Long> incomeIds = settlementLedgers.stream()
            .filter(item -> "referral_income".equals(item.getSourceType()))
            .map(DistFinanceLedger::getSourceId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (incomeIds.isEmpty()) return;
        List<DistReferralIncomeDetail> incomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>().in(DistReferralIncomeDetail::getId, incomeIds));
        referralIncomeService.update(new LambdaUpdateWrapper<DistReferralIncomeDetail>()
            .in(DistReferralIncomeDetail::getId, incomeIds)
            .eq(DistReferralIncomeDetail::getIncomeStatus, STATUS_AVAILABLE)
            .set(DistReferralIncomeDetail::getIncomeStatus, STATUS_SETTLED)
            .set(DistReferralIncomeDetail::getSettledTime, settledTime));
        Set<Long> settlementIncomeIds = new HashSet<>(incomeIds);
        Set<Long> directRecordIds = incomes.stream()
            .filter(this::isDirectReferralIncome)
            .filter(item -> item.getReferralRecordId() != null)
            .map(DistReferralIncomeDetail::getReferralRecordId)
            .collect(Collectors.toSet());
        for (Long recordId : directRecordIds) {
            List<DistReferralIncomeDetail> directIncomes = referralIncomeService.list(
                new LambdaQueryWrapper<DistReferralIncomeDetail>()
                    .eq(DistReferralIncomeDetail::getReferralRecordId, recordId)
                    .eq(DistReferralIncomeDetail::getBusinessType, "referral")
                    .in(DistReferralIncomeDetail::getIncomeType, "car_order_bonus", "car_delivery_bonus"));
            Set<String> types = directIncomes.stream().map(DistReferralIncomeDetail::getIncomeType)
                .collect(Collectors.toSet());
            boolean complete = directIncomes.size() == 2 && types.size() == 2
                && directIncomes.stream().allMatch(item -> STATUS_SETTLED.equals(item.getIncomeStatus()))
                && directIncomes.stream().map(DistReferralIncomeDetail::getId).allMatch(settlementIncomeIds::contains);
            if (complete) {
                // 只有同一结算单已付款的两笔直推奖励，才能把推荐记录写成已结算。
                referralRecordService.update(new LambdaUpdateWrapper<DistReferralRecord>()
                    .eq(DistReferralRecord::getId, recordId)
                    .set(DistReferralRecord::getSettleStatus, STATUS_SETTLED)
                    .set(DistReferralRecord::getPaidAt, settledTime));
            }
        }
    }

    /** 驳回提现后必须释放申请关联，否则台账虽恢复已结算状态却无法再次申请提现。 */
    private int releaseWithdrawalLedgers(Long withdrawalId) {
        LambdaQueryWrapper<DistFinanceLedger> query = new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .in(DistFinanceLedger::getLedgerStatus, STATUS_WITHDRAWING, STATUS_SETTLED);
        long expected = ledgerMapper.selectCount(query);
        if (expected == 0L) return 0;
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .in(DistFinanceLedger::getLedgerStatus, STATUS_WITHDRAWING, STATUS_SETTLED)
            .set(DistFinanceLedger::getWithdrawalId, null)
            .set(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED));
        if (updated != expected) {
            throw new ServiceException("提现台账释放不完整，操作已回滚");
        }
        return updated;
    }

    /** 付款是不可逆资金动作，付款前再次验证结算单内的每条来源没有被取消、退款或冲正。 */
    private void assertSettlementSourcesEligible(Long settlementId) {
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId)
            .last("FOR UPDATE"));
        List<Long> incomeIds = ledgers.stream().filter(item -> "referral_income".equals(item.getSourceType()))
            .map(DistFinanceLedger::getSourceId).filter(Objects::nonNull).distinct().toList();
        if (!incomeIds.isEmpty()) {
            // 退款事件会直接修改收益明细；锁定来源行，避免复核后在付款事务内被并发冲正。
            referralIncomeService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .in(DistReferralIncomeDetail::getId, incomeIds).last("FOR UPDATE"));
        }
        if (ledgers.isEmpty() || ledgers.stream().anyMatch(item -> !isSourceEligible(item))) {
            throw new ServiceException("结算单存在已失效来源，不能登记付款，请取消结算单后重新核算");
        }
        assertCompleteDirectReferralPairs(ledgers);
    }

    /** 自动结算只移除不完整的直推组，避免阻塞同一受益人的普通佣金和其他完整推荐组。 */
    private List<DistFinanceLedger> removeIncompleteDirectReferralLedgers(List<DistFinanceLedger> ledgers) {
        Set<Long> directLedgerIds = ledgers.stream()
            .filter(this::isDirectReferralLedger)
            .map(DistFinanceLedger::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (directLedgerIds.isEmpty()) return ledgers;
        Set<Long> completeIds = findCompleteDirectReferralLedgerIds(ledgers);
        return ledgers.stream()
            .filter(item -> !directLedgerIds.contains(item.getId()) || completeIds.contains(item.getId()))
            .toList();
    }

    /**
     * 直推购车奖励以“定金奖励 + 交付奖励”为一个现金结算组。若允许财务只选择其中一笔，
     * 用户会在另一笔尚未满足业务条件或尚未付款时提前取得可提现金额，破坏奖励闭环。
     * 同时校验收益明细和台账，防止另一笔收益已补齐但其台账已在其他结算单中。
     */
    private void assertCompleteDirectReferralPairs(List<DistFinanceLedger> ledgers) {
        Set<Long> directLedgerIds = ledgers.stream()
            .filter(this::isDirectReferralLedger)
            .map(DistFinanceLedger::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (directLedgerIds.isEmpty()) return;
        if (!findCompleteDirectReferralLedgerIds(ledgers).containsAll(directLedgerIds)) {
            throw new ServiceException("直推订单的定金奖励和交付奖励必须同时进入财务结算");
        }
    }

    private boolean isDirectReferralLedger(DistFinanceLedger ledger) {
        if (ledger == null || !"referral_income".equals(ledger.getSourceType()) || ledger.getSourceId() == null) {
            return false;
        }
        DistReferralIncomeDetail income = referralIncomeService.getById(ledger.getSourceId());
        return isDirectReferralIncome(income);
    }

    private Set<Long> findCompleteDirectReferralLedgerIds(List<DistFinanceLedger> ledgers) {
        List<Long> selectedIncomeIds = ledgers.stream()
            .filter(item -> "referral_income".equals(item.getSourceType()))
            .map(DistFinanceLedger::getSourceId).filter(Objects::nonNull).distinct().toList();
        Set<Long> selectedLedgerIds = ledgers.stream().map(DistFinanceLedger::getId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        if (selectedIncomeIds.isEmpty()) return Set.of();
        List<DistReferralIncomeDetail> selectedIncomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>().in(DistReferralIncomeDetail::getId, selectedIncomeIds));
        List<DistReferralIncomeDetail> directIncomes = selectedIncomes.stream()
            .filter(item -> "referral".equals(item.getBusinessType()))
            .filter(item -> "car_order_bonus".equals(item.getIncomeType()) || "car_delivery_bonus".equals(item.getIncomeType()))
            .filter(item -> item.getOrderId() != null && item.getUserId() != null)
            .toList();
        if (directIncomes.isEmpty()) return Set.of();
        List<Long> orderIds = directIncomes.stream().map(DistReferralIncomeDetail::getOrderId).distinct().toList();
        List<Long> userIds = directIncomes.stream().map(DistReferralIncomeDetail::getUserId).distinct().toList();
        List<DistReferralIncomeDetail> allOrderIncomes = referralIncomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getBusinessType, "referral")
                .in(DistReferralIncomeDetail::getIncomeType, "car_order_bonus", "car_delivery_bonus")
                .in(DistReferralIncomeDetail::getOrderId, orderIds)
                .in(DistReferralIncomeDetail::getUserId, userIds));
        List<Long> allIncomeIds = allOrderIncomes.stream().map(DistReferralIncomeDetail::getId)
            .filter(Objects::nonNull).toList();
        Map<Long, DistFinanceLedger> incomeLedgerMap = allIncomeIds.isEmpty() ? Map.of() : ledgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSourceType, "referral_income")
                .in(DistFinanceLedger::getSourceId, allIncomeIds))
            .stream().collect(Collectors.toMap(DistFinanceLedger::getSourceId, Function.identity(), (left, right) -> left));
        Set<Long> completeIds = new HashSet<>();
        for (DistReferralIncomeDetail income : directIncomes) {
            List<DistReferralIncomeDetail> pair = allOrderIncomes.stream()
                .filter(item -> Objects.equals(item.getOrderId(), income.getOrderId()))
                .filter(item -> Objects.equals(item.getUserId(), income.getUserId()))
                .toList();
            Set<String> pairTypes = pair.stream().map(DistReferralIncomeDetail::getIncomeType).collect(Collectors.toSet());
            List<DistFinanceLedger> pairLedgers = pair.stream().map(item -> incomeLedgerMap.get(item.getId()))
                .filter(Objects::nonNull).toList();
            boolean pairComplete = pair.size() == 2 && pairTypes.size() == 2
                && pair.stream().allMatch(item -> STATUS_AVAILABLE.equals(item.getIncomeStatus()))
                && pairLedgers.size() == 2
                && pairLedgers.stream().allMatch(item -> selectedLedgerIds.contains(item.getId())
                    && (STATUS_AVAILABLE.equals(item.getLedgerStatus()) || STATUS_SETTLING.equals(item.getLedgerStatus())
                        || STATUS_SETTLED.equals(item.getLedgerStatus())))
                && pairLedgers.stream().allMatch(this::isSourceEligible);
            if (pairComplete) {
                pairLedgers.forEach(item -> completeIds.add(item.getId()));
            }
        }
        return completeIds;
    }

    /**
     * V3 提现允许同一台账拆分到多个提现申请，不能只检查 withdrawal_id；必须以分配明细为准。
     * 对兼容旧提现单保留 withdrawal_id 回退，避免上线后历史单据无法付款或取消。
     */
    private void assertWithdrawalSourcesEligible(Long withdrawalId) {
        List<DistFinanceWithdrawalItem> items = withdrawalItemMapper == null ? List.of() : withdrawalItemMapper.selectList(
            new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
                .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawalId)
                .eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved"));
        List<DistFinanceLedger> ledgers;
        if (items.isEmpty()) {
            ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getWithdrawalId, withdrawalId));
        } else {
            ledgers = ledgerMapper.selectBatchIds(items.stream().map(DistFinanceWithdrawalItem::getLedgerId).toList());
            if (ledgers.size() != items.stream().map(DistFinanceWithdrawalItem::getLedgerId).distinct().count()) {
                throw new ServiceException("提现分配台账缺失，不能登记付款");
            }
        }
        if (ledgers.isEmpty() || ledgers.stream().anyMatch(item -> !isSourceEligible(item))) {
            throw new ServiceException("提现来源已退款、取消或被排除分佣，不能登记付款");
        }
    }

    /** 释放 V3 部分分配明细；不把同一台账的其他提现占用一起释放。 */
    private int releaseWithdrawalItems(Long withdrawalId) {
        if (withdrawalItemMapper == null) return 0;
        LambdaQueryWrapper<DistFinanceWithdrawalItem> query = new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawalId)
            .eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved");
        long expected = withdrawalItemMapper.selectCount(query);
        if (expected == 0L) return 0;
        int updated = withdrawalItemMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawalId)
            .eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved")
            .set(DistFinanceWithdrawalItem::getAllocationStatus, "released"));
        if (updated != expected) {
            throw new ServiceException("提现分配释放不完整，操作已回滚");
        }
        return updated;
    }

    /** 付款后保留明细占用，钱包计算会继续扣除已付款部分。 */
    private int markWithdrawalItemsPaid(Long withdrawalId) {
        if (withdrawalItemMapper == null) return 0;
        LambdaQueryWrapper<DistFinanceWithdrawalItem> query = new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawalId)
            .eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved");
        long expected = withdrawalItemMapper.selectCount(query);
        if (expected == 0L) return 0;
        int updated = withdrawalItemMapper.update(null, new LambdaUpdateWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, withdrawalId)
            .eq(DistFinanceWithdrawalItem::getAllocationStatus, "reserved")
            .set(DistFinanceWithdrawalItem::getAllocationStatus, "paid"));
        if (updated != expected) {
            throw new ServiceException("提现分配付款状态迁移不完整，操作已回滚");
        }
        return updated;
    }

    private void assignSettlement(Long ledgerId, Long settlementId, String status) {
        assignSettlement(ledgerId, settlementId, status, STATUS_AVAILABLE);
    }

    private void assignSettlement(Long ledgerId, Long settlementId, String status, String expectedStatus) {
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId)
            .eq(DistFinanceLedger::getLedgerStatus, expectedStatus)
            .isNull(DistFinanceLedger::getSettlementId)
            .set(DistFinanceLedger::getSettlementId, settlementId)
            .set(DistFinanceLedger::getLedgerStatus, status));
        if (updated != 1) {
            throw new ServiceException("台账状态已变化，请重新选择后结算");
        }
    }

    private void assignWithdrawal(Long ledgerId, Long withdrawalId, String status) {
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .set(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .set(DistFinanceLedger::getLedgerStatus, status));
        if (updated != 1) {
            throw new ServiceException("台账状态已变化，请重新选择后提现");
        }
    }

    /**
     * 普通结算单的税前台账与负向代扣税台账共同构成税后余额。只选择其中一部分会绕过核税，
     * 因此同一 settlementId 下仍可提现的记录必须整组进入同一笔提现申请。
     */
    private void assertCompleteSettlementCreditsSelected(List<DistFinanceLedger> selected) {
        Map<Long, Long> selectedCounts = selected.stream()
            .filter(item -> item.getSettlementId() != null)
            .collect(Collectors.groupingBy(DistFinanceLedger::getSettlementId, Collectors.counting()));
        for (Map.Entry<Long, Long> entry : selectedCounts.entrySet()) {
            long withdrawableCount = ledgerMapper.selectCount(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSettlementId, entry.getKey())
                .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED)
                .isNull(DistFinanceLedger::getWithdrawalId));
            if (withdrawableCount != entry.getValue()) {
                throw new ServiceException("同一结算单的税前收益与代扣税记录必须一起提现");
            }
        }
    }

    private boolean isFixedNewCarCommissionEnabled(Long orderId) {
        return "fixed".equals(resolveCarOrderCommissionMode(orderId));
    }

    /**
     * 优先读取下单时冻结的计佣模式；仅对历史快照缺字段的订单使用已有收益事实回填。
     * 固定收益和百分比佣金同时存在时不能擅自决定保留哪一套，必须进入财务核查。
     */
    String resolveCarOrderCommissionMode(Long orderId) {
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
        if (snapshot == null) {
            return "review_required";
        }
        String mode = snapshot.getCommissionMode();
        if ("percentage".equals(mode) || "review_required".equals(mode)) {
            return mode;
        }
        FixedNewCarCommissionRuleDTO frozenRule = attributionSnapshotService.readFixedCommissionRule(snapshot);
        if ("fixed".equals(mode)) {
            if (frozenRule != null) return mode;
            snapshot.setCommissionMode("review_required");
            attributionSnapshotService.updateById(snapshot);
            return "review_required";
        }
        if (frozenRule != null && frozenRule.getFixedNewCarCommissionEnabled() != null) {
            mode = Boolean.TRUE.equals(frozenRule.getFixedNewCarCommissionEnabled()) ? "fixed" : "percentage";
        } else {
            boolean hasFixedAllocation = financeComplianceService.hasFixedNewCarAllocation(orderId);
            boolean hasPercentageLedger = hasSourceLedger("car_order_commission", orderId);
            mode = hasFixedAllocation == hasPercentageLedger ? "review_required"
                : (hasFixedAllocation ? "fixed" : "percentage");
        }
        snapshot.setCommissionMode(mode);
        attributionSnapshotService.updateById(snapshot);
        return mode;
    }

    private String resolveCarOrderCommissionModeForEvent(Long orderId) {
        CarOrder order = orderId == null ? null : carOrderService.getById(orderId);
        if (order == null) return "review_required";
        if (!("new_car".equals(order.getOrderType()) || "used_car".equals(order.getOrderType()))
            || Boolean.FALSE.equals(order.getCommissionEligible())) {
            return "excluded";
        }
        if ("used_car".equals(order.getOrderType())) {
            DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", orderId);
            // 上线前的二手车快照模式为空，保持旧口径；显式异常或新快照损坏必须告警，不能静默漏发。
            if (snapshot == null || snapshot.getCommissionMode() == null) return "excluded";
            if ("review_required".equals(snapshot.getCommissionMode()) || !hasFrozenUsedCarCommissionRule(order)) {
                return "review_required";
            }
        }
        return resolveCarOrderCommissionMode(orderId);
    }

    private boolean hasFrozenUsedCarCommissionRule(CarOrder order) {
        if (order == null || !"used_car".equals(order.getOrderType())) return false;
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", order.getId());
        if (snapshot == null) return false;
        String mode = snapshot.getCommissionMode();
        return ("fixed".equals(mode) || "percentage".equals(mode))
            && attributionSnapshotService.readFixedCommissionRule(snapshot) != null;
    }

    private boolean isCommissionableVehicleOrder(CarOrder order) {
        if (order == null || Boolean.FALSE.equals(order.getCommissionEligible())) return false;
        return "new_car".equals(order.getOrderType())
            || ("used_car".equals(order.getOrderType()) && hasFrozenUsedCarCommissionRule(order));
    }

    private boolean isCompletedDeliveredVehicleOrder(CarOrder order) {
        return isCommissionableVehicleOrder(order)
            && order.getContractSignedTime() != null && order.getFinalPaymentPaidTime() != null
            && order.getDeliveredTime() != null && order.getCancelledTime() == null
            && !CarOrderStatus.CANCELED.equals(order.getOrderStatus())
            && CarOrderStatus.COMPLETED.equals(order.getOrderStatus());
    }

    /** 百分比模式尾款时只冻结金额；交付时用条件更新释放已有台账，不再读取或重算当前比例。 */
    private void releasePendingPercentageCarOrderLedgers(CarOrder order) {
        if (!isCompletedDeliveredVehicleOrder(order)) return;
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", order.getId());
        if (snapshot == null || !"percentage".equals(snapshot.getCommissionMode())) return;
        List<DistFinanceLedger> pending = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, "car_order_commission")
            .eq(DistFinanceLedger::getSourceId, order.getId())
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_PENDING)
            .isNull(DistFinanceLedger::getSettlementId)
            .isNull(DistFinanceLedger::getWithdrawalId));
        for (DistFinanceLedger ledger : pending) {
            ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getId, ledger.getId())
                .eq(DistFinanceLedger::getLedgerStatus, STATUS_PENDING)
                .isNull(DistFinanceLedger::getSettlementId)
                .isNull(DistFinanceLedger::getWithdrawalId)
                .set(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
                .set(DistFinanceLedger::getAvailableTime, order.getDeliveredTime())
                .set(DistFinanceLedger::getUpdateBy, "vehicle-commission-delivery"));
        }
    }

    private Map<Long, DistUser> loadUsers(List<Long> ids) {
        List<Long> userIds = ids == null ? List.of() : ids.stream()
            .filter(java.util.Objects::nonNull)
            .distinct()
            .toList();
        // MyBatis-Plus 对空集合会拼出 IN ()，MySQL 会直接报语法错误；无用户时无需查询。
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return distUserService.listByIds(userIds).stream()
            .collect(Collectors.toMap(DistUser::getId, Function.identity()));
    }

    private String displayName(DistUser user) {
        return StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private String normalizeIncomeStatus(String status) {
        return STATUS_SETTLED.equals(status) ? STATUS_SETTLED : STATUS_AVAILABLE.equals(status) ? STATUS_AVAILABLE : STATUS_PENDING;
    }

    private long sumByStatus(List<DistFinanceLedger> ledgers, String status) {
        return ledgers.stream().filter(item -> status.equals(item.getLedgerStatus())).mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum();
    }

    private long sumAmount(List<DistFinanceLedger> ledgers) {
        return ledgers.stream().mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum();
    }

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }

    private void requirePaymentVoucher(FinanceAuditDTO dto) {
        if (StringUtils.isEmpty(trimToNull(dto.getPaymentVoucherNo()))) {
            throw new ServiceException("登记付款必须填写付款凭证号");
        }
    }

    /**
     * 提现创建同时服务于后台财务端和 App 端，两端放入 SecurityContext 的 principal 类型不同。
     * App 端必须先校验 token 用户与申请人一致，再使用稳定的用户 ID 写入审计字段；后台端仍记录管理员账号。
     */
    private String resolveWithdrawalCreator(Long applicantUserId) {
        Long appUserId = AppSecurityUtils.getDistUserId();
        if (appUserId == null) {
            return SecurityUtils.getUsername();
        }
        if (!appUserId.equals(applicantUserId)) {
            throw new ServiceException("提现申请人与当前 App 登录用户不一致");
        }
        return "app-user:" + appUserId;
    }

    private String trimToNull(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
