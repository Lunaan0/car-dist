package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawalItem;
import com.ruoyi.backend.entity.domain.DistFinanceSettlementTaxItem;
import com.ruoyi.backend.entity.domain.DistFinanceSettlementTaxItemAudit;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.backend.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerAdjustmentDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementTaxReviewQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementTaxItemSaveDTO;
import com.ruoyi.backend.entity.dto.DistReportQueryDTO;
import com.ruoyi.backend.entity.dto.CommissionBusinessRuleDTO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.dto.CommissionLevelRateDTO;
import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.enums.AccessoryOrderStatus;
import com.ruoyi.backend.enums.MaintenanceOrderStatus;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.RescueOrderStatus;
import com.ruoyi.backend.enums.WithdrawalPayoutChannel;
import com.ruoyi.backend.enums.WithdrawalPayoutStatus;
import com.ruoyi.backend.config.WechatMerchantTransferProperties;
import com.ruoyi.backend.infrastructure.wechat.transfer.WechatMerchantTransferProvider;
import com.ruoyi.backend.infrastructure.wechat.transfer.WithdrawalTransferRequest;
import com.ruoyi.backend.infrastructure.wechat.transfer.WithdrawalTransferResult;
import com.ruoyi.backend.entity.vo.FinanceOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceReconciliationVO;
import com.ruoyi.backend.entity.vo.FinanceLedgerVO;
import com.ruoyi.backend.entity.vo.FinanceLedgerSourceDetailVO;
import com.ruoyi.backend.entity.vo.FinanceSettlementVO;
import com.ruoyi.backend.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.backend.entity.vo.FinanceRecordResolutionVO;
import com.ruoyi.backend.entity.vo.FinanceRecordDetailVO;
import com.ruoyi.backend.entity.vo.FinanceSettlementTaxReviewVO;
import com.ruoyi.backend.entity.vo.FinanceSettlementTaxItemVO;
import com.ruoyi.backend.entity.vo.AppWithdrawalPayoutActionVO;
import com.ruoyi.backend.entity.vo.DistReportOverviewVO;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceSettlementMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalItemMapper;
import com.ruoyi.backend.mapper.DistFinanceSettlementTaxItemMapper;
import com.ruoyi.backend.mapper.DistFinanceSettlementTaxItemAuditMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.DistAccessoryOrderService;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.backend.service.IDistFinanceCenterService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReportCenterService;
import com.ruoyi.backend.service.DistReferralIncomeDetailService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserBankCardService;
import com.ruoyi.backend.service.DistBusinessAttributionSnapshotService;
import com.ruoyi.backend.service.DistMessageNotifyService;
import com.ruoyi.backend.service.SalesmanBusinessNotificationService;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.FinanceComplianceService;
import com.ruoyi.backend.service.FinanceSensitiveAccessPolicy;
import com.ruoyi.backend.utils.AppSecurityUtils;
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
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Set;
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

    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceSettlementMapper settlementMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final DistFinanceSettlementTaxItemMapper settlementTaxItemMapper;
    private final DistFinanceSettlementTaxItemAuditMapper settlementTaxItemAuditMapper;
    /** V3 App 提现按流水部分分配；旧提现仍通过 ledger.withdrawal_id 兼容。 */
    @Autowired
    private DistFinanceWithdrawalItemMapper withdrawalItemMapper;
    private final DistReferralIncomeDetailService referralIncomeService;
    private final DistReferralRecordService referralRecordService;
    private final ICarOrderService carOrderService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistEquityGrantService equityGrantService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistReportCenterService reportCenterService;
    private final IDistUserBankCardService distUserBankCardService;
    private final DistAccessoryOrderService accessoryOrderService;
    private final IDistChargingOrderService chargingOrderService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final DistBusinessAttributionSnapshotService attributionSnapshotService;
    private final BusinessOutboxService businessOutboxService;
    private final DistMessageNotifyService distMessageNotifyService;
    private final FinanceComplianceService financeComplianceService;
    private final com.ruoyi.backend.service.TeamDividendRecoveryService teamDividendRecoveryService;
    private final FinanceSensitiveAccessPolicy financeSensitiveAccessPolicy;
    private final WechatMerchantTransferProperties wechatTransferProperties;
    private final List<WechatMerchantTransferProvider> wechatTransferProviders;
    // 注入 Spring Boot 配置的 ObjectMapper（注册了 JavaTimeModule，支持 LocalDateTime 序列化），
    // 用于规则版本哈希计算，确保与 DistBusinessAttributionSnapshotService.resolveRuleVersion 口径一致。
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
                financeComplianceService.syncCarOrder(event.getAggregateId());
            }
            case "CAR_FINAL_PAYMENT_PAID" -> {
                syncReferralIncomesForOrder(event.getAggregateId());
                financeComplianceService.syncCarOrder(event.getAggregateId());
                if (!isFixedNewCarCommissionEnabled(event.getAggregateId())) {
                    syncCarOrderCommissionOnFinalPayment(event.getAggregateId());
                }
                // 初保没有独立支付事件，购车尾款支付是其收款事实；尾款先于出单时在这里补触发保单佣金与利润。
                syncInsurancePoliciesForOrder(event.getAggregateId());
            }
            case "VEHICLE_DELIVERED" -> {
                syncReferralIncomesForOrder(event.getAggregateId());
                financeComplianceService.syncCarOrder(event.getAggregateId());
                // 该方法除旧百分比佣金释放外还负责独立的交付服务费，固定分佣启用后仍必须执行。
                syncCarOrderOnDelivery(event.getAggregateId());
            }
            case "CAR_ORDER_CANCELLED" -> {
                financeComplianceService.syncCarOrder(event.getAggregateId());
                reverseInitialInsuranceForOrder(event.getAggregateId(), "car_order_cancel:" + event.getEventId());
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
                .map(DistBusinessAttributionSnapshotService.AttributionNode::getBeneficiaryUserId)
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
        String sourceType = switch (payment.bizType()) {
            case "ACCESSORY_ORDER" -> "accessory_order_commission";
            case "CHARGING_ORDER" -> "charging_order_commission";
            case "MAINTENANCE_ORDER" -> "maintenance_order_commission";
            case "RESCUE_ORDER" -> "rescue_order_commission";
            case "INSURANCE_POLICY" -> "insurance_policy_commission";
            default -> null;
        };
        if (sourceType == null) {
            if ("CAR_FINAL_PAYMENT".equals(payment.bizType())) {
                reverseInitialInsuranceForOrder(payment.bizId(), "car_final_refund:" + event.getEventId());
            }
            return;
        }
        if ("INSURANCE_POLICY".equals(payment.bizType())) {
            // 退款状态与台账冲正保持同一事实闭环，避免续保补偿扫描把已退款保单再次认定为已支付。
            insurancePolicyMapper.update(null, new LambdaUpdateWrapper<CarInsurancePolicy>()
                .eq(CarInsurancePolicy::getId, payment.bizId())
                .set(CarInsurancePolicy::getPayStatus, "2"));
        }
        teamDividendRecoveryService.onRefund(sourceType, payment.bizId(), "payment_refund:" + event.getEventId());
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
        insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .in(CarInsurancePolicy::getStatus, "effective", "expired"))
            .forEach(policy -> {
                if (order != null && "initial".equals(policy.getPolicyKind())
                    && order.getFinalPaymentPaidTime() != null && !"1".equals(policy.getPayStatus())) {
                    insurancePolicyMapper.update(null, new LambdaUpdateWrapper<CarInsurancePolicy>()
                        .eq(CarInsurancePolicy::getId, policy.getId())
                        .eq(CarInsurancePolicy::getPayStatus, "0")
                        .set(CarInsurancePolicy::getPayStatus, "1")
                        .set(CarInsurancePolicy::getPaidTime, order.getFinalPaymentPaidTime())
                        .set(CarInsurancePolicy::getPaymentSource, "car_final_payment"));
                    policy.setPayStatus("1");
                    policy.setPaidTime(order.getFinalPaymentPaidTime());
                }
                syncInsurancePolicyCommission(policy.getId());
                financeComplianceService.syncIndependentProfitDraft("insurance_policy", policy.getId());
            });
    }

    /** 初保收入随购车尾款，尾款退款或购车取消时同步冲销保险佣金与未确认利润草稿。 */
    private void reverseInitialInsuranceForOrder(Long orderId, String eventKey) {
        if (orderId == null) {
            return;
        }
        insurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .eq(CarInsurancePolicy::getPolicyKind, "initial"))
            .forEach(policy -> {
                // 2 表示已退款；保留 paid_time 作为原始收款审计事实，但禁止补偿扫描再次判定为已支付。
                insurancePolicyMapper.update(null, new LambdaUpdateWrapper<CarInsurancePolicy>()
                    .eq(CarInsurancePolicy::getId, policy.getId())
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
            .map(DistBusinessAttributionSnapshotService.AttributionNode::getBeneficiaryUserId).toList());
        syncBusinessCommission(businessType, sourceType, sourceId, sourceNo, userId, amountCents, occurredTime, rule, users);
    }

    private PaymentEvent readPaymentEvent(BusinessOutbox event) {
        if (!"payment".equals(event.getAggregateType()) || event.getAggregateId() == null) {
            throw new ServiceException("支付财务事件聚合信息不合法，eventId=" + event.getEventId());
        }
        try {
            JsonNode payload = objectMapper.readTree(event.getPayloadJson());
            String bizType = payload.path("bizType").asText();
            long bizId = payload.path("bizId").asLong(0L);
            if (bizType.isBlank() || bizId <= 0 || !Long.valueOf(bizId).equals(event.getAggregateId())) {
                throw new ServiceException("支付财务事件正文不合法，eventId=" + event.getEventId());
            }
            return new PaymentEvent(bizType, bizId);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("支付财务事件正文无法解析，eventId=" + event.getEventId());
        }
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
        if (records == null) return;
        Map<Long, DistReferralIncomeDetail> referralIncomes = loadReferralIncomeDetails(records);
        records.forEach(item -> {
            DistReferralIncomeDetail income = referralIncomes.get(item.getSourceId());
            item.setSourceTypeLabel(sourceTypeLabel(item.getSourceType(), income == null ? null : income.getIncomeType()));
            String summary = switch (StringUtils.defaultString(item.getSourceType())) {
                case "referral_income" -> referralIncomeSummary(income);
                case "manual_adjustment" -> "人工调账记录";
                case "manual_recovery" -> "人工追偿记录";
                case "car_order_commission", "car_order_service_fee" -> "购车业务记录";
                case "accessory_order_commission" -> "配件订单记录";
                case "charging_order_commission" -> "充电订单记录";
                case "maintenance_order_commission" -> "维保订单记录";
                case "rescue_order_commission" -> "道路救援记录";
                case "insurance_policy_commission" -> "保险保单记录";
                default -> "暂无来源信息";
            };
            item.setSourceSummary(summary);
        });
    }

    /** 批量加载推荐收益明细，保证列表标签按真实奖励类型展示且避免逐行 N+1 查询。 */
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
            case "car_order_commission", "car_order_service_fee" -> fillCarOrderSource(result, ledger);
            case "accessory_order_commission" -> fillAccessoryOrderSource(result, ledger);
            case "charging_order_commission" -> fillChargingOrderSource(result, ledger);
            case "maintenance_order_commission" -> fillMaintenanceOrderSource(result, ledger);
            case "rescue_order_commission" -> fillRescueOrderSource(result, ledger);
            case "insurance_policy_commission" -> fillInsurancePolicySource(result, ledger);
            case "manual_adjustment", "manual_recovery" -> {
                result.setSourceExists(true);
                result.setSourceSummary("人工财务调整记录");
                result.setSourceStatus("recorded");
                result.setSourceStatusLabel("已登记");
            }
            default -> markUnavailableSource(result);
        }
        return result;
    }

    private FinanceLedgerSourceDetailVO baseSourceDetail(DistFinanceLedger ledger) {
        FinanceLedgerSourceDetailVO result = new FinanceLedgerSourceDetailVO();
        result.setLedgerId(ledger.getId());
        result.setSourceType(ledger.getSourceType());
        result.setSourceTypeLabel(sourceTypeLabel(ledger.getSourceType()));
        result.setSourceNo(ledger.getSourceNo());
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

    private void fillReferralIncomeSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistReferralIncomeDetail income = ledger.getSourceId() == null ? null : referralIncomeService.getById(ledger.getSourceId());
        if (income == null) { markUnavailableSource(result); return; }
        result.setSourceTypeLabel(sourceTypeLabel(ledger.getSourceType(), income.getIncomeType()));
        result.setSourceExists(true);
        result.setSourceStatus(income.getIncomeStatus());
        result.setSourceStatusLabel(referralIncomeStatusLabel(income.getIncomeStatus()));
        if (income.getStoreId() != null) applyStore(result, income.getStoreId());
        DistReferralRecord referral = income.getReferralRecordId() == null ? null : referralRecordService.getById(income.getReferralRecordId());
        boolean carReferralIncome = "car_order_bonus".equals(income.getIncomeType())
            || "car_delivery_bonus".equals(income.getIncomeType());
        boolean storeReferral = !carReferralIncome
            && ("store".equals(referral == null ? null : referral.getReferralType())
                || "store_sign_bonus".equals(income.getIncomeType())
                || "store_referral_10000".equals(income.getIncomeType())
                || "store_referral_30000".equals(income.getIncomeType()));
        if (storeReferral) {
            result.setSourceTypeLabel("荐店奖励");
            // 门店推荐的业务主体是被推荐门店，而不是可能同时存在的购车订单。
            // 按被推荐门店、收益明细门店、台账归属门店依次兜底，兼容历史数据缺少部分关联字段的情况。
            Long promotedStoreId = referral.getRefereeStoreId();
            if (promotedStoreId == null) promotedStoreId = income.getStoreId();
            if (promotedStoreId == null) promotedStoreId = result.getStoreId();
            String actualStoreName = promotedStoreId == null ? null : storeName(promotedStoreId);
            if (promotedStoreId != null && actualStoreName != null) {
                result.setStoreId(promotedStoreId);
                result.setStoreName(actualStoreName);
            }
            String promotedStore = firstPresent(actualStoreName, referral.getStoreName(), result.getStoreName());
            result.setSourceSummary("推荐门店：" + defaultText(promotedStore, "门店信息暂不可用"));
            result.setDisplayBusinessNo(firstPresent(referral.getBusinessNo(), ledger.getSourceNo()));
            result.setDisplayBusinessNoLabel("推荐记录编号");
            result.getAudit().put("referralRecordId", referral.getId());
            result.getAudit().put("referralBusinessNo", referral.getBusinessNo());
            if (promotedStoreId != null && actualStoreName != null) {
                Map<String, Object> query = new LinkedHashMap<>();
                query.put("storeId", promotedStoreId);
                if (referral.getId() != null) query.put("referralRecordId", referral.getId());
                setSourceRoute(result, "DistStoreAdmin", query);
            }
            return;
        }
        result.setSourceSummary(firstPresent(referral == null ? null : referral.getOrderNo(), ledger.getSourceNo(), referralIncomeSummary(income)));
        result.setDisplayBusinessNo(firstPresent(referral == null ? null : referral.getOrderNo(), referral == null ? null : referral.getBusinessNo(), ledger.getSourceNo()));
        result.setDisplayBusinessNoLabel(referral != null && StringUtils.isNotEmpty(referral.getOrderNo()) ? "购车订单号" : "推荐记录编号");
        // 购车推荐仍然保留订单入口；优先使用收益明细中的订单关联，再兼容推荐记录上的历史订单字段。
        Long orderId = income.getOrderId();
        if (referral != null) {
            result.getAudit().put("referralRecordId", referral.getId());
            result.getAudit().put("referralBusinessNo", referral.getBusinessNo());
            if (orderId == null) orderId = referral.getOrderId();
        }
        if (orderId != null && carOrderService.getById(orderId) != null) {
            setSourceRoute(result, "CarOrderAdmin", Map.of("id", orderId));
        }
    }

    private void fillCarOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        CarOrder order = ledger.getSourceId() == null ? null : carOrderService.getById(ledger.getSourceId());
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(defaultText(order.getOrderNo(), "购车订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("购车订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus().getCode()));
        result.setSourceStatusLabel(order.getOrderStatus() == null ? "状态暂不可用" : order.getOrderStatus().getMessage());
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "CarOrderAdmin", Map.of("id", order.getId()));
    }

    private void fillAccessoryOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistAccessoryOrder order = ledger.getSourceId() == null ? null : accessoryOrderService.getById(ledger.getSourceId());
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(defaultText(order.getOrderNo(), "配件订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("配件订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus()));
        result.setSourceStatusLabel(accessoryOrderStatusLabel(order.getOrderStatus()));
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "accessory", "orderId", order.getId()));
    }

    private void fillChargingOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistChargingOrder order = ledger.getSourceId() == null ? null : chargingOrderService.getById(ledger.getSourceId());
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(defaultText(order.getOrderNo(), "充电订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("充电订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus().getCode()));
        result.setSourceStatusLabel(order.getOrderStatus() == null ? "状态暂不可用" : order.getOrderStatus().getMessage());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "charging", "orderId", order.getId()));
    }

    private void fillMaintenanceOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistMaintenanceOrder order = ledger.getSourceId() == null ? null : maintenanceOrderService.getById(ledger.getSourceId());
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(defaultText(order.getOrderNo(), "维保订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("维保订单号");
        result.setSourceStatus(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus()));
        result.setSourceStatusLabel(serviceOrderStatusLabel(order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus())));
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "maintenance", "orderId", order.getId()));
    }

    private void fillRescueOrderSource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        DistRescueOrder order = ledger.getSourceId() == null ? null : rescueOrderService.getById(ledger.getSourceId());
        if (order == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(defaultText(order.getOrderNo(), "道路救援订单"));
        result.setDisplayBusinessNo(order.getOrderNo());
        result.setDisplayBusinessNoLabel("道路救援订单号");
        result.setSourceStatus(order.getOrderStatus());
        result.setSourceStatusLabel(serviceOrderStatusLabel(order.getOrderStatus()));
        applyStore(result, order.getStoreId());
        setSourceRoute(result, "DistServiceOrder", Map.of("orderType", "rescue", "orderId", order.getId()));
    }

    private void fillInsurancePolicySource(FinanceLedgerSourceDetailVO result, DistFinanceLedger ledger) {
        CarInsurancePolicy policy = ledger.getSourceId() == null ? null : insurancePolicyMapper.selectById(ledger.getSourceId());
        if (policy == null) { markUnavailableSource(result); return; }
        result.setSourceExists(true);
        result.setSourceSummary(firstPresent(policy.getPolicyNo(), policy.getProductName(), "保险保单"));
        result.setDisplayBusinessNo(firstPresent(policy.getPolicyNo(), policy.getProductName()));
        result.setDisplayBusinessNoLabel(StringUtils.isNotEmpty(policy.getPolicyNo()) ? "保单号" : "保险产品");
        result.setSourceStatus(policy.getStatus());
        result.setSourceStatusLabel(insurancePolicyStatusLabel(policy.getStatus()));
        result.getAudit().put("carOrderId", policy.getOrderId());
        setSourceRoute(result, "InsuranceAdmin", Map.of("policyId", policy.getId()));
    }

    /**
     * 仅在来源实体已通过上面的业务服务/Mapper 查询确认存在后设置路由。
     * 这样历史台账指向已删除记录时仍可查看审计信息，但不会把用户带到空白详情页。
     */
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
        result.setSourceSummary("来源记录已不存在或暂不可用");
        result.setSourceStatus("unavailable");
        result.setSourceStatusLabel("暂不可用");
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
            case "car_order_service_fee" -> "购车交付服务费";
            case "accessory_order_commission" -> "配件订单佣金";
            case "charging_order_commission" -> "充电订单佣金";
            case "maintenance_order_commission" -> "维保订单佣金";
            case "rescue_order_commission" -> "道路救援佣金";
            case "insurance_policy_commission" -> "保险保单佣金";
            case "settlement_tax" -> "结算扣税";
            case "manual_adjustment" -> "人工调账";
            case "manual_recovery" -> "人工追偿";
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
            default -> "推荐奖励";
        };
    }

    private String businessTypeLabel(String businessType) {
        return switch (StringUtils.defaultString(businessType)) {
            case "new_car" -> "购车";
            case "accessory" -> "配件";
            case "charging" -> "充电";
            case "after_sale" -> "售后服务";
            case "insurance" -> "保险";
            case "referral" -> "推荐奖励";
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
        return page.convert(item -> BeanUtils.copyTo(item, FinanceWithdrawalVO::new));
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
        settlement.setCreateBy(SecurityUtils.getUsername());
        settlementMapper.insert(settlement);
        for (DistFinanceLedger ledger : ledgers) {
            assignSettlement(ledger.getId(), settlement.getId(), STATUS_SETTLING);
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
                Set<Long> requestLinked = withdrawalLedgerIds(requestExisting.getId());
                if (requestLinked.equals(requested)) {
                    return resolution("existing", "withdrawal", requestExisting.getId(), requestExisting.getWithdrawalNo(),
                        requestExisting.getAuditStatus(), requested);
                }
                throw new ServiceException("幂等请求对应的台账集合已变化，请重新发起提现");
            }
        }
        DistFinanceWithdrawal existing = findReusableWithdrawal(dto.getApplicantUserId(), requested);
        if (existing != null) {
            return resolution("existing", "withdrawal", existing.getId(), existing.getWithdrawalNo(),
                existing.getAuditStatus(), requested);
        }
        if (locked.stream().anyMatch(item -> !STATUS_SETTLED.equals(item.getLedgerStatus()))) {
            throw new ServiceException("提现只能选择已入账可提现台账");
        }
        if (locked.stream().anyMatch(item -> !dto.getApplicantUserId().equals(item.getBeneficiaryUserId()))) {
            throw new ServiceException("提现台账必须归属同一申请人");
        }
        long amount = sumAmount(locked);
        if (amount <= 0) throw new ServiceException("提现金额必须大于0");
        FinanceWithdrawalCreateDTO authoritative = copyWithdrawal(dto, amount);
        Long id = createWithdrawalInternal(authoritative, locked);
        DistFinanceWithdrawal created = withdrawalMapper.selectById(id);
        return resolution("created", "withdrawal", id, created == null ? null : created.getWithdrawalNo(),
            created == null ? "pending" : created.getAuditStatus(), requested);
    }

    private Long createWithdrawalInternal(FinanceWithdrawalCreateDTO dto, List<DistFinanceLedger> locked) {
        String clientRequestId = trimToNull(dto.getClientRequestId());
        if (clientRequestId != null) {
            DistFinanceWithdrawal existing = withdrawalMapper.selectByUserAndRequestForUpdate(
                dto.getApplicantUserId(), clientRequestId);
            if (existing != null) {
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
        } else {
            validateWechatWithdrawalIdentity(dto.getApplicantUserId(), withdrawal);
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
                return existing.getId();
            }
            throw duplicate;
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
        detail.setWithdrawal(BeanUtils.copyTo(withdrawal, FinanceWithdrawalVO::new));
        detail.setLedgers(ledgers.stream().map(item -> BeanUtils.copyTo(item, FinanceLedgerVO::new)).toList());
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditWithdrawal(Long id, FinanceAuditDTO dto) {
        requireWithdrawalAction(dto, "approve", "reject");
        transitionWithdrawal(id, dto);
        if ("approve".equals(normalizeWithdrawalAction(dto))) {
            DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
            if (withdrawal != null && WithdrawalPayoutChannel.WECHAT_TRANSFER.getValue().equals(withdrawal.getPayoutChannel())) {
                businessOutboxService.append("finance_withdrawal", id, "WITHDRAWAL_WECHAT_TRANSFER_START",
                    "withdrawal-wechat-start:" + id, Map.of("withdrawalId", id));
                startWechatTransfer(id);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payWithdrawal(Long id, FinanceAuditDTO dto) {
        requireWithdrawalAction(dto, "pay", "cancel");
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
        if (withdrawal != null && WithdrawalPayoutChannel.WECHAT_TRANSFER.getValue().equals(withdrawal.getPayoutChannel())) {
            throw new ServiceException("微信提现必须以微信官方结果为准，不能人工登记付款");
        }
        transitionWithdrawal(id, dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startWechatTransfer(Long id) {
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        if (!"approved".equals(withdrawal.getAuditStatus())) throw new ServiceException("只有审核通过的提现申请可以发起微信转账");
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
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        String current = WithdrawalPayoutStatus.fromValue(withdrawal.getPayoutStatus()).getValue();
        if (Set.of(WithdrawalPayoutStatus.SUCCESS.getValue(), WithdrawalPayoutStatus.CLOSED.getValue(), WithdrawalPayoutStatus.FAILED.getValue()).contains(current)) return;
        applyWechatProviderResult(withdrawal, activeWechatTransferProvider().query(toWechatTransferRequest(withdrawal)), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeWechatTransfer(Long id, String reason) {
        DistFinanceWithdrawal withdrawal = requireWechatWithdrawal(id);
        if (WithdrawalPayoutStatus.SUCCESS.getValue().equals(withdrawal.getPayoutStatus()) || WithdrawalPayoutStatus.CLOSED.getValue().equals(withdrawal.getPayoutStatus())) return;
        applyWechatProviderResult(withdrawal, activeWechatTransferProvider().close(toWechatTransferRequest(withdrawal)),
            reason == null ? "微信转账已关闭" : reason);
    }

    @Override
    @Transactional(readOnly = true)
    public AppWithdrawalPayoutActionVO getWechatConfirmation(Long id, Long applicantUserId) {
        DistFinanceWithdrawal withdrawal = requireApplicantWechatWithdrawal(id, applicantUserId);
        boolean canConfirm = WithdrawalPayoutStatus.WAITING_USER_CONFIRM.getValue().equals(withdrawal.getPayoutStatus())
            && wechatTransferProperties.isNativeAppConfirmationSupported() && activeWechatTransferProvider().isAvailable();
        return payoutAction(withdrawal, canConfirm ? withdrawal.getWechatPackageInfo() : null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppWithdrawalPayoutActionVO refreshWechatTransfer(Long id, Long applicantUserId) {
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
        String target = closeReason == null ? normalizeWechatPayoutStatus(result.getStatus()) : WithdrawalPayoutStatus.CLOSED.getValue();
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
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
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
            // 驳回（pending→rejected）和取消（approved→cancelled）都需要释放台账回到 settled，
            // 让业务员可以重新发起提现。
            int releasedLedgers = releaseWithdrawalLedgers(id);
            int releasedItems = releaseWithdrawalItems(id);
            if (releasedLedgers + releasedItems == 0) {
                throw new ServiceException("提现未找到可释放的台账分配，操作已回滚");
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
                "content", content == null ? "" : content));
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
        /*
         * 新车尾款和交付已经在业务事务中写入 Outbox，正常与补偿任务都按订单 ID 定点处理。
         * 这里继续保留尚未完成事件化改造的配件、充电、维保、救援和保险兼容补偿，但不能再把新车订单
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
                yield order != null && "new_car".equals(order.getOrderType())
                    && order.getContractSignedTime() != null && order.getFinalPaymentPaidTime() != null
                    && order.getTotalAmount() != null && order.getTotalAmount() > 0
                    && carOrderCommissionBaseAmount(order) > 0
                    && !Boolean.FALSE.equals(order.getCommissionEligible());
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
     * 以便与新车、配件等业务保持统一的角色分佣口径。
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
        Map<String, DistBusinessAttributionSnapshotService.AttributionNode> nodeByLevel =
            attributionSnapshotService.readNodes(snapshot).stream().collect(Collectors.toMap(
                DistBusinessAttributionSnapshotService.AttributionNode::getLevelKey,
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
            DistBusinessAttributionSnapshotService.AttributionNode node = nodeByLevel.get(levelKey);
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
                && Set.of(DistBusinessAttributionSnapshotService.LEVEL_PROVINCE,
                DistBusinessAttributionSnapshotService.LEVEL_CITY,
                DistBusinessAttributionSnapshotService.LEVEL_DISTRICT).contains(levelKey)) {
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
     * 尾款事件首次冻结六级佣金。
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
            // 免费赠车等特殊订单仍允许正常推进交付，但不得创建任何新车分佣台账。
            return;
        }
        long commissionBase = carOrderCommissionBaseAmount(order);
        if (!"new_car".equals(order.getOrderType()) || order.getContractSignedTime() == null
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
            throw new ServiceException("新车佣金规则未启用，订单 " + order.getOrderNo() + " 无法冻结佣金");
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", order.getId());
        boolean hasCommissionLedger = hasSourceLedger("car_order_commission", order.getId());
        if (hasCommissionLedger) {
            // 任意佣金台账一旦生成，就代表该订单已经冻结过计佣口径；事件重放不得按当前规则补层级或改金额。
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
            .map(DistBusinessAttributionSnapshotService.AttributionNode::getBeneficiaryUserId)
            .toList());
        syncBusinessCommission("new_car", "car_order_commission", order.getId(), order.getOrderNo(),
            order.getUserId(), commissionBase, order.getFinalPaymentPaidTime(), rule, commissionUsers,
            STATUS_PENDING, true);
    }

    /** 新车佣金基数剔除订单中已包含的初保保费，牌证、GPS及客户服务费仍属于购车订单口径。 */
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
     * 交付事件只释放尾款阶段已经冻结的佣金，并单独写入交付服务费。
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
        // 交付只记录履约事实，不释放佣金；佣金须在车辆利润项确认后由财务服务释放。

        if (order.getDeliveryBeneficiaryUserId() == null || order.getServiceFee() == null
            || order.getServiceFee() <= 0) {
            return;
        }
        DistUser beneficiary = loadUsers(List.of(order.getDeliveryBeneficiaryUserId()))
            .get(order.getDeliveryBeneficiaryUserId());
        upsertSourceLedger(TYPE_DELIVERY, "new_car", "car_order_service_fee", order.getId(), order.getOrderNo(),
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
     * 计算当前业务规则的版本标识，与 DistBusinessAttributionSnapshotService.resolveRuleVersion 保持一致。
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
            DistBusinessAttributionSnapshotService.LEVEL_PROVINCE,
            DistBusinessAttributionSnapshotService.LEVEL_CITY,
            DistBusinessAttributionSnapshotService.LEVEL_DISTRICT,
            DistBusinessAttributionSnapshotService.LEVEL_STORE,
            DistBusinessAttributionSnapshotService.LEVEL_SALESMAN
        );
    }

    private BigDecimal resolveRate(CommissionLevelRateDTO rates, String levelKey) {
        if (rates == null || levelKey == null) {
            return BigDecimal.ZERO;
        }
        return switch (levelKey) {
            case DistBusinessAttributionSnapshotService.LEVEL_PROVINCE -> rates.getProvinceRate();
            case DistBusinessAttributionSnapshotService.LEVEL_CITY -> rates.getCityRate();
            case DistBusinessAttributionSnapshotService.LEVEL_DISTRICT -> rates.getDistrictRate();
            case DistBusinessAttributionSnapshotService.LEVEL_STORE -> rates.getStoreRate();
            case DistBusinessAttributionSnapshotService.LEVEL_SALESMAN -> rates.getSalesmanRate();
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
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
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
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        if (!Boolean.TRUE.equals(config.getFixedNewCarCommissionEnabled())) {
            return false;
        }
        CarOrder order = carOrderService.getById(orderId);
        if (order == null || config.getFixedNewCarCommissionEnabledFrom() == null || order.getCreateTime() == null) {
            return true;
        }
        LocalDateTime createdTime = LocalDateTime.ofInstant(order.getCreateTime().toInstant(), java.time.ZoneId.systemDefault());
        return !createdTime.isBefore(config.getFixedNewCarCommissionEnabledFrom());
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
