package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ruoyi.server.entity.domain.CarInsuranceProduct;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.CarVehicle;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.CarSalePackage;
import com.ruoyi.server.entity.domain.DistFreeCarRedemption;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.dto.CalculatePriceDto;
import com.ruoyi.server.entity.dto.CreateOrderDTO;
import com.ruoyi.server.entity.dto.OrderPageDTO;
import com.ruoyi.server.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.server.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.server.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderDepositAmountUpdateDTO;
import com.ruoyi.server.entity.dto.OrderFinalFeeSaveDTO;
import com.ruoyi.server.entity.dto.OrderCostSnapshotSaveDTO;
import com.ruoyi.server.entity.dto.OrderContractFeeQuoteDTO;
import com.ruoyi.server.entity.vo.OrderCostSnapshotVO;
import com.ruoyi.server.entity.vo.CalculatePriceVo;
import com.ruoyi.server.entity.vo.DeliveryOwnerPreviewVO;
import com.ruoyi.server.entity.vo.OrderDetailVo;
import com.ruoyi.server.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.server.entity.vo.CarOrderGiftPublicVO;
import com.ruoyi.server.entity.vo.OrderManagePageVo;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.CarOrderCurrentStep;
import com.ruoyi.server.enums.CarVehicleInventoryStatus;
import com.ruoyi.server.enums.CarStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.enums.PaymentBizType;
import com.ruoyi.server.enums.SettlementStatus;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarOrderGiftMapper;
import com.ruoyi.server.mapper.CarInsuranceProductMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarVehicleMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistContractParticipantMapper;
import com.ruoyi.server.mapper.DistFreeCarRedemptionMapper;
import com.ruoyi.server.mapper.OrderDepartmentTaskMapper;
import com.ruoyi.system.mapper.SysDeptMapper;
import com.ruoyi.common.core.domain.entity.SysDept;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;
import com.ruoyi.server.service.CarOrderFlowLogService;
import com.ruoyi.server.service.IDeliveryRuleConfigService;
import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IOrderService;
import com.ruoyi.server.service.IDistDepartmentTaskService;
import com.ruoyi.server.service.ICarSalePackageService;
import com.ruoyi.server.service.PriceCalculateService;
import com.ruoyi.server.service.PurchaseFeeFinalizationService;
import com.ruoyi.server.service.PurchaseOrderFlowGuidanceService;
import com.ruoyi.server.service.SalesLeadService;
import com.ruoyi.server.service.IDistReferralRecordService;
import com.ruoyi.server.service.DistributorEligibilityService;
import com.ruoyi.server.service.IDistStoreEmploymentService;
import com.ruoyi.server.service.OrderPrepaidCommissionService;
import com.ruoyi.server.utils.OrderDepartmentTaskRoundResolver;
import com.ruoyi.server.service.OwnerSalesmanAttributionService;
import com.ruoyi.server.service.OwnerReferralProgramService;
import com.ruoyi.server.service.DistMessageNotifyService;
import com.ruoyi.server.service.SalesmanBusinessNotificationService;
import com.ruoyi.server.service.IUniversalPaymentService;
import com.ruoyi.server.service.VehicleReservationService;
import com.ruoyi.server.service.SysBusinessNoticeBridgeService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements IOrderService
{
    private static final ObjectMapper INTENT_JSON_MAPPER = new ObjectMapper();
    private static final String PAYMENT_TYPE_FULL = "full";
    private static final String PAYMENT_TYPE_LOAN = "loan";
    private static final String PAYMENT_TYPE_FREE_CAR = "free_car";
    private static final int MAX_LOAN_YEARS = 7;

    private final DistOrderMapper distOrderMapper;
    private final SysDeptMapper sysDeptMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final DistContractSignRecordMapper contractSignRecordMapper;
    private final DistContractParticipantMapper contractParticipantMapper;
    private final CarOrderLicenseMapper carOrderLicenseMapper;
    private final DistFreeCarRedemptionMapper freeCarRedemptionMapper;
    private final CarOrderGiftMapper carOrderGiftMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;
    private final CarInsuranceProductMapper carInsuranceProductMapper;
    private final PriceCalculateService priceCalculateService;
    private final ICarSalePackageService carSalePackageService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final SalesLeadService salesLeadService;
    private final IBusinessOutboxService outboxService;
    private final PurchaseFeeFinalizationService purchaseFeeFinalizationService;
    private final PurchaseOrderFlowGuidanceService purchaseOrderFlowGuidanceService;
    private final IDistReferralRecordService distReferralRecordService;
    private final DistributorEligibilityService distributorEligibilityService;
    private final OrderDepartmentTaskMapper orderDepartmentTaskMapper;
    private final IDistStoreEmploymentService storeEmploymentService;
    private final OrderPrepaidCommissionService orderPrepaidCommissionService;
    private final SalesmanBusinessNotificationService salesmanBusinessNotificationService;
    private final DistMessageNotifyService distMessageNotifyService;
    private final IUniversalPaymentService universalPaymentService;
    private final SysBusinessNoticeBridgeService businessNoticeBridgeService;
    private final OwnerReferralProgramService ownerReferralProgramService;
    private final CarOrderFlowLogService carOrderFlowLogService;
    private VehicleReservationService vehicleReservationService;

    private IDistDepartmentTaskService departmentTaskService;

    @org.springframework.beans.factory.annotation.Autowired
    void setVehicleReservationService(VehicleReservationService vehicleReservationService) {
        this.vehicleReservationService = vehicleReservationService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setDepartmentTaskService(@Lazy IDistDepartmentTaskService departmentTaskService) {
        this.departmentTaskService = departmentTaskService;
    }


    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVo createOrder(Long distUserId, CreateOrderDTO dto)
    {
        if (distUserId == null) {
            throw new ServiceException("当前用户未登录");
        }
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            throw new ServiceException("当前用户不存在");
        }
        if (!StringUtils.hasText(dto.getClientRequestId())) {
            throw new ServiceException("下单幂等键不能为空");
        }

        String paymentType = resolvePaymentType(dto);
        validatePaymentParams(dto, paymentType);
        Long customerUserId = resolveCustomerUserId(distUserId, currentUser);
        String clientRequestId = dto.getClientRequestId().trim();
        CarOrder replayed = findIdempotentOrder(distUserId, clientRequestId);
        if (replayed != null) {
            assertSameCreateIntent(replayed, dto, paymentType);
            return buildOrderDetailVo(replayed);
        }
        CarInsuranceProduct insuranceProduct = resolveEnabledInsuranceProduct(dto.getInsuranceProductId());
        List<JsonNode> selectedInsuranceCoverageItems = resolveSelectedInsuranceCoverageItems(
            insuranceProduct, dto.getInsuranceCoverageItemIds());
        CarVariant selectedVariant = carVariantMapper.selectById(dto.getVariantId());
        if (selectedVariant == null) {
            throw new ServiceException("所选车型配置不存在");
        }
        CarModel selectedModel = carModelMapper.selectById(selectedVariant.getModelId());
        boolean freeCarOrder = PAYMENT_TYPE_FREE_CAR.equals(paymentType);
        if (selectedModel == null || !Boolean.TRUE.equals(selectedModel.getIsActive())) {
            throw new ServiceException("所选车型不存在或已下架");
        }
        if (freeCarOrder && !List.of(CarStatus.NEW, CarStatus.USED).contains(selectedModel.getStatus())) {
            throw new ServiceException("免费车资格只支持购买新车或二手车，不支持以租代购");
        }
        DistFreeCarRedemption freeCarQualification = freeCarOrder
            ? ownerReferralProgramService.lockQualifiedForOrder(
                distUserId, dto.getFreeCarRedemptionId(), dto.getStoreId())
            : null;
        CalculatePriceVo priceVo = buildPriceVo(dto, paymentType);
        assertAvailableSelection(dto, freeCarOrder);
        CarSalePackage selectedPackage = dto.getPackageId() == null ? null
            : carSalePackageService.getAvailablePackage(dto.getPackageId(), dto.getVariantId());
        FreeCarAmounts freeCarAmounts = calculateFreeCarAmounts(
            freeCarQualification, selectedVariant, priceVo);

        CarOrder order = new CarOrder();
        order.setOrderNo(generateOrderNo());
        order.setClientRequestId(clientRequestId);
        order.setUserId(distUserId);
        order.setCustomerUserId(customerUserId);
        order.setReferrerUserId(freeCarOrder ? null : resolveEligibleReferrerId(currentUser.getReferrerId()));
        order.setStoreId(dto.getStoreId());
        order.setFreeCarRedemptionId(freeCarQualification == null ? null : freeCarQualification.getId());
        order.setOrderType(CarStatus.USED.equals(selectedModel.getStatus()) ? "used_car" : "new_car");
        order.setPaymentType(PaymentType.fromValue(paymentType));
        order.setOrderStatus(CarOrderStatus.PENDING);
        order.setCommissionStatus(SettlementStatus.UNSETTLED);
        order.setCommissionEligible(!freeCarOrder);
        order.setCommissionExclusionReason(freeCarOrder
            ? OwnerReferralProgramService.FREE_CAR_EXCLUSION : null);
        order.setServiceFee(0L);
        order.setServiceFeeStatus(SettlementStatus.UNSETTLED);
        order.setTotalAmount(freeCarAmounts.landingTotalCents());
        // 定金由后台结合订单实际情况确认。车主下单后只能等待确认，不能按历史固定金额发起支付。
        order.setDepositAmountCents(null);
        order.setPurchaseStage(freeCarOrder ? "wait_contract_signing" : "wait_deposit_confirmation");
        order.setCreateBy(resolveCreateBy(currentUser));

        int rows;
        try {
            rows = distOrderMapper.insert(order);
        } catch (DuplicateKeyException exception) {
            CarOrder concurrentReplay = findIdempotentOrder(distUserId, clientRequestId);
            if (concurrentReplay != null) {
                assertSameCreateIntent(concurrentReplay, dto, paymentType);
                return buildOrderDetailVo(concurrentReplay);
            }
            throw exception;
        }
        if (rows != 1) {
            throw new ServiceException("创建订单失败");
        }
        if (freeCarQualification != null) {
            ownerReferralProgramService.bindOrder(freeCarQualification.getId(), order.getId());
        }

        CarOrderInfo info = new CarOrderInfo();
        info.setOrderId(order.getId());
        info.setVariantId(dto.getVariantId());
        info.setPackageId(selectedPackage == null ? null : selectedPackage.getId());
        info.setPackageName(selectedPackage == null ? null : selectedPackage.getPackageName());
        info.setPackageAdjustmentCents(selectedPackage == null ? 0L : selectedPackage.getPriceAdjustmentCents());
        info.setBaseVehiclePriceCents(centsValue(selectedVariant.getPriceCents()));
        info.setFreeCarSubsidyCapCents(freeCarAmounts.subsidyCapCents());
        info.setFreeCarSubsidyAppliedCents(freeCarAmounts.subsidyAppliedCents());
        info.setFreeCarVehicleSelfPayCents(freeCarAmounts.vehicleSelfPayCents());
        info.setPackageContent(selectedPackage == null ? null : selectedPackage.getPackageContent());
        // 下单仅冻结车型、颜色和门店意向；实车在合同、款项和部门前置条件满足后再分配。
        info.setVehicleId(null);
        info.setVin(null);
        info.setVehicleColor(dto.getVehicleColor().trim());
        // 质保规则在下单时固化到订单车辆档案，避免后续车型配置调整影响已售车辆。
        info.setWarrantyYears(selectedVariant.getWarrantyYears());
        info.setWarrantyScope(selectedVariant.getWarrantyScope());
        info.setDownPaymentRatio(priceVo.getDownPaymentRatio());
        info.setLoanYears(priceVo.getLoanYears());
        info.setCarPriceCents(priceVo.getCarPriceCents());
        // 成本随订单冻结，后续修改车型成本只影响新订单；财务修正留在订单利润台账中。
        // 成本模板缺失必须冻结为 null，而不是按 0 元处理；否则会把未知成本错误展示为利润。
        info.setVehicleCostCents(selectedVariant.getVehicleCostCents());
        info.setLicenseCostCents(selectedVariant.getLicenseCostCents());
        info.setGpsCostCents(selectedVariant.getGpsCostCents());
        info.setCustomerServiceCostCents(selectedVariant.getCustomerServiceCostCents());
        info.setInsuranceCostCents(selectedVariant.getInsuranceCostCents());
        info.setCostSnapshotComplete(selectedVariant.getVehicleCostCents() != null
            && selectedVariant.getLicenseCostCents() != null
            && selectedVariant.getGpsCostCents() != null
            && selectedVariant.getCustomerServiceCostCents() != null
            && selectedVariant.getInsuranceCostCents() != null);
        info.setOrderTaxCents(0L);
        // 旧字段继续保存购车需自付合计；新字段把车辆首付和需自付合计拆开，避免客户端误用。
        info.setDownPaymentCents(freeCarAmounts.customerPayableCents());
        info.setVehicleDownPaymentCents(freeCarOrder
            ? freeCarAmounts.vehicleSelfPayCents() : priceVo.getVehicleDownPaymentCents());
        info.setUpfrontPaymentCents(freeCarAmounts.customerPayableCents());
        info.setLoanAmountCents(freeCarOrder ? 0L : priceVo.getFinancedPrincipalCents());
        info.setMonthlyPaymentCents(freeCarOrder ? 0L : priceVo.getMonthlyPaymentCents());
        info.setTotalCents(freeCarAmounts.landingTotalCents());
        info.setQuotedPurchaseTaxCents(priceVo.getPurchaseTaxCents());
        info.setQuotedInsuranceCents(priceVo.getInsuranceCents());
        info.setQuotedLicenseFeeCents(priceVo.getLicenseServiceFeeCents());
        info.setQuoteRuleVersion(priceVo.getTaxRuleVersion() + "+" + priceVo.getInsuranceRuleVersion());
        info.setInsurancePlanSnapshotJson(insurancePlanSnapshot(priceVo, insuranceProduct, selectedInsuranceCoverageItems));
        // 新订单的客户服务费和 GPS 费默认均为 0 元，但五项费用仍须经后台确认后才能付款。
        info.setCustomerServiceFeeCents(0L);
        info.setGpsFeeCents(0L);
        info.setFeeRevision(0L);
        info.setFeeAdjustmentStatus(PurchaseFeeFinalizationService.STATUS_COLLECTING);
        // 数据库默认版本 1 只服务于存量订单；新订单显式进入签前报价流程。
        info.setContractFeeFlowVersion(2);
        info.setContractFeeRevision(0L);
        info.setContractFeeStatus("pending_claim");

        rows = carOrderInfoMapper.insert(info);
        if (rows != 1) {
            throw new ServiceException("保存算价信息失败");
        }

        // 首次购车时即写入车主长期业务员归属：业务员推荐来源永久锁定，普通购车来源可被更新购车订单刷新。
        // 这里不替换新车自身既有的六级收益快照口径，只为后续配件、售后和充电订单准备统一归属来源。
        if (!freeCarOrder) {
            captureCarOrderAttribution(order, customerUserId);
        }
        outboxService.append(
            "car_order", order.getId(), "CAR_ORDER_CREATED", "CAR_ORDER_CREATED:" + order.getId(),
            java.util.Map.of("orderId", order.getId(), "orderNo", order.getOrderNo(),
                "buyerUserId", customerUserId, "purchaseMode", paymentType)
        );
        if (!freeCarOrder) {
            appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_CREATED_NOTIFICATION,
                order.getId(), "created", null);
        }
//         业务员下单提成以创建订单时的代理链为准，避免后续调岗或上级关系调整改变受益人。
//        orderPrepaidCommissionService.creditSalesmanPrepaidCommission(order, chain);

        // 订单和线索在同一事务中同步，确保业务员看到已下单客户时必然能追溯到真实订单。
        salesLeadService.syncOrderedLead(order, currentUser);
        if (!freeCarOrder) {
            ensureReferralRecord(order, currentUser);
        }

        // 订单和订单快照均在当前事务内刚完成持久化，直接组装白名单响应，避免控制器再次回查实体后再转换。
        return buildOrderDetailVo(order, info);
    }

    private CarOrder findIdempotentOrder(Long ownerUserId, String clientRequestId) {
        return distOrderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getUserId, ownerUserId)
            .eq(CarOrder::getClientRequestId, clientRequestId)
            .last("LIMIT 1 FOR UPDATE"), false);
    }

    /**
     * 同一个幂等键只能表示同一份购买意图；若客户端错误复用键，明确拒绝而不是静默返回错单。
     */
    private void assertSameCreateIntent(CarOrder existing, CreateOrderDTO dto, String paymentType) {
        CarOrderInfo info = carOrderInfoMapper.selectById(existing.getId());
        boolean same = info != null
            && Objects.equals(existing.getStoreId(), dto.getStoreId())
            && Objects.equals(existing.getPaymentType(), PaymentType.fromValue(paymentType))
            && Objects.equals(existing.getFreeCarRedemptionId(), dto.getFreeCarRedemptionId())
            && Objects.equals(info.getVariantId(), dto.getVariantId())
            && Objects.equals(info.getPackageId(), dto.getPackageId())
            && Objects.equals(info.getVehicleColor(), dto.getVehicleColor() == null
                ? null : dto.getVehicleColor().trim())
            && Objects.equals(integerValue(info.getDownPaymentRatio()), normalizedDownPaymentRatio(dto, paymentType))
            && Objects.equals(integerValue(info.getLoanYears()), normalizedLoanYears(dto, paymentType))
            && isSameInsuranceIntent(info.getInsurancePlanSnapshotJson(), dto);
        if (!same) {
            throw new ServiceException("下单幂等键已被另一份购车意图使用，请刷新页面后重试");
        }
    }

    /**
     * 幂等重放比较用户选择本身，而不重新计算当前报价。即使报价规则在首次下单后更新，
     * 相同请求仍返回原订单；只有贷款或保险选择真实变化时才拒绝复用旧幂等键。
     */
    private boolean isSameInsuranceIntent(String snapshotJson, CreateOrderDTO dto) {
        if (!StringUtils.hasText(snapshotJson)) {
            return false;
        }
        try {
            JsonNode snapshot = INTENT_JSON_MAPPER.readTree(snapshotJson);
            Set<String> actualAdditional = new LinkedHashSet<>();
            snapshot.path("additionalCoverages").forEach(item ->
                actualAdditional.add(normalizeIntentText(item.asText(), "")));
            Set<String> expectedAdditional = dto.getAdditionalCoverages() == null
                ? Collections.emptySet()
                : dto.getAdditionalCoverages().stream()
                    .map(value -> normalizeIntentText(value, ""))
                    .filter(StringUtils::hasText)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            Set<Long> actualCoverageItemIds = new LinkedHashSet<>();
            snapshot.path("selectedCoverageItemIds").forEach(item -> {
                if (item.canConvertToLong()) {
                    actualCoverageItemIds.add(item.longValue());
                }
            });
            Set<Long> expectedCoverageItemIds = dto.getInsuranceCoverageItemIds() == null
                ? Collections.emptySet()
                : new LinkedHashSet<>(dto.getInsuranceCoverageItemIds());
            return Objects.equals(snapshot.path("thirdPartyCoverage").asText(),
                    normalizeIntentText(dto.getThirdPartyCoverage(), "million_200"))
                && Objects.equals(snapshot.path("seatCoverage").asText(),
                    normalizeIntentText(dto.getSeatCoverage(), "per_seat_10_thousand"))
                && Objects.equals(actualAdditional, expectedAdditional)
                && Objects.equals(actualCoverageItemIds, expectedCoverageItemIds)
                && Objects.equals(snapshot.path("insuranceProduct").path("id").isNumber()
                    ? snapshot.path("insuranceProduct").path("id").longValue() : null, dto.getInsuranceProductId());
        } catch (Exception exception) {
            // 历史快照损坏时不能静默返回金额或保障方案不一致的旧订单。
            return false;
        }
    }

    private Integer normalizedDownPaymentRatio(CreateOrderDTO dto, String paymentType) {
        return isNonLoanPayment(paymentType) ? 0 : dto.getDownPaymentRatio();
    }

    private Integer normalizedLoanYears(CreateOrderDTO dto, String paymentType) {
        return isNonLoanPayment(paymentType) ? 0 : dto.getLoanYears();
    }

    private boolean isNonLoanPayment(String paymentType) {
        return PAYMENT_TYPE_FULL.equals(paymentType) || PAYMENT_TYPE_FREE_CAR.equals(paymentType);
    }

    private Integer integerValue(Integer value) {
        return value == null ? 0 : value;
    }

    private String normalizeIntentText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 下单门店只承担提车、订单可见性和收益归属，不再限定实车当前仓位。这里分别校验正常门店和
     * 全国同配置同颜色库存，但不锁定具体 VIN；后续配车时库存可能已被其他订单使用，届时允许等待补货重试。
     */
    private void assertAvailableSelection(CreateOrderDTO dto, boolean freeCarOrder) {
        DistStore store = distStoreService.getById(dto.getStoreId());
        if (store == null || !"0".equals(store.getStatus())
            || !"signed".equalsIgnoreCase(store.getContractStatus())) {
            throw new ServiceException("所选提车门店未完成合作签约或已停用，请重新选择");
        }
        long available = freeCarOrder
            ? carVehicleMapper.countStoreAvailableByColor(
                dto.getVariantId(), dto.getStoreId(), dto.getVehicleColor().trim())
            : carVehicleMapper.countGlobalAvailableByColor(
                dto.getVariantId(), dto.getVehicleColor().trim());
        if (available <= 0L) {
            throw new ServiceException(freeCarOrder
                ? "核销门店当前无法承接该配置和颜色，请重新选择"
                : "全国当前没有该配置和颜色的可售车辆，请重新选择颜色");
        }
    }

    /**
     * 推荐关系在下单时冻结为订单推荐记录，后续奖励不能再读取用户当前上级关系。
     */
    private void ensureReferralRecord(CarOrder order, DistUser buyer) {
        if (order.getReferrerUserId() == null) {
            return;
        }
        DistReferralRecord existing = distReferralRecordService.getOne(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getOrderId, order.getId())
                .last("LIMIT 1"), false);
        if (existing != null) {
            return;
        }
        DistReferralRecord record = new DistReferralRecord();
        record.setBusinessNo("REF-CAR-" + order.getOrderNo());
        record.setReferrerId(order.getReferrerUserId());
        DistUser referrer = distUserService.getById(order.getReferrerUserId());
        String referrerRole = referralRoleCode(referrer);
        // 推荐奖励和订单归属都必须冻结推荐人当时的角色，不能在交付或结算时回读当前角色。
        record.setReferrerRoleSnapshot(referrerRole);
        record.setReferralChannel(referralChannel(referrerRole));
        // 推荐码属于推广人而不是下单车主；此处与推荐人 ID 一并冻结，避免后续换绑污染奖励归属。
        record.setPromotionCode(referrer == null ? null : referrer.getPromotionCode());
        // 直推收益归属推广发生时的来源门店，不能使用客户最终购车门店。
        record.setReferrerStoreId(referrer == null ? null : referrer.getStoreId());
        record.setQualificationOrderId(distributorEligibilityService.qualificationSourceOrderId(order.getReferrerUserId()));
        // referrerUserId 已在创建订单时通过 canPromote 校验；此处把资格和金额一起冻结，避免数据库
        // 的历史 DEFAULT 0 被事件消费者误认为“管理员明确配置为 0”，也避免后续调价倒灌历史订单。
        OwnerReferralRewardRuleVO rewardRule = deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule();
        long orderRewardCents = rewardRule.getReferralOrderRewardCents();
        long deliveryRewardCents = rewardRule.getReferralDeliveryRewardCents();
        record.setRewardEligibleAtOrder(true);
        record.setBindUserId(order.getCustomerUserId());
        record.setBindTime(LocalDateTime.now());
        record.setReferralType("car");
        record.setRefereeUserId(order.getCustomerUserId());
        record.setRefereeName(resolveUserDisplayName(buyer));
        record.setRefereePhone(buyer.getPhone());
        record.setOrderId(order.getId());
        record.setOrderNo(order.getOrderNo());
        record.setStatus("ordered");
        record.setSettleStatus("pending");
        record.setOrderBonusPaid(0);
        record.setDeliveryBonusPaid(0);
        record.setBonusPaid(0);
        record.setMilestoneCounted(0);
        ObjectNode ruleSnapshot = INTENT_JSON_MAPPER.createObjectNode();
        ruleSnapshot.put("source", "order_attribution");
        ruleSnapshot.put("version", "referral_v1");
        ruleSnapshot.put("rewardEligibleAtOrder", true);
        ruleSnapshot.put("orderRewardCents", orderRewardCents);
        ruleSnapshot.put("deliveryRewardCents", deliveryRewardCents);
        record.setRuleSnapshot(ruleSnapshot.toString());
        record.setCreateBy(order.getCreateBy());
        distReferralRecordService.save(record);
    }

    /**
     * 代理/门店自主拓客订单必须写入独立归属快照：推广人拿个人直推奖，履约门店和区域仍按
     * 订单门店结算，且不再把该订单伪装为业务员成交单。
     */
    private void captureCarOrderAttribution(CarOrder order, Long customerUserId) {
        DistUser referrer = order.getReferrerUserId() == null ? null : distUserService.getById(order.getReferrerUserId());
        String referrerRole = referralRoleCode(referrer);
        String channel = referralChannel(referrerRole);
        if (IDistBusinessAttributionSnapshotService.MODE_AGENT_DIRECT.equals(channel)
            || IDistBusinessAttributionSnapshotService.MODE_STORE_DIRECT.equals(channel)) {
            attributionSnapshotService.captureIndependentDirectAttribution(
                order.getOrderType(), "car_order_commission", order.getId(), order.getOrderNo(),
                customerUserId, order.getStoreId(), order.getReferrerUserId(), referrerRole, channel);
            return;
        }
        OwnerSalesmanAttributionService.ResolvedAttribution ownerAttribution =
            attributionSnapshotService.findOwnerSalesmanAttribution(customerUserId);
        // 车主历史业务员归属门店可能与本次选择的提车门店不同；订单收益快照必须冻结本次履约门店。
        attributionSnapshotService.captureOwnerAttribution(
            order.getOrderType(), "car_order_commission", order.getId(), order.getOrderNo(),
            customerUserId, ownerAttribution, order.getStoreId());
        if (order.getReferrerUserId() != null) {
            attributionSnapshotService.tagDirectPromoter("car_order_commission", order.getId(),
                order.getReferrerUserId(), referrerRole, channel);
        }
    }

    private String referralRoleCode(DistUser referrer) {
        return referrer == null || referrer.getRoleType() == null
            ? DistUserRoleType.OWNER.getCode() : referrer.getRoleType().getCode();
    }

    private String referralChannel(String roleCode) {
        if (DistUserRoleType.STORE.getCode().equals(roleCode)) {
            return IDistBusinessAttributionSnapshotService.MODE_STORE_DIRECT;
        }
        if (DistUserRoleType.DISTRICT_AGENT.getCode().equals(roleCode)
            || DistUserRoleType.CITY_AGENT.getCode().equals(roleCode)
            || DistUserRoleType.PROVINCE_AGENT.getCode().equals(roleCode)) {
            return IDistBusinessAttributionSnapshotService.MODE_AGENT_DIRECT;
        }
        if (DistUserRoleType.SALESMAN.getCode().equals(roleCode)) {
            return IDistBusinessAttributionSnapshotService.MODE_SALESMAN_DIRECT;
        }
        return IDistBusinessAttributionSnapshotService.MODE_OWNER_DIRECT;
    }

    private Long resolveEligibleReferrerId(Long referrerUserId) {
        return referrerUserId != null && distributorEligibilityService.canPromote(referrerUserId)
            ? referrerUserId : null;
    }

    private CarInsuranceProduct resolveEnabledInsuranceProduct(Long insuranceProductId) {
        if (insuranceProductId == null) {
            return null;
        }
        CarInsuranceProduct product = carInsuranceProductMapper.selectById(insuranceProductId);
        if (product == null || !"enabled".equals(product.getStatus())) {
            throw new ServiceException("所选保险方案不存在或已停用，请重新选择");
        }
        return product;
    }

    /**
     * 基本险由后台产品配置强制纳入；客户端传入的 ID 只能从该产品的非基本险中增选。
     * 这样既兼容 App 未传可选项的旧版本，也避免客户端伪造不存在或属于其他产品的保障项。
     */
    private List<JsonNode> resolveSelectedInsuranceCoverageItems(CarInsuranceProduct insuranceProduct,
                                                                   List<Long> requestedCoverageItemIds) {
        if (insuranceProduct == null) {
            if (requestedCoverageItemIds != null && !requestedCoverageItemIds.isEmpty()) {
                throw new ServiceException("未选择保险方案时不能提交保障项目");
            }
            return Collections.emptyList();
        }
        Set<Long> requestedIds = new LinkedHashSet<>();
        if (requestedCoverageItemIds != null) {
            for (Long coverageItemId : requestedCoverageItemIds) {
                if (coverageItemId == null || !requestedIds.add(coverageItemId)) {
                    throw new ServiceException("保险保障项目不能为空且不能重复选择");
                }
            }
        }
        try {
            JsonNode config = INTENT_JSON_MAPPER.readTree(insuranceProduct.getCoverageConfigJson());
            if (config == null || !config.isArray()) {
                throw new ServiceException("所选保险方案的保障项配置异常，请重新选择");
            }
            Set<Long> availableIds = new LinkedHashSet<>();
            List<JsonNode> selectedItems = new ArrayList<>();
            for (JsonNode item : config) {
                if (!item.isObject()) {
                    throw new ServiceException("所选保险方案的保障项配置异常，请重新选择");
                }
                JsonNode idNode = item.path("coverageItemId");
                Long coverageItemId = idNode.canConvertToLong() ? idNode.longValue() : null;
                if (coverageItemId != null) {
                    availableIds.add(coverageItemId);
                }
                // basicDefault 是产品配置的业务口径，不能由 App 请求参数覆盖或取消。
                if (item.path("basicDefault").asBoolean(false)
                    || (coverageItemId != null && requestedIds.contains(coverageItemId))) {
                    selectedItems.add(item.deepCopy());
                }
            }
            if (!availableIds.containsAll(requestedIds)) {
                throw new ServiceException("所选保障项目不属于当前保险方案，请重新选择");
            }
            return selectedItems;
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("所选保险方案的保障项配置异常，请重新选择");
        }
    }

    /**
     * 订单只冻结用户实际下单的保障项：基本险始终存在，未选择的非基本险不会写入快照。
     * 这份快照独立于后台后续的产品维护，保险部门可据此复原客户下单时确认的方案。
     */
    private String insurancePlanSnapshot(CalculatePriceVo price, CarInsuranceProduct insuranceProduct,
                                         List<JsonNode> selectedInsuranceCoverageItems) {
        ObjectNode snapshot = INTENT_JSON_MAPPER.createObjectNode();
        snapshot.put("thirdPartyCoverage", price.getThirdPartyCoverage());
        snapshot.put("seatCoverage", price.getSeatCoverage());
        ArrayNode additionalCoverages = snapshot.putArray("additionalCoverages");
        if (price.getAdditionalCoverages() != null) {
            price.getAdditionalCoverages().forEach(additionalCoverages::add);
        }
        snapshot.put("quotedPremiumCents", price.getInsuranceCents());
        snapshot.put("ruleVersion", price.getInsuranceRuleVersion());
        if (insuranceProduct != null) {
            ObjectNode selectedProduct = snapshot.putObject("insuranceProduct");
            selectedProduct.put("id", insuranceProduct.getId());
            selectedProduct.put("insurerName", insuranceProduct.getInsurerName());
            selectedProduct.put("productName", insuranceProduct.getProductName());
            selectedProduct.put("insuranceType", insuranceProduct.getInsuranceType());
            selectedProduct.put("coverageContent", insuranceProduct.getCoverageContent());
            selectedProduct.put("deductibleClause", insuranceProduct.getDeductibleClause());
            selectedProduct.put("suggestedPremiumCents", insuranceProduct.getSuggestedPremiumCents());
            ArrayNode selectedCoverages = selectedProduct.putArray("coverageItems");
            ArrayNode selectedCoverageItemIds = snapshot.putArray("selectedCoverageItemIds");
            for (JsonNode item : selectedInsuranceCoverageItems) {
                selectedCoverages.add(item);
                JsonNode coverageItemId = item.path("coverageItemId");
                if (coverageItemId.canConvertToLong()) {
                    selectedCoverageItemIds.add(coverageItemId.longValue());
                }
            }
        }
        try {
            return INTENT_JSON_MAPPER.writeValueAsString(snapshot);
        } catch (Exception exception) {
            throw new ServiceException("保存保险方案快照失败");
        }
    }

    private CarVehicle lockAvailableVehicle(Long variantId, Long preferredStoreId, String vehicleColor,
                                            Long orderId, boolean requireSelectedStore) {
        CarVehicle vehicle = carVehicleMapper.selectFirstAvailableForUpdate(
            variantId,
            preferredStoreId,
            vehicleColor == null ? null : vehicleColor.trim()
        );
        if (vehicle == null) {
            throw new ServiceException("全国当前没有该配置和颜色的可售车辆，请等待补货后重试");
        }
        if (requireSelectedStore && !Objects.equals(vehicle.getStoreId(), preferredStoreId)) {
            throw new ServiceException("免费车核销门店当前没有该配置和颜色的可售车辆，请等待补货后重试");
        }

        vehicle.setInventoryStatus(CarVehicleInventoryStatus.LOCKED);
        vehicle.setLockedOrderId(orderId);
        vehicle.setLockedTime(LocalDateTime.now());
        int rows = carVehicleMapper.updateById(vehicle);
        if (rows != 1) {
            throw new ServiceException("锁定车辆失败，请稍后重试");
        }
        return vehicle;
    }

    @Override
    @Transactional
    public void allocateVehicle(Long id) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        assertCurrentHandler(order);
        if (order.getContractSignedTime() == null
            || (!PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getDepositPaidTime() == null)) {
            throw new ServiceException("综合合同生效且订单付款前置条件满足后才能分配实车");
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(id);
        if (info == null) {
            throw new ServiceException("订单价格快照不存在");
        }
        if (info.getVehicleId() != null) {
            if (vehicleReservationService != null) {
                String status = vehicleReservationService.getOrderVehicleStatus(id);
                if (CarVehicleInventoryStatus.RESERVED.getCode().equals(status)) {
                    vehicleReservationService.promoteReservedToLocked(id, LocalDateTime.now());
                } else if (!CarVehicleInventoryStatus.LOCKED.getCode().equals(status)) {
                    throw new ServiceException("订单绑定实车未处于有效预占或锁定状态，不能同步车辆分配");
                }
            }
            appendVehicleAllocatedEvent(order, info.getVehicleId());
            if (departmentTaskService != null) {
                departmentTaskService.markVehicleAllocated(id, info.getVehicleId());
            }
            return;
        }
        /*
         * 新流程的兼容接口也必须经过统一预占状态机：即使后台先点击“配车”，
         * 也只能先 RESERVED 再 LOCKED，不能绕过订单快照与车辆所有权条件直接改库存。
         * vehicleReservationService 未装配仅用于历史单元测试/旧部署兼容，生产环境由 Spring 必然注入。
         */
        if (vehicleReservationService != null) {
            CarVehicle reserved = vehicleReservationService.reserveForOrder(id,
                PaymentType.FREE_CAR.equals(order.getPaymentType()));
            vehicleReservationService.promoteReservedToLocked(id, LocalDateTime.now());
            appendVehicleAllocatedEvent(order, reserved.getId());
            if (departmentTaskService != null) {
                departmentTaskService.markVehicleAllocated(id, reserved.getId());
            }
            return;
        }
        CarVehicle vehicle = lockAvailableVehicle(info.getVariantId(), order.getStoreId(), info.getVehicleColor(),
            order.getId(), PaymentType.FREE_CAR.equals(order.getPaymentType()));
        /*
         * 两个经办请求可能在读取快照时都看到 vehicle_id 为空，并分别锁到不同实车。
         * 订单快照必须以 vehicle_id 仍为空作为最终裁决；后到事务失败后会整体回滚，
         * 其刚写入的实车锁定也随事务释放，不会遗留同一订单锁住两辆车。
         */
        if (carOrderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, info.getOrderId())
            .isNull(CarOrderInfo::getVehicleId)
            .set(CarOrderInfo::getVehicleId, vehicle.getId())
            .set(CarOrderInfo::getVin, vehicle.getVin())
            .set(CarOrderInfo::getVehicleColor, vehicle.getVehicleColor())) != 1) {
            throw new ServiceException("订单已由其他请求分配实车，请刷新后重试");
        }
        appendVehicleAllocatedEvent(order, vehicle.getId());
        if (departmentTaskService != null) {
            departmentTaskService.markVehicleAllocated(id, vehicle.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseVehicleReservation(Long id, String reason) {
        CarOrder order = distOrderMapper.selectByIdForUpdate(id);
        if (order == null) throw new ServiceException("订单不存在");
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        assertCurrentHandler(order);
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("已交付订单不能释放车辆");
        }
        // 合同签署后已经形成双方合同事实，不能再通过普通释放入口直接退款、取消订单。
        // 如确需终止，应先完成合同终止/退款审批，再由专门流程处理车辆和资金台账。
        if (order.getContractSignedTime() != null) {
            throw new ServiceException("购车合同已签署，不能直接释放车辆");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            if (order.getDepositPaidTime() != null) {
                throw new ServiceException("已取消订单仍存在已付定金，须先完成退款后才能释放车辆");
            }
            if (vehicleReservationService != null) {
                vehicleReservationService.releaseForOrder(id, reason);
            }
            return;
        }
        if (order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("已支付尾款订单不能通过车辆释放入口取消");
        }
        String normalizedReason = reason == null || reason.isBlank() ? "后台释放车辆并取消订单" : reason.trim();
        if (order.getDepositPaidTime() != null) {
            universalPaymentService.refundCarDepositForOrder(id, normalizedReason);
        } else {
            universalPaymentService.closePendingPaymentInTransaction(
                PaymentBizType.CAR_DEPOSIT, id, "ORDER_VEHICLE_RELEASED");
        }
        if (vehicleReservationService != null) {
            vehicleReservationService.releaseForOrder(id, normalizedReason);
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, id)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getCancelledTime, LocalDateTime.now())
            .set(CarOrder::getPurchaseStage, "cancelled")
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, "vehicle-release"));
        if (rows != 1) throw new ServiceException("订单状态已变化，请刷新后重试");
    }

    /**
     * 正常订单在合同签署事件中自动确认已锁定的预占实车；此入口用于历史订单或库存异常后的人工补偿。
     * 部门任务仍由 Outbox 消费推进，避免定时线程伪造登录上下文；幂等键按订单固定，重复操作不会重复分配。
     */
    private void appendVehicleAllocatedEvent(CarOrder order, Long vehicleId) {
        outboxService.append(
            "car_order", order.getId(), "VEHICLE_ALLOCATED", "VEHICLE_ALLOCATED:" + order.getId(),
            java.util.Map.of("orderId", order.getId(), "orderNo", order.getOrderNo(),
                "vehicleId", vehicleId));
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_VEHICLE_ALLOCATED_NOTIFICATION,
            order.getId(), String.valueOf(vehicleId), null);
        if (order.getFinalPaymentPaidTime() != null) {
            appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION,
                order.getId(), String.valueOf(vehicleId), null);
        }
    }

    @Override
    public IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO)
    {
        int pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
        Page<OrderManagePageVo> page = new Page<>(pageNum, pageSize);
        DepartmentTaskScopePolicy.Scope departmentScope = resolveDepartmentScope();
        IPage<OrderManagePageVo> result = distOrderMapper.selectPageWithCustomer(
            page, pageDTO, null, null, departmentScope);
        for (OrderManagePageVo record : result.getRecords()) {
            boolean canceled = "canceled".equalsIgnoreCase(record.getOrderStatus())
                || "cancelled".equalsIgnoreCase(record.getOrderStatus());
            record.setReadOnly(canceled);
            record.setCanCancel(!canceled && record.getContractSignedTime() == null
                && record.getDeliveredTime() == null);
            fillDeliveryOwnerPreview(record);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void hideAdminOrder(Long id) {
        updateAdminVisibility(id, "0", "1");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreAdminOrder(Long id) {
        updateAdminVisibility(id, "1", "0");
    }

    /**
     * 购车订单后台可见性与交易状态分离。只有终态订单允许整理出后台默认列表，
     * 更新带上旧值条件，避免并发点击把隐藏或恢复操作重复执行。
     */
    private void updateAdminVisibility(Long id, String expected, String target) {
        if (id == null) {
            throw new ServiceException("订单不存在");
        }
        CarOrder order = distOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order, "order:edit");
        CarOrderStatus status = order.getOrderStatus();
        if (status != CarOrderStatus.COMPLETED && status != CarOrderStatus.CANCELED) {
            throw new ServiceException("仅已完成或已取消的订单可隐藏");
        }
        if (!expected.equals(order.getAdminDeleted())) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }
        int updated = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, id)
            .eq(CarOrder::getAdminDeleted, expected)
            .set(CarOrder::getAdminDeleted, target)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (updated != 1) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }
    }

    @Override
    public IPage<OrderDetailVo> listAppOrders(Long distUserId, Integer pageNum, Integer pageSize) {
        if (distUserId == null) {
            throw new ServiceException("请先登录");
        }
        int resolvedPageNum = PageUtils.normalizePageNum(pageNum);
        int resolvedPageSize = PageUtils.normalizePageSize(pageSize, 10, 50);
        Page<CarOrder> page = new Page<>(resolvedPageNum, resolvedPageSize);
        IPage<CarOrder> orderPage = distOrderMapper.selectPage(page, new LambdaQueryWrapper<CarOrder>()
            .and(wrapper -> wrapper.eq(CarOrder::getUserId, distUserId)
                .or()
                .eq(CarOrder::getCustomerUserId, distUserId))
            .orderByDesc(CarOrder::getCreateTime));

        Page<OrderDetailVo> result = new Page<>(orderPage.getCurrent(), orderPage.getSize(), orderPage.getTotal());
        result.setRecords(orderPage.getRecords().stream().map(this::buildOrderDetailVo).collect(Collectors.toList()));
        return result;
    }

    @Override
    public OrderDetailVo getDetail(Long id)
    {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }

        assertOrderAccessible(order);
        OrderDetailVo detail = buildOrderDetailVo(order);
        fillGiftRecords(detail, order.getId());
        return detail;
    }

    /** 按最新未取消购车合同及当前用户参与方记录生成进度；历史参与方缺失时显示通用待签。 */
    private void fillPurchaseContractProgress(OrderDetailVo detail, Long orderId, Long userId) {
        DistContractSignRecord record = contractSignRecordMapper.selectOne(
            new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getBizId, orderId)
                .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                .orderByDesc(DistContractSignRecord::getId).last("LIMIT 1"));
        if (record == null) return;
        detail.setPurchaseContractRecordId(record.getId());
        detail.setPurchaseContractStatus(record.getContractStatus() == null ? null : record.getContractStatus().getCode());
        detail.setPurchaseContractSignatureProgressStatus(record.getSignatureProgressStatus() == null ? null
            : record.getSignatureProgressStatus().getCode());
        List<DistContractParticipant> participants = contractParticipantMapper.selectList(
            new LambdaQueryWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, record.getId()));
        DistContractParticipant current = participants.stream()
            .filter(item -> Objects.equals(item.getParticipantUserId(), userId)).findFirst().orElse(null);
        String ownStatus = current == null ? null : current.getSignStatus();
        detail.setCurrentUserContractSignStatus(ownStatus);
        if ("conflict".equals(detail.getPurchaseContractSignatureProgressStatus())) {
            detail.setPurchaseContractSignProgress("status_conflict");
        } else if ("completed".equals(detail.getPurchaseContractSignatureProgressStatus())
                || record.getContractStatus() == ContractStatus.SIGNED) {
            detail.setPurchaseContractSignProgress("signed");
        } else if ("waiting_party_a".equals(detail.getPurchaseContractSignatureProgressStatus())) {
            detail.setPurchaseContractSignProgress("waiting_party_a");
        } else if ("signed".equalsIgnoreCase(ownStatus)) {
            boolean companyPending = participants.stream().anyMatch(item ->
                ("party_a_company".equalsIgnoreCase(item.getParticipantRole())
                    || "company".equalsIgnoreCase(item.getParticipantRole()))
                    && !"signed".equalsIgnoreCase(item.getSignStatus()));
            detail.setPurchaseContractSignProgress(companyPending ? "waiting_party_a" : "waiting_signature");
        } else {
            detail.setPurchaseContractSignProgress("waiting_signature");
        }
    }

    @Override
    public OrderDetailVo getAppDetail(Long distUserId, Long id)
    {
        if (distUserId == null) {
            throw new ServiceException("请先登录");
        }
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        if (!Objects.equals(order.getUserId(), distUserId) && !Objects.equals(order.getCustomerUserId(), distUserId)) {
            throw new ServiceException("无权访问当前订单数据");
        }
        OrderDetailVo detail = buildOrderDetailVo(order);
        fillPurchaseContractProgress(detail, order.getId(), distUserId);
        fillGiftRecords(detail, order.getId());
        return detail;
    }

    @Override
    public void assertAdminOrderAccessible(Long id) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
    }

    @Override
    public void assertAdminOrderAccessible(Long id, String requiredPermission) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        // 子资源写操作必须只使用授予该子资源权限的角色计算数据范围，不能被无关角色放大。
        assertOrderAccessible(order, requiredPermission);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAppOrder(Long distUserId, Long id, String reason) {
        if (distUserId == null) {
            throw new ServiceException("请先登录");
        }
        CarOrder order = distOrderMapper.selectByIdForUpdate(id);
        if (order == null || (!Objects.equals(order.getUserId(), distUserId)
            && !Objects.equals(order.getCustomerUserId(), distUserId))) {
            throw new ServiceException("订单不存在或无权取消");
        }
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("车辆已交付，不能取消订单");
        }
        if ("wait_deposit_confirmation".equals(order.getPurchaseStage())) {
            throw new ServiceException("未确认定金订单请由后台取消");
        }
        if (order.getDepositPaidTime() != null || order.getFinalPaymentPaidTime() != null
            || order.getOrderPaidTime() != null) {
            // 分阶段购车在付定金后仍保持 PENDING 主状态，因此必须同时检查三个付款事实，禁止绕过退款流水。
            throw new ServiceException("订单已付款，请先完成退款后再取消订单");
        }
        if (order.getContractSignedTime() != null) {
            throw new ServiceException("购车合同已签署，不能取消订单");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (!StringUtils.hasText(normalizedReason)) {
            throw new ServiceException("取消原因不能为空");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            return;
        }
        if (!CarOrderStatus.PENDING.equals(order.getOrderStatus())) {
            throw new ServiceException("当前订单状态不支持客户取消");
        }

        // 与支付回调保持“订单 -> 支付流水”的锁顺序，并在同一事务内关闭待支付单。
        universalPaymentService.closePendingPaymentInTransaction(
            PaymentBizType.CAR_DEPOSIT, order.getId(), "APP_ORDER_CANCELLED");

        int updated = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 订单状态是取消与提成冲正的并发裁决点，保证同一订单只执行一次资金回退。
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getOrderStatus, order.getOrderStatus())
            .isNull(CarOrder::getDeliveredTime)
            .isNull(CarOrder::getDepositPaidTime)
            .isNull(CarOrder::getFinalPaymentPaidTime)
            .isNull(CarOrder::getOrderPaidTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            // 主状态与购车阶段必须同时进入取消态，避免客户端继续按历史 wait_deposit 展示可支付入口。
            .set(CarOrder::getPurchaseStage, "cancelled")
            .set(CarOrder::getCancelledTime, LocalDateTime.now())
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, "app-cancel"));
        if (updated != 1) {
            throw new ServiceException("订单状态已变化，不能取消");
        }
        releaseLockedVehicle(order.getId());
        if (PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            ownerReferralProgramService.releaseBeforeContract(order.getId());
        }
        orderPrepaidCommissionService.reverseSalesmanPrepaidCommission(order.getId(), normalizedReason, "app-cancel");
        outboxService.append("car_order", order.getId(), "CAR_ORDER_CANCELLED",
            "CAR_ORDER_CANCELLED:" + order.getId(),
            java.util.Map.of("orderId", order.getId(), "reason", normalizedReason));
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION,
            order.getId(), "cancelled", normalizedReason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelBeforeDepositConfirmation(Long orderId, String reason) {
        if (orderId == null) {
            throw new ServiceException("订单不存在");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (!StringUtils.hasText(normalizedReason)) {
            throw new ServiceException("取消原因不能为空");
        }

        CarOrder order = distOrderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        // 取消未确认定金订单不要求先领取订单；仍必须通过管理端权限和数据范围校验。
        assertOrderAccessible(order, "order:edit");
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("订单已经取消");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("仅新车或二手车订单支持取消未确认定金订单");
        }
        if (!"wait_deposit_confirmation".equals(order.getPurchaseStage())) {
            throw new ServiceException("当前订单不处于等待确认定金阶段");
        }
        if (order.getDepositAmountCents() != null || order.getDepositPaidTime() != null
            || order.getFinalPaymentPaidTime() != null || order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已确认定金或产生付款事实，不能从此入口取消");
        }
        if (order.getContractSignedTime() != null || order.getDeliveredTime() != null) {
            throw new ServiceException("订单已签合同或交付，不能从此入口取消");
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(orderId);
        if (info == null || info.getVehicleId() != null) {
            throw new ServiceException("订单车辆档案不存在或已绑定车辆，不能从此入口取消");
        }

        // 仅关闭遗留的定金待支付流水；未确认定金本身没有已付款事实，因此绝不退款。
        universalPaymentService.closePendingPaymentInTransaction(
            PaymentBizType.CAR_DEPOSIT, orderId, "ORDER_CANCELLED_BEFORE_DEPOSIT_CONFIRMATION");

        LocalDateTime cancelledTime = LocalDateTime.now();
        int updated = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 订单状态 CAS 是并发裁决点，确保取消事件和提成冲正最多执行一次。
            .eq(CarOrder::getId, orderId)
            .eq(CarOrder::getOrderStatus, order.getOrderStatus())
            .eq(CarOrder::getPurchaseStage, "wait_deposit_confirmation")
            .isNull(CarOrder::getDepositAmountCents)
            .isNull(CarOrder::getDepositPaidTime)
            .isNull(CarOrder::getFinalPaymentPaidTime)
            .isNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getContractSignedTime)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getPurchaseStage, "cancelled")
            .set(CarOrder::getCancelledTime, cancelledTime)
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (updated != 1) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }

        orderPrepaidCommissionService.reverseSalesmanPrepaidCommission(
            orderId, normalizedReason, SecurityUtils.getUsername());
        outboxService.append("car_order", orderId, "CAR_ORDER_CANCELLED",
            "CAR_ORDER_CANCELLED:" + orderId,
            java.util.Map.of("orderId", orderId, "reason", normalizedReason));
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION,
            orderId, "cancelled", normalizedReason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refundDepositAndCancel(Long orderId, String reason) {
        if (orderId == null) {
            throw new ServiceException("订单不存在");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (!StringUtils.hasText(normalizedReason)) {
            throw new ServiceException("退款原因不能为空");
        }

        CarOrder order = distOrderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order, "order:edit");
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("订单已经取消");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("仅新车或二手车订单支持退定金");
        }
        if (order.getDepositPaidTime() == null) {
            throw new ServiceException("订单尚未支付定金，不能退定金");
        }
        if (order.getFinalPaymentPaidTime() != null || order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已支付尾款或整单款，不能从此入口退定金");
        }
        if (order.getContractSignedTime() != null || order.getDeliveredTime() != null) {
            throw new ServiceException("订单已签合同或交付，不能从此入口退定金");
        }

        // 退款服务会锁定并原子推进定金流水；失败时整个事务回滚，订单不能先变成已取消。
        universalPaymentService.refundCarDepositForOrder(orderId, normalizedReason);
        CarOrderInfo orderInfo = carOrderInfoMapper.selectById(orderId);
        if (orderInfo != null && orderInfo.getVehicleId() != null) {
            // 只有订单确实绑定实车时才触碰库存；未配车订单的退款不会改变车辆库存。
            releaseLockedVehicle(orderId);
        }

        LocalDateTime cancelledTime = LocalDateTime.now();
        int updated = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 退款后定金时间会被支付服务清空，因此以原订单状态和其他未完成事实作为取消 CAS。
            .eq(CarOrder::getId, orderId)
            .eq(CarOrder::getOrderStatus, order.getOrderStatus())
            .isNull(CarOrder::getFinalPaymentPaidTime)
            .isNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getContractSignedTime)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getPurchaseStage, "cancelled")
            .set(CarOrder::getCancelledTime, cancelledTime)
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (updated != 1) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }

        orderPrepaidCommissionService.reverseSalesmanPrepaidCommission(
            orderId, normalizedReason, SecurityUtils.getUsername());
        outboxService.append("car_order", orderId, "CAR_ORDER_CANCELLED",
            "CAR_ORDER_CANCELLED:" + orderId,
            java.util.Map.of("orderId", orderId, "reason", normalizedReason));
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION,
            orderId, "cancelled", normalizedReason);
    }

    /** 订单取消后仅释放仍由该订单锁定的实车，避免误改后续订单已重新锁定的库存。 */
    private void releaseLockedVehicle(Long orderId) {
        if (vehicleReservationService != null) {
            vehicleReservationService.releaseForOrder(orderId, "订单取消释放车辆");
            return;
        }
        carVehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getLockedOrderId, orderId)
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.LOCKED)
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.AVAILABLE)
            .set(CarVehicle::getLockedOrderId, null)
            .set(CarVehicle::getLockedTime, null)
            .set(CarVehicle::getUpdateBy, "app-cancel"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claimOrder(Long id) {
        claimOrder(id, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claimOrder(Long id, OrderContractFeeQuoteDTO quote) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderNotCanceled(order);
        CarOrderInfo info = carOrderInfoMapper.selectById(id);
        boolean newFeeFlow = info != null && Integer.valueOf(2).equals(info.getContractFeeFlowVersion());
        if (newFeeFlow) {
            // 与合同生成竞争同一订单行锁，不能让报价修正和合同快照并发跨过彼此的检查。
            order = distOrderMapper.selectByIdForUpdate(id);
            info = carOrderInfoMapper.selectById(id);
            if (order == null || info == null) throw new ServiceException("订单状态已变化，请刷新后重试");
            assertOrderNotCanceled(order);
            if (quote == null) {
                throw new ServiceException("领取新订单时必须设置五项签约报价");
            }
            assertContractQuoteInput(quote);
            if (!Objects.equals(info.getContractFeeRevision(), quote.getContractFeeRevision())) {
                throw new ServiceException("签约报价已变化，请刷新后重试");
            }
            if (order.getContractSignedTime() != null || contractSignRecordMapper.selectCount(
                new LambdaQueryWrapper<DistContractSignRecord>()
                    .eq(DistContractSignRecord::getBizId, id)
                    .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                    .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)) > 0) {
                throw new ServiceException("购车合同已生成；待签合同请先在合同管理撤销，已签合同不能修改签约报价");
            }
        }
        DepartmentTaskScopePolicy.Scope scope = resolveDepartmentScope();
        Long currentUserId = SecurityUtils.getUserId();
        if (order.getHandlerSysUserId() != null && !Objects.equals(order.getHandlerSysUserId(), currentUserId)) {
            throw new ServiceException("订单已被其他后台人员领取");
        }
        if (order.getHandlerSysUserId() == null) {
            assertUnassignedOrderClaimable(scope);
            if (distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, order.getId())
                .isNull(CarOrder::getHandlerSysUserId)
                .set(CarOrder::getHandlerSysUserId, currentUserId)
                .set(CarOrder::getHandlerDeptId, SecurityUtils.getDeptId())
                .set(CarOrder::getUpdateBy, SecurityUtils.getUsername())) != 1) {
                throw new ServiceException("订单已被其他后台人员领取，请刷新后重试");
            }
        } else {
            assertOrderAccessible(order);
        }
        if (newFeeFlow) {
            saveContractQuote(order, info, quote);
        }
    }

    /** 报价与经办人领取共用事务；任一版本、定金或订单状态竞争失败时整笔回滚。 */
    private void saveContractQuote(CarOrder order, CarOrderInfo info, OrderContractFeeQuoteDTO quote) {
        PurchaseFeeFinalizationService.FinalAmounts amounts;
        try {
            amounts = purchaseFeeFinalizationService.calculateFinalAmounts(order.getPaymentType(),
                info.getCarPriceCents(), info.getLoanAmountCents(), info.getFreeCarSubsidyAppliedCents(),
                quote.getPurchaseTaxCents(), quote.getInsuranceCents(), quote.getLicenseFeeCents(),
                quote.getCustomerServiceFeeCents(), quote.getGpsFeeCents());
        } catch (ArithmeticException exception) {
            throw new ServiceException("签约报价金额超出系统可处理范围");
        }
        if (order.getDepositAmountCents() != null
            && order.getDepositAmountCents() > amounts.upfrontPaymentCents()) {
            throw new ServiceException("签约报价的应自付金额不能低于已确认定金");
        }
        if (carOrderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, order.getId())
            .eq(CarOrderInfo::getContractFeeFlowVersion, 2)
            .eq(CarOrderInfo::getContractFeeRevision, quote.getContractFeeRevision())
            .set(CarOrderInfo::getContractCustomerServiceFeeCents, quote.getCustomerServiceFeeCents())
            .set(CarOrderInfo::getContractGpsFeeCents, quote.getGpsFeeCents())
            .set(CarOrderInfo::getContractPurchaseTaxCents, quote.getPurchaseTaxCents())
            .set(CarOrderInfo::getContractInsuranceCents, quote.getInsuranceCents())
            .set(CarOrderInfo::getContractLicenseFeeCents, quote.getLicenseFeeCents())
            .set(CarOrderInfo::getContractFeeStatus, "owner_confirmation_required")
            .set(CarOrderInfo::getContractFeeConfirmedBy, null)
            .set(CarOrderInfo::getContractFeeConfirmedTime, null)
            .set(CarOrderInfo::getContractFeeRevision, quote.getContractFeeRevision() + 1L)
            .set(CarOrderInfo::getCustomerServiceFeeCents, quote.getCustomerServiceFeeCents())
            .set(CarOrderInfo::getGpsFeeCents, quote.getGpsFeeCents())
            .set(CarOrderInfo::getTotalCents, amounts.totalLandingCents())
            .set(CarOrderInfo::getVehicleDownPaymentCents, amounts.vehicleDownPaymentCents())
            .set(CarOrderInfo::getUpfrontPaymentCents, amounts.upfrontPaymentCents())
            .set(CarOrderInfo::getDownPaymentCents, amounts.upfrontPaymentCents())) != 1) {
            throw new ServiceException("签约报价已被其他操作更新，请刷新后重试");
        }
        if (distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getTotalAmount, order.getTotalAmount())
            .isNull(CarOrder::getContractSignedTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getTotalAmount, amounts.totalLandingCents())) != 1) {
            throw new ServiceException("订单金额或签约状态已变化，请刷新后重试");
        }
    }

    private void assertContractQuoteInput(OrderContractFeeQuoteDTO quote) {
        if (quote.getContractFeeRevision() == null || quote.getContractFeeRevision() < 0
            || java.util.stream.Stream.of(quote.getCustomerServiceFeeCents(), quote.getGpsFeeCents(),
                quote.getPurchaseTaxCents(), quote.getInsuranceCents(), quote.getLicenseFeeCents())
                .anyMatch(value -> value == null || value < 0 || value > 1_000_000_000L)) {
            throw new ServiceException("请逐项设置0至1000万元之间的五项签约报价");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmContractFees(Long ownerUserId, Long orderId, Long expectedRevision) {
        CarOrder order = distOrderMapper.selectById(orderId);
        CarOrderInfo info = carOrderInfoMapper.selectById(orderId);
        if (order == null || info == null || !Integer.valueOf(2).equals(info.getContractFeeFlowVersion())) {
            throw new ServiceException("订单不适用签约报价确认流程");
        }
        if (!Objects.equals(ownerUserId, order.getCustomerUserId() == null
            ? order.getUserId() : order.getCustomerUserId())) {
            throw new ServiceException("只能由购车人本人确认签约报价");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getContractSignedTime() != null) {
            throw new ServiceException("订单已取消或合同已签署，不能确认报价");
        }
        if (!PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getDepositPaidTime() == null) {
            throw new ServiceException("请先支付购车定金");
        }
        if (!"owner_confirmation_required".equals(info.getContractFeeStatus())
            || expectedRevision == null || !expectedRevision.equals(info.getContractFeeRevision())) {
            throw new ServiceException("签约报价已变化，请刷新后重新确认");
        }
        if (carOrderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .eq(CarOrderInfo::getContractFeeRevision, expectedRevision)
            .eq(CarOrderInfo::getContractFeeStatus, "owner_confirmation_required")
            .set(CarOrderInfo::getContractFeeStatus, "confirmed")
            .set(CarOrderInfo::getContractFeeConfirmedBy, ownerUserId)
            .set(CarOrderInfo::getContractFeeConfirmedTime, LocalDateTime.now())) != 1) {
            throw new ServiceException("签约报价已变化，请刷新后重新确认");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateServiceFee(OrderServiceFeeUpdateDTO dto) {
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        SettlementStatus settlementStatus = SettlementStatus.fromCode(dto.getServiceFeeStatus());
        if (settlementStatus == null) {
            throw new ServiceException("交付服务费结算状态不合法");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 服务费可能由多个后台操作员维护；以读取时的金额和结算状态作为比较条件，避免后到请求覆盖先到请求。
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getServiceFee, order.getServiceFee())
            .eq(CarOrder::getServiceFeeStatus, order.getServiceFeeStatus())
            .set(CarOrder::getServiceFee, dto.getServiceFee())
            .set(CarOrder::getServiceFeeStatus, settlementStatus)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (rows != 1) {
            throw new ServiceException("订单服务费已被其他操作更新，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVo saveFinalFees(Long id, OrderFinalFeeSaveDTO dto) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        purchaseFeeFinalizationService.saveFinalFees(id, dto, SecurityUtils.getUserId(), false);
        return buildOrderDetailVo(distOrderMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVo confirmFinalFees(Long id, OrderFinalFeeSaveDTO dto) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        purchaseFeeFinalizationService.saveFinalFees(id, dto, SecurityUtils.getUserId(), true);
        return buildOrderDetailVo(distOrderMapper.selectById(id));
    }

    /**
     * 确认或调整定金。支付渠道的关闭在订单条件更新之前完成，避免旧金额的待支付流水
     * 在后台刚保存新金额后仍被支付；订单条件更新则与支付回调竞争同一组阶段和金额条件。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDepositAmount(OrderDepositAmountUpdateDTO dto) {
        if (dto == null || dto.getId() == null || dto.getDepositAmountCents() == null
            || dto.getDepositAmountCents() <= 0) {
            throw new ServiceException("定金金额必须大于0");
        }
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        assertNotFreeCarOrder(order, "免费车订单没有定金支付流程");
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("仅车辆购车订单支持确认定金");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime() != null) {
            throw new ServiceException("已取消或已交付的订单不能调整定金");
        }
        if (order.getDepositPaidTime() != null) {
            throw new ServiceException("定金已支付，不能调整");
        }
        if (universalPaymentService.hasSuccessfulPayment(PaymentBizType.CAR_DEPOSIT, order.getId())) {
            throw new ServiceException("定金曾经支付成功，不能调整");
        }
        if (!List.of("wait_deposit_confirmation", "wait_deposit").contains(order.getPurchaseStage())) {
            throw new ServiceException("当前订单阶段不能确认定金");
        }

        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        if (info == null) {
            throw new ServiceException("购车订单缺少价格快照");
        }
        long upfrontPaymentCents = info.getUpfrontPaymentCents() == null
            ? centsValue(info.getDownPaymentCents()) : info.getUpfrontPaymentCents();
        if (upfrontPaymentCents <= 0 || dto.getDepositAmountCents() > upfrontPaymentCents) {
            throw new ServiceException("定金金额不能超过订单当前应自付总额");
        }

        // 先关闭旧金额的渠道交易。关闭失败时直接退出，订单中的可支付金额绝不会被改写。
        universalPaymentService.closePendingPayment(PaymentBizType.CAR_DEPOSIT, order.getId(), "DEPOSIT_AMOUNT_ADJUSTED");
        LambdaUpdateWrapper<CarOrder> update = new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getPurchaseStage, order.getPurchaseStage())
            .isNull(CarOrder::getDepositPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getDepositAmountCents, dto.getDepositAmountCents())
            .set(CarOrder::getPurchaseStage, "wait_deposit")
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername());
        if (order.getDepositAmountCents() == null) {
            update.isNull(CarOrder::getDepositAmountCents);
        } else {
            update.eq(CarOrder::getDepositAmountCents, order.getDepositAmountCents());
        }
        if (distOrderMapper.update(null, update) != 1) {
            throw new ServiceException("订单定金或支付状态已变化，请刷新后重试");
        }
        // 只有从“待确认”首次进入可支付状态才办结待办；支付前的后续调价只保留操作日志。
        if (order.getDepositAmountCents() == null) {
            completeDepositConfirmationTask(order.getId());
        }
    }

    /** 门店 App 确认本门店新车订单定金，复用后台定金校验但独立校验门店范围。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDepositAmountForStore(Long storeUserId, OrderDepositAmountUpdateDTO dto) {
        DistUser storeUser = distUserService.getById(storeUserId);
        if (storeUser == null || storeUser.getStoreId() == null
            || storeUser.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(storeUser.getStatus())) {
            throw new ServiceException("当前账号不是有效门店账号");
        }
        DistStore store = distStoreService.getById(storeUser.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
        if (dto == null || dto.getId() == null || dto.getDepositAmountCents() == null
            || dto.getDepositAmountCents() <= 0) {
            throw new ServiceException("定金金额必须大于0");
        }
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null || !Objects.equals(order.getStoreId(), store.getId())) {
            throw new ServiceException("购车订单不存在或不属于当前门店");
        }
        if (!"new_car".equals(order.getOrderType())) {
            throw new ServiceException("仅新车订单支持确认定金");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime() != null
            || order.getDepositPaidTime() != null) {
            throw new ServiceException("已取消、已支付或已交付的订单不能调整定金");
        }
        if (!List.of("wait_deposit_confirmation", "wait_deposit").contains(order.getPurchaseStage())) {
            throw new ServiceException("当前订单阶段不能确认定金");
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        long max = info == null ? 0 : (info.getUpfrontPaymentCents() == null
            ? centsValue(info.getDownPaymentCents()) : info.getUpfrontPaymentCents());
        if (max <= 0 || dto.getDepositAmountCents() > max) {
            throw new ServiceException("定金金额不能超过订单当前应自付总额");
        }
        LambdaUpdateWrapper<CarOrder> update = new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getPurchaseStage, order.getPurchaseStage())
            .isNull(CarOrder::getDepositPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getDepositAmountCents, dto.getDepositAmountCents())
            .set(CarOrder::getPurchaseStage, "wait_deposit")
            .set(CarOrder::getUpdateBy, storeUser.getUsername());
        if (order.getDepositAmountCents() == null) {
            update.isNull(CarOrder::getDepositAmountCents);
        } else {
            update.eq(CarOrder::getDepositAmountCents, order.getDepositAmountCents());
        }
        if (distOrderMapper.update(null, update) != 1) {
            throw new ServiceException("订单定金或支付状态已变化，请刷新后重试");
        }
        if (order.getDepositAmountCents() == null) {
            completeDepositConfirmationTask(order.getId());
            carOrderFlowLogService.recordStep(order.getId(), CarOrderCurrentStep.DATA_AUDIT,
                CarOrderStatus.PROCESSING, LocalDateTime.now(), storeUserId, storeUser.getUsername(),
                "门店已确认定金金额，等待后续资料审核");
        }
    }

    /**
     * 确认车辆实际交付，并在同一事务中启用订单质保。
     *
     * <p>质保不能以订单创建日或付款日替代交付日。本方法同时更新订单、实车和订单
     * 车辆快照，保证 VIN 对应车辆的交付状态与质保起算日期一致。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPayment(OrderPaymentConfirmDTO dto) {
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        assertCurrentHandler(order);
        assertNotFreeCarOrder(order, "免费车订单无需确认收款");
        if (isStagedPurchaseOrder(order)) {
            throw new ServiceException("购车订单必须通过定金、综合合同和尾款/首付差额支付流水推进，后台不能直接确认整单收款");
        }
        if (order.getDeliveredTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("当前订单不能确认收款");
        }
        if (order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已确认收款，不能重复操作");
        }
        LocalDateTime paidTime = dto.getPaidTime() == null ? LocalDateTime.now() : dto.getPaidTime();
        if (paidTime.isAfter(LocalDateTime.now()) || (order.getCreateTime() != null
            && paidTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() < order.getCreateTime().getTime())) {
            throw new ServiceException("收款时间必须在订单创建后且不能晚于当前时间");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 仅允许未收款、未取消且未交付的快照完成收款，数据库条件是并发场景下的最终裁决。
            .eq(CarOrder::getId, order.getId())
            .isNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getOrderPaidTime, paidTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能确认收款，请刷新后重试");
        }
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION,
            order.getId(), paidTime.toString(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPaymentByChannel(Long orderId, LocalDateTime paidTime) {
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderNotCanceled(order);
        if (paidTime == null || paidTime.isAfter(LocalDateTime.now())) {
            throw new ServiceException("支付成功时间不合法");
        }
        if (PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            throw new ServiceException("免费车订单无需确认渠道收款");
        }
        if (isStagedPurchaseOrder(order)) {
            throw new ServiceException("购车订单必须由 CAR_DEPOSIT 和 CAR_FINAL_PAYMENT 支付流水推进，不能使用历史整单渠道回执");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 渠道回执可能重复到达，条件更新确保只有首个成功回执能够推进订单。
            .eq(CarOrder::getId, orderId)
            .isNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getOrderPaidTime, paidTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .set(CarOrder::getUpdateBy, "payment-channel"));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能确认渠道收款");
        }
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION,
            order.getId(), paidTime.toString(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rollbackPaymentByChannel(Long orderId) {
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 退款不能撤销已经交付的订单，防止将已进入售后链路的车辆重新置为待处理。
            .eq(CarOrder::getId, orderId)
            .isNull(CarOrder::getDeliveredTime)
            .isNotNull(CarOrder::getOrderPaidTime)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .set(CarOrder::getOrderPaidTime, null)
            .set(CarOrder::getOrderStatus, CarOrderStatus.PENDING)
            .set(CarOrder::getUpdateBy, "payment-refund"));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能撤销渠道收款");
        }
        // Payment notifications are versioned by paid time. Preserve exact-key cleanup for legacy records and close
        // every versioned paid task after the channel has rolled the payment state back.
        appendOrderBackendProcessExact(orderId, "order-paid:" + orderId,
            "closed", "订单收款已退款回退");
        appendOrderBackendProcessPrefix(orderId, "order-paid:" + orderId + ":",
            "closed", "订单收款已退款回退");
    }

    private void appendOrderBackendProcessExact(Long orderId, String outId, String processStatus, String remark) {
        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("sceneCode", "order");
        payload.put("outId", outId);
        payload.put("processStatus", processStatus);
        payload.put("remark", remark == null ? "" : remark);
        outboxService.append("car_order", orderId, DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS,
            "order-backend-process:exact:" + outId + ":" + processStatus, payload);
    }

    private void appendOrderBackendProcessPrefix(Long orderId, String outIdPrefix, String processStatus,
                                                 String remark) {
        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("sceneCode", "order");
        payload.put("outIdPrefix", outIdPrefix);
        payload.put("processStatus", processStatus);
        payload.put("remark", remark == null ? "" : remark);
        outboxService.append("car_order", orderId, DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS,
            "order-backend-process:prefix:" + outIdPrefix + ":" + processStatus, payload);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrderAfterRefundByChannel(Long orderId, String reason) {
        String normalizedReason = reason == null ? null : reason.trim();
        if (!StringUtils.hasText(normalizedReason)) {
            normalizedReason = "购车款退款";
        }
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 退款与取消在同一状态迁移中完成，避免订单回到待处理后遗留可结算奖励。
            .eq(CarOrder::getId, orderId)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .isNotNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getOrderPaidTime, null)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            // 退款取消同样清理旧阶段，避免 App 在订单已终止后仍显示历史支付节点。
            .set(CarOrder::getPurchaseStage, "cancelled")
            .set(CarOrder::getCancelledTime, LocalDateTime.now())
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, "payment-refund"));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能完成退款取消");
        }
        releaseLockedVehicle(orderId);
        orderPrepaidCommissionService.reverseSalesmanPrepaidCommission(orderId, normalizedReason, "payment-refund");
        outboxService.append("car_order", orderId, "CAR_ORDER_CANCELLED",
            "CAR_ORDER_CANCELLED:" + orderId,
            java.util.Map.of("orderId", orderId, "reason", normalizedReason));
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION,
            orderId, "cancelled", normalizedReason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmDelivery(Long id, OrderDeliveryConfirmDTO dto) {
        throw new ServiceException("请先登记交车资料并等待客户确认提车，不能直接确认正式交付");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeDeliveryAfterOwnerConfirmation(Long id, LocalDateTime deliveredTime,
                                                       Long deliveryEmployeeUserId) {
        OrderDeliveryConfirmDTO dto = new OrderDeliveryConfirmDTO();
        dto.setDeliveredTime(deliveredTime);
        dto.setDeliveryEmployeeUserId(deliveryEmployeeUserId);
        completeDelivery(id, dto, false);
    }

    /**
     * 正式交付的统一收口。
     *
     * <p>旧后台入口仍保留接口签名以避免历史调用静默成功，但已明确拒绝直接交付。
     * 只有客户确认交车资料后才能走此方法，随后同步订单、实车、质保、部门任务和收益事实。</p>
     */
    private void completeDelivery(Long id, OrderDeliveryConfirmDTO dto, boolean requireAdminHandler) {
        String operationUsername = resolveDeliveryOperationUsername();
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        if (requireAdminHandler) {
            assertOrderAccessible(order);
            assertCurrentHandler(order);
        }
        boolean stagedPurchaseOrder = isStagedPurchaseOrder(order);
        // 分阶段购车流程必须先完成临牌放行；历史整单支付订单没有牌证工单时继续兼容旧交付口径。
        // 正式上牌受理属于客户确认提车后的后置流程，不能再通过 license:register_vehicle 反向阻塞交付。
        com.ruoyi.server.entity.domain.CarOrderLicense license = carOrderLicenseMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.ruoyi.server.entity.domain.CarOrderLicense>()
                .eq(com.ruoyi.server.entity.domain.CarOrderLicense::getOrderId, id).last("limit 1"));
        boolean normalRelease = license != null
            && "APPROVED".equals(license.getTempPlateReviewStatus())
            && "TEMP_PLATE_COMPLETED".equals(license.getLicenseStatus());
        boolean forcedRelease = license != null
            && "READY_FOR_DELIVERY".equals(license.getLicenseStatus())
            && license.getForcedDeliveryReason() != null
            && !license.getForcedDeliveryReason().trim().isEmpty();
        if ((stagedPurchaseOrder && !normalRelease && !forcedRelease)
            || (!stagedPurchaseOrder && license != null && !normalRelease && !forcedRelease)) {
            throw new ServiceException("正式交车前必须完成临牌办理；如需强制放行请先登记审计原因");
        }
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("订单已确认交付，不能重复操作");
        }
        LocalDateTime effectivePaidTime = stagedPurchaseOrder
            ? order.getFinalPaymentPaidTime() : order.getOrderPaidTime();
        if (effectivePaidTime == null || !CarOrderStatus.PROCESSING.equals(order.getOrderStatus())) {
            throw new ServiceException(stagedPurchaseOrder
                ? "订单须完成尾款或首付差额支付并处于处理中，才能确认交付"
                : "订单须先确认收款并处于处理中，才能确认交付");
        }
        // 历史整单支付订单没有部门任务和分阶段时间戳，只按原有收款事实交付；新订单必须通过完整流程闸门。
        if (stagedPurchaseOrder) {
            assertDepartmentFlowReady(order);
        }
        Long deliveryEmployeeId = resolveDeliveryEmployee(order, dto.getDeliveryEmployeeUserId());

        CarOrderInfo info = carOrderInfoMapper.selectById(id);
        if (info == null || info.getVehicleId() == null) {
            throw new ServiceException("订单尚未关联实车，不能确认交付");
        }
        CarVehicle vehicle = carVehicleMapper.selectById(info.getVehicleId());
        if (vehicle == null || !Objects.equals(vehicle.getLockedOrderId(), order.getId())
            || vehicle.getInventoryStatus() != CarVehicleInventoryStatus.LOCKED) {
            throw new ServiceException("订单关联实车状态异常，不能确认交付");
        }

        LocalDateTime deliveredTime = dto.getDeliveredTime();
        if (deliveredTime.isAfter(LocalDateTime.now()) || deliveredTime.isBefore(effectivePaidTime)) {
            throw new ServiceException(stagedPurchaseOrder
                ? "实际交付时间必须在尾款或首付差额支付后且不能晚于当前时间"
                : "实际交付时间必须在收款时间之后且不能晚于当前时间");
        }
        LocalDate warrantyStartDate = deliveredTime.toLocalDate();
        LambdaUpdateWrapper<CarOrder> deliveryUpdate = new LambdaUpdateWrapper<CarOrder>()
            // 交付必须基于刚才校验过的“已收款 + 处理中”快照；条件不成立说明订单已被取消或由其他请求处理。
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getDeliveredTime, deliveredTime)
            // 订单主状态用于财务与售后判断，购车阶段用于前后台展示流程位置；交付时必须同步收口。
            .set(stagedPurchaseOrder, CarOrder::getPurchaseStage, "delivered")
            .set(CarOrder::getDeliveryBeneficiaryUserId, deliveryEmployeeId)
            .set(CarOrder::getOrderStatus, CarOrderStatus.COMPLETED)
            .set(CarOrder::getUpdateBy, operationUsername);
        if (stagedPurchaseOrder) {
            deliveryUpdate.eq(CarOrder::getFinalPaymentPaidTime, effectivePaidTime);
        } else {
            deliveryUpdate.eq(CarOrder::getOrderPaidTime, effectivePaidTime);
        }
        int rows = distOrderMapper.update(null, deliveryUpdate);
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能确认交付，请刷新后重试");
        }

        if (carVehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getId, vehicle.getId())
            .eq(CarVehicle::getLockedOrderId, order.getId())
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.LOCKED)
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.DELIVERED)
            // 配车期间保留来源仓位供运输识别，只有实际交付完成后才把车辆正式归入订单提车门店。
            .set(CarVehicle::getStoreId, order.getStoreId())
            .set(CarVehicle::getDeliveredTime, deliveredTime)
            .set(CarVehicle::getUpdateBy, operationUsername)) != 1) {
            throw new ServiceException("实车状态已变化，不能确认交付");
        }

        LocalDate warrantyEndDate = info.getWarrantyYears() != null && info.getWarrantyYears() > 0
            ? warrantyStartDate.plusYears(info.getWarrantyYears()) : null;
        if (carOrderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, info.getOrderId())
            .eq(CarOrderInfo::getVehicleId, vehicle.getId())
            .set(CarOrderInfo::getWarrantyStartDate, warrantyStartDate)
            .set(CarOrderInfo::getWarrantyEndDate, warrantyEndDate)) != 1) {
            throw new ServiceException("写入订单质保信息失败");
        }
        completeDeliveryDepartmentTask(order.getId(), deliveredTime);
        orderPrepaidCommissionService.releaseSalesmanPrepaidCommission(order.getId(), operationUsername);
        appendOrderNotificationEvent(SalesmanBusinessNotificationService.EVENT_ORDER_DELIVERED_NOTIFICATION,
            order.getId(), deliveredTime.toString(), null);

        outboxService.append(
            "car_order", order.getId(), "VEHICLE_DELIVERED", "VEHICLE_DELIVERED:" + order.getId(),
            java.util.Map.of("orderId", order.getId(), "orderNo", order.getOrderNo(),
                "deliveredTime", deliveredTime.toString())
        );
    }

    /** Appends a durable notification event after the order state transition is committed. */
    private void appendOrderNotificationEvent(String eventType, Long orderId, String eventVersion, String reason) {
        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("orderId", orderId);
        payload.put("eventVersion", eventVersion);
        if (StringUtils.hasText(reason)) {
            payload.put("reason", reason);
        }
        outboxService.append("car_order", orderId, eventType, eventType + ":" + orderId + ":" + eventVersion, payload);
    }

    /**
     * 在交付事务提交前同步完成车辆交付任务。
     *
     * <p>此前仅依赖 {@code VEHICLE_DELIVERED} Outbox 事件的异步消费者更新任务，导致接口成功后的首次页面刷新
     * 仍可能看到“待处理”。此处直接更新可保证订单、实车、质保和部门任务对管理端同时可见；事件消费者保留作为
     * 幂等补偿，已完成的任务不会被重复覆盖。历史订单没有部门任务时更新行数为零，仍兼容原有交付流程。</p>
     */
    private void completeDeliveryDepartmentTask(Long orderId, LocalDateTime deliveredTime) {
        orderDepartmentTaskMapper.update(null, new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.OrderDepartmentTask>()
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getOrderId, orderId)
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getDepartmentType, "delivery")
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskType, "owner_handover")
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskRound, 1)
            .ne(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskStatus, "completed")
            .set(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskStatus, "completed")
            .set(com.ruoyi.server.entity.domain.OrderDepartmentTask::getBlockingReason, null)
            .set(com.ruoyi.server.entity.domain.OrderDepartmentTask::getCompletedTime, deliveredTime));
    }

    /**
     * 客户 App 确认会进入同一交付事务，但它没有后台 LoginUser 上下文。
     * 审计字段在后台请求中保留真实用户名，App 请求则记录固定业务来源，避免把 App 身份错误解析为后台账号。
     */
    private String resolveDeliveryOperationUsername() {
        try {
            String username = SecurityUtils.getUsername();
            return StringUtils.hasText(username) ? username : "owner-confirmed";
        } catch (Exception ignored) {
            return "owner-confirmed";
        }
    }

    /**
     * 定金确认待办由 Outbox 创建，订单人员首次设置金额后直接办结。这里不依赖
     * IDistDepartmentTaskService，避免订单服务与任务编排服务形成循环依赖。
     */
    private void completeDepositConfirmationTask(Long orderId) {
        orderDepartmentTaskMapper.update(null, new LambdaUpdateWrapper<com.ruoyi.server.entity.domain.OrderDepartmentTask>()
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getOrderId, orderId)
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getDepartmentType, "payment")
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskType, "confirm_deposit_amount")
            .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskRound, 1)
            .in(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskStatus, "pending", "processing", "blocked")
            .set(com.ruoyi.server.entity.domain.OrderDepartmentTask::getTaskStatus, "completed")
            .set(com.ruoyi.server.entity.domain.OrderDepartmentTask::getBlockingReason, null)
            .set(com.ruoyi.server.entity.domain.OrderDepartmentTask::getCompletedTime, LocalDateTime.now()));
        businessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, "order_department_task",
            "order-task:" + orderId + ":payment:confirm_deposit_amount:", "completed", "订单定金已确认");
    }

    /**
     * 客户确认提车是交车前部门流程的最终闸门。这里只读取已经物化的工单事实，不临时调用部门接口，
     * 从而保证重复确认和事件补放不会出现不同结论。
     * 正式上牌受理必须在交付后办理，因此 license:register_vehicle 不属于这里的前置任务。
     */
    private void assertDepartmentFlowReady(CarOrder order) {
        if ((!PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getDepositPaidTime() == null)
            || order.getContractSignedTime() == null
            || order.getFinalPaymentPaidTime() == null) {
            throw new ServiceException("合同和尾款等付款前置条件尚未全部完成，不能交付车辆");
        }
        List<com.ruoyi.server.entity.domain.OrderDepartmentTask> tasks = orderDepartmentTaskMapper.selectList(
            new LambdaQueryWrapper<com.ruoyi.server.entity.domain.OrderDepartmentTask>()
                .eq(com.ruoyi.server.entity.domain.OrderDepartmentTask::getOrderId, order.getId()));
        java.util.Map<String, String> statuses = OrderDepartmentTaskRoundResolver.latestTasksByKey(tasks)
            .entrySet().stream().collect(Collectors.toMap(
                java.util.Map.Entry::getKey,
                entry -> entry.getValue().getTaskStatus()));
        List<String> required = new java.util.ArrayList<>(List.of(
            "vehicle:allocate_vehicle", "insurance:issue_policy",
            "payment:final_payment"));
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            required.add("finance:review_loan_materials");
            required.add("finance_payment:confirm_bank_funding");
        }
        List<String> unfinished = required.stream()
            .filter(key -> !"completed".equals(statuses.get(key)))
            .toList();
        if (!unfinished.isEmpty()) {
            throw new ServiceException("部门流程尚未完成，不能交付车辆：" + String.join("、", unfinished));
        }
    }

    @Override
    public List<OrderDeliveryEmployeeOptionVO> listDeliveryEmployeeOptions(Long id) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        // 员工候选项与确认交付均限定为当前经办人可操作的订单，避免借由订单 ID 查询其他门店人员。
        assertOrderAccessible(order);
        assertCurrentHandler(order);

        Set<Long> employeeIds = new LinkedHashSet<>(storeEmploymentService.listEffectiveEmployeeUserIds(order.getStoreId()));
        // 门店负责人账号没有员工任职记录，也允许作为实际交车人参与登记。
        distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, order.getStoreId())
            .eq(DistUser::getRoleType, DistUserRoleType.STORE))
            .stream().filter(user -> !Boolean.TRUE.equals(user.getStatus()))
            .map(DistUser::getId).filter(Objects::nonNull).forEach(employeeIds::add);
        List<DistUser> legacyEmployees = distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, order.getStoreId())
            .eq(DistUser::getIsStoreEmployee, true)
            .and(wrapper -> wrapper.ne(DistUser::getStatus, true).or().isNull(DistUser::getStatus))
            .and(wrapper -> wrapper.ne(DistUser::getJobStatus, "left").or().isNull(DistUser::getJobStatus)));
        legacyEmployees.stream().map(DistUser::getId).filter(Objects::nonNull).forEach(employeeIds::add);
        if (employeeIds.isEmpty()) {
            return Collections.emptyList();
        }

        // 有效任职关系是新口径，历史员工仍按旧字段兼容；两个来源的并集必须与 resolveDeliveryEmployee 的校验一致。
        return distUserService.listByIds(employeeIds).stream()
            .filter(Objects::nonNull)
            .filter(employee -> employeeIds.contains(employee.getId()))
            .map(employee -> new OrderDeliveryEmployeeOptionVO(employee.getId(),
                StringUtils.hasText(employee.getRealName()) ? employee.getRealName() : employee.getUsername(),
                employee.getRoleType() == DistUserRoleType.STORE ? "门店店主" : "门店员工"))
            .sorted(java.util.Comparator.comparing(OrderDeliveryEmployeeOptionVO::getName,
                java.util.Comparator.nullsLast(String::compareTo)))
            .toList();
    }

    /**
     * 有交付服务费时必须在交车动作中冻结实际交车人；该人员必须是同门店有效员工或门店店主。
     */
    private Long resolveDeliveryEmployee(CarOrder order, Long employeeUserId) {
        if ((order.getServiceFee() == null || order.getServiceFee() <= 0L)
            && employeeUserId == null) {
            return null;
        }
        if (employeeUserId == null) {
            throw new ServiceException("订单存在交付服务费，请选择实际交车的门店正式员工");
        }
        DistUser employee = distUserService.getById(employeeUserId);
        boolean legacyEmployee = employee != null
            && Objects.equals(employee.getStoreId(), order.getStoreId())
            && Boolean.TRUE.equals(employee.getIsStoreEmployee())
            && !Boolean.TRUE.equals(employee.getStatus())
            && !"left".equals(employee.getJobStatus());
        boolean storeOwner = employee != null && employee.getRoleType() == DistUserRoleType.STORE
            && Objects.equals(employee.getStoreId(), order.getStoreId()) && !Boolean.TRUE.equals(employee.getStatus());
        if (!storeOwner && !legacyEmployee && !storeEmploymentService.isEffectiveEmployee(employeeUserId, order.getStoreId())) {
            throw new ServiceException("交车人不是该门店的有效员工或店主");
        }
        return employeeUserId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateActualFees(OrderActualFeeUpdateDTO dto) {
        CarOrder order = distOrderMapper.selectById(dto.getOrderId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        purchaseFeeFinalizationService.recordActualFees(dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderCostSnapshotVO saveCostSnapshot(Long id, OrderCostSnapshotSaveDTO dto) {
        if (id == null || dto == null) {
            throw new ServiceException("订单成本参数不能为空");
        }
        CarOrder order = distOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        if (order.getCancelledTime() != null || order.getDeliveredTime() != null
            || order.getFinalPaymentPaidTime() != null || order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已付款、交付或取消，不能再覆盖成本快照；如需修正请在财务利润项中走调整流程");
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(id);
        if (info == null) {
            throw new ServiceException("订单算价档案不存在");
        }
        long revision = info.getFeeRevision() == null ? 0L : info.getFeeRevision();
        if (!Objects.equals(revision, dto.getFeeRevision())) {
            throw new ServiceException("订单费用版本已变化，请刷新后重试");
        }
        int rows = carOrderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, id)
            .eq(CarOrderInfo::getFeeRevision, revision)
            .set(CarOrderInfo::getVehicleCostCents, dto.getVehicleCostCents())
            .set(CarOrderInfo::getLicenseCostCents, dto.getLicenseCostCents())
            .set(CarOrderInfo::getGpsCostCents, dto.getGpsCostCents())
            .set(CarOrderInfo::getCustomerServiceCostCents, dto.getCustomerServiceCostCents())
            .set(CarOrderInfo::getInsuranceCostCents, dto.getInsuranceCostCents())
            .set(CarOrderInfo::getCostSnapshotComplete,
                dto.getVehicleCostCents() != null && dto.getLicenseCostCents() != null
                    && dto.getGpsCostCents() != null && dto.getCustomerServiceCostCents() != null
                    && dto.getInsuranceCostCents() != null)
            .set(CarOrderInfo::getFeeRevision, revision + 1L));
        if (rows != 1) {
            throw new ServiceException("订单成本快照已被其他操作更新，请刷新后重试");
        }
        CarOrderInfo refreshed = carOrderInfoMapper.selectById(id);
        OrderCostSnapshotVO result = new OrderCostSnapshotVO();
        result.setOrderId(id);
        result.setFeeRevision(refreshed.getFeeRevision());
        result.setVehicleCostCents(refreshed.getVehicleCostCents());
        result.setLicenseCostCents(refreshed.getLicenseCostCents());
        result.setGpsCostCents(refreshed.getGpsCostCents());
        result.setCustomerServiceCostCents(refreshed.getCustomerServiceCostCents());
        result.setInsuranceCostCents(refreshed.getInsuranceCostCents());
        result.setCostSnapshotComplete(refreshed.getCostSnapshotComplete());
        return result;
    }

    private String resolvePaymentType(CreateOrderDTO dto) {
        if (StringUtils.hasText(dto.getPaymentType())) {
            String paymentType = dto.getPaymentType().trim().toLowerCase();
            if (PAYMENT_TYPE_FULL.equals(paymentType) || PAYMENT_TYPE_LOAN.equals(paymentType)
                || PAYMENT_TYPE_FREE_CAR.equals(paymentType)) {
                return paymentType;
            }
            throw new ServiceException("付款方式仅支持 full、loan 或 free_car");
        }

        boolean downPaymentEmpty = dto.getDownPaymentRatio() == null || dto.getDownPaymentRatio() == 0;
        boolean loanYearsEmpty = dto.getLoanYears() == null || dto.getLoanYears() == 0;
        if (downPaymentEmpty && loanYearsEmpty) {
            return PAYMENT_TYPE_FULL;
        }
        // 未显式传付款方式的旧客户端以贷款年限识别贷款；首付字段必须存在，但允许值为 0。
        if (dto.getDownPaymentRatio() != null && !loanYearsEmpty) {
            return PAYMENT_TYPE_LOAN;
        }
        throw new ServiceException("请完整选择付款方式参数");
    }

    private void validatePaymentParams(CreateOrderDTO dto, String paymentType) {
        if (dto.getVariantId() == null) {
            throw new ServiceException("请选择车型配置");
        }

        if (dto.getStoreId() == null) {
            throw new ServiceException("请选择提车门店");
        }

        if (!StringUtils.hasText(dto.getVehicleColor())) {
            throw new ServiceException("请选择车辆颜色");
        }

        Integer downPaymentRatio = dto.getDownPaymentRatio();
        Integer loanYears = dto.getLoanYears();

        if (PAYMENT_TYPE_FULL.equals(paymentType) || PAYMENT_TYPE_FREE_CAR.equals(paymentType)) {
            boolean mixedInput = (downPaymentRatio != null && downPaymentRatio != 0)
                || (loanYears != null && loanYears != 0);
            if (mixedInput) {
                throw new ServiceException("全款和免费车订单不允许传入贷款参数");
            }
            if (PAYMENT_TYPE_FREE_CAR.equals(paymentType) && dto.getFreeCarRedemptionId() == null) {
                throw new ServiceException("免费车订单必须选择已核销的购车资格");
            }
            if (PAYMENT_TYPE_FULL.equals(paymentType) && dto.getFreeCarRedemptionId() != null) {
                throw new ServiceException("普通全款订单不能绑定免费车资格");
            }
            return;
        }

        if (dto.getFreeCarRedemptionId() != null) {
            throw new ServiceException("贷款订单不能绑定免费车资格");
        }

        if (downPaymentRatio == null || downPaymentRatio < 0) {
            throw new ServiceException("贷款订单首付比例必须在 0 至 99 之间");
        }
        if (loanYears == null || loanYears <= 0 || loanYears > MAX_LOAN_YEARS) {
            throw new ServiceException("贷款订单贷款年限必须在 1 至 7 年之间");
        }
        if (downPaymentRatio >= 100) {
            throw new ServiceException("贷款订单首付比例必须在 0 至 99 之间");
        }
    }

    private CalculatePriceVo buildPriceVo(CreateOrderDTO dto, String paymentType) {
        CalculatePriceDto priceDto = new CalculatePriceDto();
        priceDto.setVariantId(dto.getVariantId());
        priceDto.setPackageId(dto.getPackageId());
        boolean noLoan = PAYMENT_TYPE_FULL.equals(paymentType) || PAYMENT_TYPE_FREE_CAR.equals(paymentType);
        priceDto.setDownPaymentRatio(noLoan ? 0 : dto.getDownPaymentRatio());
        priceDto.setLoanYears(noLoan ? 0 : dto.getLoanYears());
        priceDto.setInsuranceProductId(dto.getInsuranceProductId());
        priceDto.setInsuranceCoverageItemIds(dto.getInsuranceCoverageItemIds());
        priceDto.setThirdPartyCoverage(dto.getThirdPartyCoverage());
        priceDto.setSeatCoverage(dto.getSeatCoverage());
        priceDto.setAdditionalCoverages(dto.getAdditionalCoverages());
        return priceCalculateService.calculate(priceDto);
    }

    /**
     * 免费车只抵扣裸车配置价，套餐调整和所有落地费用均保留为客户真实应付。
     * 普通订单也通过同一结果对象返回原有报价，避免创建逻辑出现两套字段赋值口径。
     */
    private FreeCarAmounts calculateFreeCarAmounts(DistFreeCarRedemption qualification,
                                                   CarVariant variant, CalculatePriceVo price) {
        if (qualification == null) {
            return new FreeCarAmounts(null, null, centsValue(price.getVehicleDownPaymentCents()),
                centsValue(price.getUpfrontPaymentCents()), centsValue(price.getTotalLandingCents()));
        }
        long cap = centsValue(qualification.getPriceLimitCents());
        long baseVehiclePrice = centsValue(variant.getPriceCents());
        long effectiveVehiclePrice = centsValue(price.getCarPriceCents());
        long subsidy = Math.min(Math.min(cap, baseVehiclePrice), Math.max(0L, effectiveVehiclePrice));
        long vehicleSelfPay = Math.max(0L, Math.subtractExact(effectiveVehiclePrice, subsidy));
        long customerPayable = Math.addExact(vehicleSelfPay,
            Math.addExact(centsValue(price.getPurchaseTaxCents()),
                Math.addExact(centsValue(price.getInsuranceCents()),
                    centsValue(price.getLicenseServiceFeeCents()))));
        long landingTotal = Math.addExact(subsidy, customerPayable);
        return new FreeCarAmounts(cap, subsidy, vehicleSelfPay, customerPayable, landingTotal);
    }

    private record FreeCarAmounts(Long subsidyCapCents, Long subsidyAppliedCents,
                                  long vehicleSelfPayCents, long customerPayableCents,
                                  long landingTotalCents) {
    }

    private String resolveCreateBy(DistUser currentUser) {
        try {
            return SecurityUtils.getUsername();
        } catch (ServiceException ignored) {
            if (currentUser != null && StringUtils.hasText(currentUser.getUsername())) {
                return currentUser.getUsername();
            }
            return "app";
        }
    }

    private OrderDetailVo buildOrderDetailVo(CarOrder order) {
        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        return buildOrderDetailVo(order, info);
    }

    /**
     * 订单创建完成时可传入同一事务中新建的快照，避免重复查询；其他详情场景仍从数据库加载快照。
     */
    private OrderDetailVo buildOrderDetailVo(CarOrder order, CarOrderInfo info) {
        OrderDetailVo vo = new OrderDetailVo();
        BeanUtils.copyProperties(order, vo);
        if (info != null) {
            BeanUtils.copyProperties(info, vo);
            long upfront = info.getUpfrontPaymentCents() != null
                ? info.getUpfrontPaymentCents() : centsValue(info.getDownPaymentCents());
            long vehicleDownPayment = info.getVehicleDownPaymentCents() != null
                ? info.getVehicleDownPaymentCents()
                : Math.max(0L, centsValue(info.getCarPriceCents()) - centsValue(info.getLoanAmountCents()));
            long totalLanding = centsValue(info.getTotalCents());
            // 五项客户费用全部登记后即返回同一套服务端最终金额预览，供车主确认。
            // 确认动作只负责 CAS 冻结这组金额，不能让确认前页面继续展示旧报价总额。
            if (info.getConfirmedPurchaseTaxCents() != null
                    && info.getConfirmedInsuranceCents() != null
                    && info.getConfirmedLicenseFeeCents() != null
                    && info.getCustomerServiceFeeCents() != null
                    && info.getGpsFeeCents() != null) {
                try {
                    PurchaseFeeFinalizationService.FinalAmounts amounts =
                        purchaseFeeFinalizationService.calculateFinalAmounts(
                            order.getPaymentType(), info.getCarPriceCents(), info.getLoanAmountCents(),
                            info.getFreeCarSubsidyAppliedCents(),
                            info.getConfirmedPurchaseTaxCents(), info.getConfirmedInsuranceCents(),
                            info.getConfirmedLicenseFeeCents(), info.getCustomerServiceFeeCents(),
                            info.getGpsFeeCents());
                    totalLanding = amounts.totalLandingCents();
                    vehicleDownPayment = amounts.vehicleDownPaymentCents();
                    upfront = amounts.upfrontPaymentCents();
                } catch (ArithmeticException exception) {
                    throw new ServiceException("订单最终金额超出系统可处理范围，请联系工作人员核对");
                }
            }
            boolean freeCarOrder = PaymentType.FREE_CAR.equals(order.getPaymentType());
            // 两个分支都保持 Long，避免 0L 触发对未确认定金 null 值的自动拆箱。
            Long deposit = freeCarOrder ? Long.valueOf(0L) : order.getDepositAmountCents();
            vo.setTotalAmount(totalLanding);
            vo.setTotalLandingCents(totalLanding);
            vo.setTotalCents(totalLanding);
            // 历史字段继续镜像购车需自付合计，避免旧客户端把它误当成纯车辆首付。
            vo.setDownPaymentCents(upfront);
            vo.setVehicleDownPaymentCents(vehicleDownPayment);
            vo.setUpfrontPaymentCents(upfront);
            vo.setDepositCents(deposit);
            // 免费车没有定金，尾款就是全部用户应付；普通订单在定金未确认时仍保留 null。
            // 三元表达式两侧必须保持 Long：如果直接返回 Math.max 的 long，Java 会将 null 分支
            // 自动拆箱，导致未确认定金的历史订单在组装响应时触发 Long.longValue() 空指针。
            vo.setRemainingUpfrontCents(freeCarOrder ? Long.valueOf(upfront)
                : (deposit == null ? null : Long.valueOf(Math.max(0L, upfront - deposit))));
        }
        // CarOrder 的订单状态是枚举，App VO 按接口约定返回 pending/processing/completed 等业务码。
        // BeanUtils 不会把枚举自动转换为 String；不显式映射时状态字段为空，App 会按默认值显示为待处理/处理中。
        vo.setOrderStatus(order.getOrderStatus() == null ? null : order.getOrderStatus().getCode());
        vo.setOrderStatusName(order.getOrderStatus() == null ? null : order.getOrderStatus().getMessage());
        boolean canceled = CarOrderStatus.CANCELED.equals(order.getOrderStatus());
        vo.setReadOnly(canceled);
        vo.setCanCancel(!canceled && order.getContractSignedTime() == null && order.getDeliveredTime() == null);
        vo.setCancelReason(CarOrderStatus.CANCELED.equals(order.getOrderStatus()) ? order.getRemark() : null);
        // CarOrder 使用 PaymentType 枚举，而 App 订单详情 VO 按接口约定返回付款方式原始字符串（包括 free_car）。
        // BeanUtils 不会跨枚举和字符串类型复制该字段，必须显式转换，否则前端会把空值误判为全款订单。
        vo.setPaymentType(order.getPaymentType() == null ? null : order.getPaymentType().getValue());
        if (vehicleReservationService != null && info != null && info.getVehicleId() != null) {
            vo.setVehicleInventoryStatus(vehicleReservationService.getOrderVehicleStatus(order.getId()));
            // 预占/释放审计字段属于实车表，订单快照只保存 VIN 和 vehicle_id；详情接口补齐当前车辆时间线。
            CarVehicle vehicle = carVehicleMapper.selectById(info.getVehicleId());
            if (vehicle != null) {
                vo.setVehicleReservedTime(vehicle.getReservedTime());
                vo.setVehicleReservationReleaseTime(vehicle.getReservationReleaseTime());
                vo.setVehicleReservationReleaseReason(vehicle.getReservationReleaseReason());
            }
        }
        // 普通购车订单和免费车订单都共用牌证工单。先填充通用字段，确保 App 的临牌进度不会因
        // 订单类型不同而出现空值；免费车再额外镜像到 freeCarLicenseStatus 供其专用页面使用。
        CarOrderLicense license = fillLicenseProgress(vo, order);
        fillFreeCarProgress(vo, order, license);
        if (info != null) {
            PurchaseOrderFlowGuidanceService.Guidance guidance = purchaseOrderFlowGuidanceService.resolve(order, info);
            vo.setFlowNextAction(guidance.nextAction());
            vo.setFlowBlockingReason(guidance.blockingReason());
            vo.setFlowResponsibleParty(guidance.responsibleParty());
            vo.setFlowTargetRoute(guidance.targetRoute());
            vo.setFlowTargetTab(guidance.targetTab());
            vo.setMissingFinalFeeItems(guidance.missingFinalFeeItems());
        }
        fillCustomerInfo(vo, order);
        return vo;
    }

    /** 为所有购车订单返回牌证工单原始状态；不存在工单时保持空值，避免将未创建误报为办理中。 */
    private CarOrderLicense fillLicenseProgress(OrderDetailVo vo, CarOrder order) {
        CarOrderLicense license = carOrderLicenseMapper.selectOne(
            new LambdaQueryWrapper<CarOrderLicense>()
                .eq(CarOrderLicense::getOrderId, order.getId())
                .last("LIMIT 1"));
        if (license != null) {
            vo.setLicenseStatus(license.getLicenseStatus());
        }
        return license;
    }

    /** 免费车资格与牌证工单分别属于推广、牌证业务域，这里仅汇总只读状态。 */
    private void fillFreeCarProgress(OrderDetailVo vo, CarOrder order, CarOrderLicense license) {
        if (!PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            return;
        }

        DistFreeCarRedemption redemption = freeCarRedemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getGiftOrderId, order.getId())
                .last("LIMIT 1"));
        if (redemption != null) {
            String redemptionStatus = redemption.getRedemptionStatus();
            vo.setFreeCarRedemptionStatus(redemptionStatus);
            vo.setFreeCarRedemptionStatusText(freeCarRedemptionStatusText(redemptionStatus));
            vo.setFreeCarVerifiedTime(redemption.getVerifiedTime());
            vo.setFreeCarDeliveredTime(redemption.getDeliveredTime());
        }

        if (license != null) {
            String licenseStatus = license.getLicenseStatus();
            vo.setFreeCarLicenseStatus(licenseStatus);
            vo.setFreeCarLicenseStatusText(freeCarLicenseStatusText(licenseStatus));
        }
    }

    private String freeCarRedemptionStatusText(String status) {
        if (status == null) {
            return "免费车兑换处理中";
        }
        return switch (status) {
            case "pending_store_review" -> "门店审核中";
            case "store_approved", "code_issued" -> "待到店核销";
            case "store_rejected" -> "门店已退回";
            case "qualified" -> "购车资格已生效";
            case "order_locked" -> "已下单，待签合同";
            case "consumed" -> "资格已使用";
            default -> "免费车资格处理中";
        };
    }

    private String freeCarLicenseStatusText(String status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case "FORMAL_DOC_PENDING" -> "待上传行驶证和登记证书";
            case "FORMAL_DOC_REVIEW" -> "牌证资料审核中";
            case "FORMAL_DOC_REJECTED" -> "牌证资料已退回补充";
            case "FORMAL_DOC_COMPLETED" -> "双证已归档";
            case "COMPLETED" -> "牌证已完成";
            default -> "牌证办理中";
        };
    }

    /**
     * 礼品仅在单笔详情中装载。订单分页会为每张订单调用基础装配方法，若在基础装配中查询礼品，
     * 会形成明显的 N+1 查询；因此后台和 App 详情在完成订单归属校验后再显式补充公开字段。
     */
    private void fillGiftRecords(OrderDetailVo detail, Long orderId) {
        List<CarOrderGiftPublicVO> gifts = carOrderGiftMapper.selectPublicByOrderId(orderId);
        detail.setGifts(gifts == null ? Collections.emptyList() : gifts);
    }

    /**
     * 购车订单只能由车主本人发起，买方永久取当前登录车主。
     * DTO 不提供可替换买方的字段，业务员和门店仅参与归属及后续协同。
     */
    private Long resolveCustomerUserId(Long distUserId, DistUser currentUser) {
        if (distUserId == null || currentUser == null) {
            throw new ServiceException("当前下单用户信息不完整");
        }
        return distUserId;
    }

    private long centsValue(Long amount) {
        return amount == null ? 0L : amount;
    }

    private String generateOrderNo()
    {
        String datePrefix = "DD" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        LambdaQueryWrapper<CarOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.likeRight(CarOrder::getOrderNo, datePrefix)
               .orderByDesc(CarOrder::getOrderNo)
               .last("limit 1");
        CarOrder latest = distOrderMapper.selectOne(wrapper);
        int seq = 1;
        if (latest != null && latest.getOrderNo() != null
                && latest.getOrderNo().length() == datePrefix.length() + 6) {
            try {
                seq = Integer.parseInt(latest.getOrderNo().substring(datePrefix.length())) + 1;
            } catch (NumberFormatException ignored) {
            }
        }
        return datePrefix + String.format("%06d", seq);
    }

    private void fillDeliveryOwnerPreview(OrderManagePageVo record) {
        DeliveryOwnerPreviewVO preview = deliveryRuleConfigService.resolveDeliveryOwnerPreview(
            record.getUserId(), record.getStoreId()
        );
        record.setCurrentDeliveryOwnerType(preview.getOwnerType());
        record.setCurrentDeliveryOwnerName(preview.getOwnerName());
        record.setCurrentDeliveryOwnerRemark(preview.getOwnerRemark());
    }

    /**
     * 收款和交付会改变订单与质保事实，只允许已经领取该订单的实际经办人执行。
     * 数据范围用于读取和分派，不足以代表具备确认业务事实的操作资格。
     */
    private void assertCurrentHandler(CarOrder order) {
        if (order.getHandlerSysUserId() == null || !Objects.equals(order.getHandlerSysUserId(), SecurityUtils.getUserId())) {
            throw new ServiceException("请先领取订单，仅订单经办人可确认收款或交付");
        }
    }

    /**
     * 新购车订单必须按“定金—合同—尾款/首付差额”推进；旧的整单收款接口只为历史数据保留。
     */
    private boolean isStagedPurchaseOrder(CarOrder order) {
        return order != null
            && List.of("new_car", "used_car").contains(order.getOrderType())
            && (order.getDepositAmountCents() != null || StringUtils.hasText(order.getPurchaseStage()));
    }

    /** 免费车使用独立补贴与尾款事实，不能被历史整单收款接口重新解释为普通全款订单。 */
    private void assertNotFreeCarOrder(CarOrder order, String message) {
        if (order != null && PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            throw new ServiceException(message);
        }
    }

    /**
     * 未领取订单没有经办人和经办部门，不能用详情校验直接判断归属。此处严格复用数据范围策略：
     * 全部数据范围可领取，"仅本人"工作台可领取未分派任务，部门范围和无范围账号不可通过订单 ID 越权抢单。
     */
    private void assertUnassignedOrderClaimable(DepartmentTaskScopePolicy.Scope scope) {
        if (scope.type() == DepartmentTaskScopePolicy.ScopeType.ALL
            || (scope.type() == DepartmentTaskScopePolicy.ScopeType.SELF && scope.includeUnassigned())) {
            return;
        }
        throw new ServiceException("当前数据范围不允许领取未分派订单");
    }

    private void assertOrderAccessible(CarOrder order) {
        assertOrderAccessible(order, resolveDepartmentScope());
    }

    /**
     * 取消是订单终态。所有后台写入口必须在数据范围校验后调用该门禁，
     * 防止仅隐藏前端按钮仍可通过旧接口继续推进订单。
     */
    private void assertOrderNotCanceled(CarOrder order) {
        if (order != null && CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("订单已取消，只能查看，不能继续操作");
        }
    }

    private void assertOrderAccessible(CarOrder order, String requiredPermission) {
        assertOrderAccessible(order, resolveDepartmentScope(requiredPermission));
    }

    private void assertOrderAccessible(CarOrder order, DepartmentTaskScopePolicy.Scope departmentScope) {
        if (departmentScope.type() == DepartmentTaskScopePolicy.ScopeType.ALL) {
            return;
        }
        if (departmentScope.type() == DepartmentTaskScopePolicy.ScopeType.SELF
            && (Objects.equals(order.getHandlerSysUserId(), departmentScope.userId())
                || (departmentScope.includeUnassigned() && order.getHandlerSysUserId() == null))) {
            return;
        }
        if (departmentScope.type() == DepartmentTaskScopePolicy.ScopeType.DEPARTMENT) {
            if (Objects.equals(order.getHandlerDeptId(), departmentScope.deptId())) {
                return;
            }
            if (departmentScope.includeDescendants() && order.getHandlerDeptId() != null) {
                SysDept handlerDept = sysDeptMapper.selectDeptById(order.getHandlerDeptId());
                String ancestors = handlerDept == null ? null : handlerDept.getAncestors();
                if (ancestors != null && java.util.Arrays.asList(ancestors.split(","))
                    .contains(String.valueOf(departmentScope.deptId()))) {
                    return;
                }
            }
        }
        throw new ServiceException("无权访问当前订单数据");
    }

    private DepartmentTaskScopePolicy.Scope resolveDepartmentScope() {
        if (SecurityUtils.isAdmin()) {
            return DepartmentTaskScopePolicy.resolve("1", SecurityUtils.getUserId(), SecurityUtils.getDeptId());
        }
        String scope = SecurityUtils.getLoginUser().getUser().getRoles().stream()
            .map(role -> role.getDataScope())
            .filter(Objects::nonNull)
            .min((left, right) -> Integer.compare(scopePriority(left), scopePriority(right)))
            .orElse(null);
        return DepartmentTaskScopePolicy.resolve(scope, SecurityUtils.getUserId(), SecurityUtils.getDeptId());
    }

    private DepartmentTaskScopePolicy.Scope resolveDepartmentScope(String requiredPermission) {
        return DepartmentTaskScopePolicy.resolveCurrent(requiredPermission);
    }

    private int scopePriority(String scope) {
        if ("1".equals(scope)) return 1;
        if ("4".equals(scope)) return 2;
        if ("3".equals(scope)) return 3;
        if ("5".equals(scope)) return 4;
        return 100;
    }

    /**
     * 客户资料以 dist_user 为准，car_order_info 只保存车辆、价格、金融等订单事实快照。
     * 如果历史订单没有 customerUserId，则退回使用下单人 userId，兼容旧数据。
     */
    private void fillCustomerInfo(OrderDetailVo vo, CarOrder order) {
        Long customerUserId = order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
        if (customerUserId == null) {
            return;
        }
        DistUser customer = distUserService.getById(customerUserId);
        if (customer == null) {
            return;
        }
        vo.setCustomerName(resolveUserDisplayName(customer));
        vo.setCustomerPhone(customer.getPhone());
    }

    private String resolveUserDisplayName(DistUser user) {
        if (user == null) {
            return null;
        }
        if (StringUtils.hasText(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.hasText(user.getUsername())) {
            return user.getUsername().trim();
        }
        return String.valueOf(user.getId());
    }
}
