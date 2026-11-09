package com.ruoyi.server.service.impl;

import com.ruoyi.server.provider.contract.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistRegionPromotionApplication;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplateFieldMapping;
import com.ruoyi.server.entity.vo.AppContractDetailVO;
import com.ruoyi.server.entity.vo.AppContractSignCenterVO;
import com.ruoyi.server.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.server.entity.vo.ElectronicContractMiniProgramVO;
import com.ruoyi.server.entity.vo.RegionPromotionContractRebuildVO;
import com.ruoyi.server.entity.vo.QizongHistoryPreviewVO;
import com.ruoyi.server.entity.vo.QizongHistoryParticipantPreviewVO;
import com.ruoyi.server.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.server.entity.dto.ElectronicContractParticipantCallbackDTO;
import com.ruoyi.server.entity.dto.QizongFlowQueryResult;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.config.ContractSignProperties;
import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.ContractSignatureProgressStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistContractParticipantMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractTemplateFieldMappingMapper;
import com.ruoyi.server.service.ICarOrderService;
import com.ruoyi.server.service.IDistContractSignRecordService;
import com.ruoyi.server.service.IDistReferralRecordService;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistUserRoleService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.provider.contract.ElectronicSignProvider;
import com.ruoyi.server.provider.contract.ElectronicSignProviderRegistry;
import com.ruoyi.server.exceptions.ElectronicSignFlowCreationException;
import com.ruoyi.common.exception.ContractConfigurationException;
import com.ruoyi.server.service.MarketingManagerApplicationAuditService;
import com.ruoyi.server.service.IDistStoreEmploymentService;
import com.ruoyi.server.service.IDistRegionQualificationService;
import com.ruoyi.server.service.AgentActivationService;
import com.ruoyi.server.service.MarketingManagerOnboardingService;
import com.ruoyi.server.service.OwnerReferralProgramService;
import com.ruoyi.server.service.DistributorEligibilityService;
import com.ruoyi.server.service.VehicleReservationService;
import com.ruoyi.server.service.ContractConfigurationValidationService;
import com.ruoyi.server.service.PurchaseFeeFinalizationService;
import com.ruoyi.server.support.ContractFlowConfigResolver;
import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.extend.qizong.service.QizongTemplateMappingService;
import com.ruoyi.extend.qizong.service.impl.QizongElectronicSignProvider;
import com.ruoyi.extend.qizong.service.impl.QizongContractMappingFingerprint;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.core.text.Convert;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.time.DateTimeException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.apache.commons.lang3.StringUtils.defaultString;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * App 合同签署编排服务。
 *
 * <p>合同记录是用户确认动作的审计事实；经理资格、门店签约和订单进度等业务摘要由合同类型决定，
 * 在签署事务中同步更新，避免出现合同已签而业务状态仍停留在待签的短暂不一致。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DistContractSignRecordServiceImpl extends ServiceImpl<DistContractSignRecordMapper, DistContractSignRecord> implements IDistContractSignRecordService {

    private static final String CONFIRM_SOURCE_APP_MANUAL = "app_manual_confirm";
    private static final String SIGN_CHANNEL_MINIAPP = "miniapp";
    private static final String MANAGER_STATUS_EFFECTIVE = "effective";
    private static final String DEFAULT_PLATFORM_PARTY_A_NAME = "平台签约主体";
    private static final String LEGACY_PLATFORM_PARTY_A_NAME = "Platform contracting company";
    private static final String CAR_PURCHASE_CONTRACT_TITLE = "一车科技车辆购车买卖合同";
    private static final String DISTRIBUTOR_AUTHORIZATION_CONTRACT_TITLE = "一车科技购车客户分销商授权及转介绍奖励合同";
    private static final String MARKETING_MANAGER_CONTRACT_TITLE = "一车科技劳务合同";
    private static final String MARKETING_MANAGER_TEMPLATE_VERSION = "marketing-manager-labor-v1";
    private static final String OFFLINE_PROOF_PROVIDER = "offline_proof";
    private static final String OFFLINE_PROOF_CONFIRM_SOURCE = "admin_review";
    private static final String PROVIDER_STATUS_MANUAL_RECONCILIATION = "manual_reconciliation_required";
    /** 参与方终态不能被迟到的处理中或 ALL 回调覆盖。 */
    private static final List<String> PARTICIPANT_TERMINAL_STATUSES = List.of(
        "signed", "stopped", "rejected", "cancelled", "expired");
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private record HistoryParticipantMatch(ElectronicContractParticipantCallbackDTO remote, String role) { }
    private record HistoryBusinessBinding(DistUser signer, String businessName) { }
    private record HistoryFlowResolution(DistCompany company, DistContractSignRecord context,
                                         QizongFlowQueryResult flow) { }

    private final IDistUserService distUserService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistStoreService distStoreService;
    private final IDistReferralRecordService distReferralRecordService;
    private final ICarOrderService carOrderService;
    private final IBusinessOutboxService outboxService;
    private final DistContractParticipantMapper participantMapper;
    private final ElectronicSignProviderRegistry electronicSignProviderRegistry;
    private final IDistStoreEmploymentService storeEmploymentService;
    private final IDistRegionQualificationService regionQualificationService;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;
    private DistOrderMapper distOrderMapper;
    private final ObjectMapper objectMapper;
    private final QizongProperties qizongProperties;
    private final ContractSignProperties contractSignProperties;
    private final MarketingManagerApplicationAuditService marketingManagerApplicationAuditService;
    private final DistCompanyMapper distCompanyMapper;
    private final DistContractTemplateMapper distContractTemplateMapper;
    private final DistContractTemplateFieldMappingMapper distContractTemplateFieldMappingMapper;
    private final ContractFlowConfigResolver contractFlowConfigResolver;
    private final AgentActivationService agentActivationService;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;
    private final OwnerReferralProgramService ownerReferralProgramService;
    private final DistributorEligibilityService distributorEligibilityService;
    private final IDistRegionPromotionApplicationService regionPromotionService;
    private final QizongTemplateMappingService qizongTemplateMappingService;
    private final ContractConfigurationValidationService contractConfigurationValidationService;
    private final QizongElectronicSignProvider qizongElectronicSignProvider;
    private VehicleReservationService vehicleReservationService;

    @org.springframework.beans.factory.annotation.Autowired
    void setDistOrderMapper(DistOrderMapper distOrderMapper) {
        this.distOrderMapper = distOrderMapper;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setVehicleReservationService(VehicleReservationService vehicleReservationService) {
        this.vehicleReservationService = vehicleReservationService;
    }

    /**
     * 签约中心首页按合同类型和签约状态排序，聚合出待签数量、已签数量和合同卡片列表。
     */
    @Override
    public AppContractSignCenterVO getSignCenter(Long distUserId) {
        DistUser user = requireCurrentUser(distUserId);
        List<DistContractSignRecord> records = listUserRecords(user.getId());
        records.sort(buildRecordComparator());
        Long qualificationOrderId = distributorEligibilityService.getPromotionEligibility(user)
            .qualificationOrderId();

        int pendingCount = 0;
        int signedCount = 0;
        List<AppContractSignCenterVO.ContractCardVO> contractList = new ArrayList<>();
        for (DistContractSignRecord record : records) {
            // 旧流程按每笔订单生成授权合同；资格只需一份时，未发起签署的其他待签副本不再冒充必签项。
            if (isUnlaunchedPendingAuthorization(record)
                && (qualificationOrderId == null || !qualificationOrderId.equals(record.getBizId()))) {
                continue;
            }
            if (record.getContractStatus() == ContractStatus.PENDING_SIGN) {
                pendingCount++;
            }
            if (record.getContractStatus() == ContractStatus.SIGNED) {
                signedCount++;
            }
            AppContractSignCenterVO.ContractCardVO card = toCardVo(record);
            card.setQualificationContract(isDistributorAuthorization(record)
                && qualificationOrderId != null && qualificationOrderId.equals(record.getBizId()));
            contractList.add(card);
        }

        return AppContractSignCenterVO.builder()
                .pendingCount(pendingCount)
                .signedCount(signedCount)
                .contractList(contractList)
                .build();
    }

    private boolean isDistributorAuthorization(DistContractSignRecord record) {
        return record != null
            && record.getContractType() == ContractType.DISTRIBUTOR_AUTHORIZATION
            && record.getBizType() == ContractBizType.CAR_ORDER;
    }

    private boolean isUnlaunchedPendingAuthorization(DistContractSignRecord record) {
        if (!isDistributorAuthorization(record) || record.getContractStatus() != ContractStatus.PENDING_SIGN
            || isNotBlank(record.getProviderFlowId()) || isNotBlank(record.getProviderRequestId())) {
            return false;
        }
        String providerStatus = defaultString(record.getProviderStatus()).trim();
        return providerStatus.isEmpty() || "not_started".equalsIgnoreCase(providerStatus);
    }

    /**
     * 合同详情只允许当前用户查看自己的签约记录。
     */
    @Override
    public AppContractDetailVO getContractDetail(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        return toDetailVo(record);
    }

    /**
     * 首次打开合同详情时记录查看时间，后续重复进入不覆盖原始查看时刻。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO markViewed(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (record.getViewedAt() == null) {
            record.setViewedAt(LocalDateTime.now());
            updateById(record);
        }
        return toDetailVo(record);
    }

    /** 旧客户端手工确认入口已停用，所有新流程必须经过模拟签约或供应商回调。 */
    @Override
    public AppContractDetailVO confirmSigned(Long distUserId, Long recordId) {
        requireAccessibleRecord(distUserId, recordId);
        throw new ServiceException("App 手工确认签署已停用，只有通过校验的电子签回调才能使合同生效");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO preparePurchaseContract(Long distUserId, Long orderId) {
        DistUser owner = requireCurrentUser(distUserId);
        CarOrder order = carOrderService.getById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        CarOrderInfo feeInfo = carOrderInfoMapper.selectById(orderId);
        if (feeInfo != null && Integer.valueOf(2).equals(feeInfo.getContractFeeFlowVersion())) {
            // 领取调价也锁定此订单行，防止确认版本与新建合同快照交错。
            order = distOrderMapper.selectByIdForUpdate(orderId);
            if (order == null) throw new ServiceException("购车订单状态已变化，请刷新后重试");
        }
        if (!Objects.equals(resolveOrderOwnerUserId(order), distUserId)) {
            throw new ServiceException("只能由该订单的购车人本人生成购车合同");
        }
        if (!canSignPurchaseContract(order)) {
            throw new ServiceException(PaymentType.FREE_CAR.equals(order.getPaymentType())
                ? "免费车订单尚未绑定有效兑换资格，暂不能生成购车合同"
                : "请先支付购车定金，再生成购车合同");
        }
        assertContractQuoteConfirmed(order);
        if (PaymentType.FREE_CAR.equals(order.getPaymentType()) && vehicleReservationService != null) {
            vehicleReservationService.reserveForOrder(orderId, true);
        }
        DistContractSignRecord existing = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                .eq(DistContractSignRecord::getBizId, orderId)
                .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                .last("LIMIT 1"), false);
        if (existing != null) {
            contractConfigurationValidationService.validatePendingRecord(existing);
            refreshPendingPurchaseContractForGroup(existing, order);
            backfillPendingPurchaseFields(existing, order);
            ensureParticipants(existing);
            return toDetailVo(existing);
        }

        DistContractSignRecord record = new DistContractSignRecord();
        record.setContractNo("CP" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        record.setContractType(ContractType.CAR_PURCHASE);
        record.setContractTitle(CAR_PURCHASE_CONTRACT_TITLE);
        record.setContractStatus(ContractStatus.PENDING_SIGN);
        record.setSignatureProgressStatus(ContractSignatureProgressStatus.WAITING_OWNER);
        record.setUserId(distUserId);
        record.setBizType(ContractBizType.CAR_ORDER);
        record.setBizId(orderId);
        record.setTemplateVersion("pending-template-upload");
        record.setContentSnapshot(buildPurchaseContractSnapshot(order, owner));
        // 购车合同的甲方是订单门店所属的集团总部；门店仅保留为履约和提车信息。
        record.setPartyAName(resolvePurchaseContractPartyAName(order));
        record.setPartyBName(isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        record.setSignerName(record.getPartyBName());
        record.setSignerPhone(owner.getPhone());
        record.setSignerIdCardNo(owner.getIdCardNo());
        // 真实/模拟 Provider 在主体确定后由公司×合同模板快照统一解析；
        // 不读取本地流程配置或渠道配置作为前置条件。
        record.setProviderStatus("not_started");
        record.setArchiveStatus("waiting_signature");
        record.setSignChannel(SIGN_CHANNEL_MINIAPP);
        record.setCreateBy("owner:" + distUserId);
        applyPurchaseCompanySnapshot(record, order);
        if (!save(record)) throw new ServiceException("生成购车合同失败");
        ensureParticipants(record);
        return toDetailVo(record);
    }

    /**
     * 购车合同与分销权益授权必须分开签署。本方法只允许在关联购车合同已签后创建第二份合同，
     * 所以任何模板映射或企宗流程故障都不会回滚已经成立的购车合同。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO prepareDistributorAuthorizationContract(Long distUserId, Long orderId) {
        DistUser owner = requireCurrentUser(distUserId);
        // 同一车主不同订单的签署事件在事务内串行化，避免同时创建多份资格授权合同。
        distUserService.getOne(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getId, owner.getId())
            .last("FOR UPDATE"), false);
        distUserRoleService.getOne(new LambdaQueryWrapper<DistUserRole>()
            .eq(DistUserRole::getUserId, owner.getId())
            .last("FOR UPDATE"), false);

        CarOrder requestedOrder = carOrderService.getById(orderId);
        if (requestedOrder == null) {
            throw new ServiceException("购车订单不存在");
        }
        if (!Objects.equals(resolveOrderOwnerUserId(requestedOrder), owner.getId())) {
            throw new ServiceException("只能由该订单的购车人本人签署分销授权合同");
        }

        DistributorEligibilityService.PromotionEligibility eligibility =
            distributorEligibilityService.getPromotionEligibility(owner);
        DistUserRole role = distUserRoleService.getById(owner.getId());
        Long qualificationOrderId = eligibility.qualificationOrderId() != null
            ? eligibility.qualificationOrderId()
            : role != null ? role.getDistributorSourceOrderId() : null;
        if (qualificationOrderId == null) {
            qualificationOrderId = orderId;
        }
        CarOrder qualificationOrder = carOrderService.getById(qualificationOrderId);
        if (qualificationOrder == null
            || !Objects.equals(resolveOrderOwnerUserId(qualificationOrder), owner.getId())) {
            throw new ServiceException("当前推广资格订单不存在或不属于本人");
        }

        DistContractSignRecord existing = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractType, ContractType.DISTRIBUTOR_AUTHORIZATION)
                .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
                .eq(DistContractSignRecord::getBizId, qualificationOrderId)
                .eq(DistContractSignRecord::getUserId, owner.getId())
                .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                .last("LIMIT 1"), false);
        if (existing != null) {
            contractConfigurationValidationService.validatePendingRecord(existing);
            if (existing.getContractStatus() == ContractStatus.PENDING_SIGN) {
                ensureParticipants(existing);
            }
            return toDetailVo(existing);
        }
        if (!isPurchaseContractSigned(qualificationOrderId, owner.getId())) {
            throw new ServiceException("请先完成推广资格订单的购车合同签署，再签署分销授权合同");
        }

        DistContractSignRecord record = baseContract(owner, ContractType.DISTRIBUTOR_AUTHORIZATION,
            ContractBizType.CAR_ORDER, qualificationOrderId, DISTRIBUTOR_AUTHORIZATION_CONTRACT_TITLE);
        record.setContentSnapshot(buildDistributorAuthorizationSnapshot(qualificationOrder, owner));
        if (!save(record)) {
            throw new ServiceException("生成分销授权合同失败");
        }
        ensureParticipants(record);
        return toDetailVo(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void compensatePurchaseContractRefund(Long distUserId, Long orderId) {
        DistContractSignRecord record = getOne(
                new LambdaQueryWrapper<DistContractSignRecord>()
                        .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                        .eq(DistContractSignRecord::getBizId, orderId)
                        .eq(DistContractSignRecord::getUserId, distUserId)
                        .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                        .last("LIMIT 1"), false);
        if (record == null) {
            return;
        }
        if (record.getContractStatus() == ContractStatus.PENDING_SIGN) {
            record.setContractStatus(ContractStatus.CANCELLED);
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
            record.setProviderStatus("deposit_refunded");
        } else {
            // 已签电子合同不能删除或伪造为从未签署，保留归档证据并进入人工终止流程。
            record.setProviderStatus("termination_required");
        }
        record.setUpdateBy("deposit-refund-compensation");
        if (!updateById(record)) {
            throw new ServiceException("购车综合合同退款补偿失败");
        }
        // 免费车在合同待签阶段只是预占；合同取消后必须归还该实车，不能等待人工配车流程。
        if (record.getContractStatus() == ContractStatus.CANCELLED && vehicleReservationService != null) {
            vehicleReservationService.releaseForOrder(orderId, "购车合同取消，释放免费车预占");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO prepareMarketingManagerContract(Long distUserId) {
        DistUser user = requireCurrentUser(distUserId);
        assertMarketingManagerApplicantRole(user);
        DistUserRole role = distUserRoleService.getById(distUserId);
        /*
         * 已生效主管属于历史完成态，不应因为缺少早期合同记录或后来订单退款而被重新拉回待签。
         * 先返回已有已签记录；没有合同的历史主管则明确告知无需补签，避免继续向下新建待签合同。
         */
        if (role != null && MANAGER_STATUS_EFFECTIVE.equals(role.getMgrStatus())) {
            DistContractSignRecord effectiveContract = findActiveContract(
                ContractType.MARKETING_MANAGER, distUserId);
            if (effectiveContract != null) {
                return toDetailVo(effectiveContract);
            }
            throw new ServiceException("营销主管已生效，无需签署合同");
        }
        // 合同申请不能信任角色表缓存，必须按当前有效推荐订单实时校验。
        int completedOrders = distReferralRecordService.countMarketingManagerQualifiedOrders(distUserId);
        int target = role != null && MANAGER_STATUS_EFFECTIVE.equals(role.getMgrStatus())
            && role.getMgrTargetCount() != null ? role.getMgrTargetCount() : 3;
        if (completedOrders < target) {
            throw new ServiceException("完成" + target + "张有效购车推荐订单后才能申请营销主管");
        }
        DistCompany selectedCompany = marketingManagerOnboardingService.requireApprovedForContract(user);
        DistStore store = distStoreService.getById(user.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        if (role == null) {
            // 兼容历史推荐记录已达标但角色缓存从未创建的用户，保证申请时间和后续签约状态有落点。
            role = new DistUserRole();
            role.setUserId(distUserId);
            role.setMgrOrderCount(completedOrders);
            role.setMgrTargetCount(target);
            role.setMgrStatus("qualified");
            distUserRoleService.save(role);
        }
        DistContractSignRecord existing = findActiveContract(
                ContractType.MARKETING_MANAGER, distUserId);
        if (existing != null) {
            // 远端签署流程或参与方签署动作一旦发生，合同主体和正文快照必须保持原样；
            // App 重进签署页时只返回原合同，不能再按当前选店信息刷新快照。
            if (hasExternalEvidence(existing)) {
                return toDetailVo(existing);
            }
            contractConfigurationValidationService.validatePendingRecord(existing);
            refreshPendingMarketingManagerSnapshot(existing, user, store, selectedCompany,
                completedOrders, target);
            ensureParticipants(existing);
            marketingManagerApplicationAuditService.recordContractCreated(existing);
            return toDetailVo(existing);
        }
        DistContractSignRecord record = baseContract(user, ContractType.MARKETING_MANAGER,
                ContractBizType.DIST_USER_ROLE, distUserId, MARKETING_MANAGER_CONTRACT_TITLE);
        applyCompanySnapshot(record, selectedCompany);
        // 甲方名称必须保留企宗企业主体名称；门店展示名称写入业务快照，不能覆盖法律主体快照。
        if (!"qizong".equals(record.getProviderCode())) {
            record.setTemplateVersion(MARKETING_MANAGER_TEMPLATE_VERSION);
        }
        record.setContentSnapshot(buildMarketingManagerStoreSnapshot(
            user, store, selectedCompany, completedOrders, target));
        if (!save(record)) throw new ServiceException("生成营销主管劳务合作协议失败");
        marketingManagerOnboardingService.markContractPending(distUserId);
        ensureParticipants(record);
        marketingManagerApplicationAuditService.recordContractCreated(record);
        return toDetailVo(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO prepareRegionOperationContract(Long distUserId) {
        DistUser agent = requireCurrentUser(distUserId);
        boolean provinceAgent = agent.getRoleType() == com.ruoyi.server.enums.DistUserRoleType.PROVINCE_AGENT;
        boolean cityAgent = agent.getRoleType() == com.ruoyi.server.enums.DistUserRoleType.CITY_AGENT;
        boolean districtAgent = agent.getRoleType() == com.ruoyi.server.enums.DistUserRoleType.DISTRICT_AGENT;
        if (!provinceAgent && !cityAgent && !districtAgent) {
            throw new ServiceException("只有省、市或区县代理账号可以生成分公司经营协议");
        }
        agentActivationService.ensurePreparing(distUserId);
        ContractType contractType = provinceAgent ? ContractType.PROVINCE_OPERATION
            : cityAgent ? ContractType.CITY_OPERATION : ContractType.DISTRICT_OPERATION;
        DistContractSignRecord existing = findActiveContract(contractType, distUserId);
        if (existing != null) {
            contractConfigurationValidationService.validatePendingRecord(existing);
            agentActivationService.bindContract(distUserId, existing);
            ensureParticipants(existing);
            return toDetailVo(existing);
        }
        // 历史通用 regional_operation 合同不再作为新合同复用，避免继续命中已废弃的通用模板。
        DistContractSignRecord legacy = findActiveContract(ContractType.REGION_OPERATION, distUserId);
        if (legacy != null) {
            if (legacy.getContractStatus() == ContractStatus.SIGNED || hasExternalEvidence(legacy)) {
                agentActivationService.bindContract(distUserId, legacy);
                return toDetailVo(legacy);
            }
            legacy.setContractStatus(ContractStatus.CANCELLED);
            legacy.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
            legacy.setProviderStatus("superseded_by_level_template");
            legacy.setRemark("已按省、市、区县独立企宗模板升级，保留原待签记录供审计");
            legacy.setUpdateBy("regional-template-split");
            updateById(legacy);
            participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, legacy.getId()));
        }
        DistContractSignRecord record = baseContract(agent, contractType,
                ContractBizType.DIST_USER_ROLE, distUserId, regionalContractTitle(contractType));
        DistCompany agentCompany = distCompanyMapper.selectById(agent.getCompanyId());
        applyRegionOperationSnapshot(record, agentCompany);
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("agentUserId", distUserId);
        snapshot.put("signerName", defaultString(record.getSignerName()));
        snapshot.put("signerPhone", defaultString(record.getSignerPhone()));
        snapshot.put("signerIdCardNo", defaultString(record.getSignerIdCardNo()));
        snapshot.put("companyId", agentCompany.getId());
        snapshot.put("companyName", agentCompany.getCompanyName());
        snapshot.put("groupCompanyId", record.getPartyACompanyId());
        snapshot.put("organizationLevel", provinceAgent ? "province" : cityAgent ? "city" : "district");
        snapshot.put("provinceName", defaultString(agent.getProvinceName()));
        snapshot.put("cityName", defaultString(agent.getCityName()));
        snapshot.put("districtName", defaultString(agent.getDistrictName()));
        record.setContentSnapshot(writeSnapshot(snapshot));
        if (!save(record)) {
            throw new ServiceException("生成分公司经营协议失败");
        }
        agentActivationService.bindContract(distUserId, record);
        ensureParticipants(record);
        return toDetailVo(record);
    }

    /**
     * 原申请门店为已审批的区域资格申请生成经营协议。
     *
     * <p>这里刻意以申请门店负责人作为个人签署人，而不是尚未启用的代理账号。目标分公司只
     * 用于确定合同快照和企宗模板级别；合同甲方始终是集团主体。主体修复、旧待签合同作废和
     * 新合同创建处于同一事务中，避免出现申请已换绑但合同仍冻结旧主体的中间状态。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO prepareRegionPromotionContract(Long storeUserId, Long applicationId) {
        DistUser applicant = requireCurrentUser(storeUserId);
        DistRegionPromotionApplication snapshot = regionPromotionService.requireApplication(applicationId);
        if (!Objects.equals(snapshot.getApplicantUserId(), storeUserId)) {
            throw new ServiceException("只有原申请门店负责人可以生成经营协议");
        }

        DistRegionPromotionApplication application = regionPromotionService.repairAndValidateContractBinding(
            applicationId, () -> hasRegionPromotionExternalEvidence(applicationId));
        DistUser agent = application.getAgentUserId() == null ? null : distUserService.getById(application.getAgentUserId());
        if (agent == null) {
            throw new ServiceException("资格申请尚未绑定代理账号，无法生成经营协议");
        }
        DistCompany businessCompany = application.getTargetCompanyId() == null ? null
            : distCompanyMapper.selectById(application.getTargetCompanyId());
        if (businessCompany == null) {
            throw new ServiceException("资格申请未绑定有效分公司主体");
        }
        ContractType contractType = regionPromotionContractType(application.getTargetLevel());
        DistContractSignRecord existing = findRegionPromotionContract(applicationId);
        if (existing != null && isReusableRegionPromotionContract(existing, contractType, application)) {
            contractConfigurationValidationService.validatePendingRecord(existing);
            regionPromotionService.markContractPrepared(applicationId, existing.getId());
            ensureParticipants(existing);
            return toDetailVo(existing);
        }
        if (existing != null) {
            if (hasExternalEvidence(existing)) {
                throw new ServiceException("电子签流程已发起，主体不能自动调整，请联系管理员核查。");
            }
            cancelUnstartedRegionPromotionContract(existing);
            regionPromotionService.clearUnstartedContractBinding(applicationId, existing.getId());
        }

        DistContractSignRecord record = baseContract(applicant, contractType,
            ContractBizType.REGION_PROMOTION_APPLICATION, applicationId,
            regionalContractTitle(application.getTargetLevel()), false);
        applyRegionPromotionSnapshot(record, businessCompany);
        Map<String, Object> contractSnapshot = new java.util.LinkedHashMap<>();
        contractSnapshot.put("applicationId", applicationId);
        contractSnapshot.put("agentUserId", agent.getId());
        contractSnapshot.put("signerName", defaultString(record.getSignerName()));
        contractSnapshot.put("signerPhone", defaultString(record.getSignerPhone()));
        contractSnapshot.put("signerIdCardNo", defaultString(record.getSignerIdCardNo()));
        contractSnapshot.put("partyAName", record.getPartyAName());
        contractSnapshot.put("targetCompanyId", businessCompany.getId());
        contractSnapshot.put("targetCompanyName", defaultString(businessCompany.getCompanyName()));
        contractSnapshot.put("targetLevel", application.getTargetLevel());
        contractSnapshot.put("provinceName", defaultString(application.getProvinceName()));
        contractSnapshot.put("cityName", defaultString(application.getCityName()));
        contractSnapshot.put("districtName", defaultString(application.getDistrictName()));
        record.setContentSnapshot(writeSnapshot(contractSnapshot));
        if (!save(record)) {
            throw new ServiceException("生成区域经营协议失败");
        }
        regionPromotionService.markContractPrepared(applicationId, record.getId());
        ensureParticipants(record);
        return toDetailVo(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ElectronicContractLaunchVO startRegionPromotionSigning(Long storeUserId, Long applicationId) {
        DistContractSignRecord record = requireRegionPromotionContractForApplicant(storeUserId, applicationId);
        return startSigning(storeUserId, record.getId());
    }

    @Override
    public ElectronicContractLaunchVO getRegionPromotionSigningSession(Long storeUserId, Long applicationId) {
        DistContractSignRecord record = requireRegionPromotionContractForApplicant(storeUserId, applicationId);
        return getSigningSession(storeUserId, record.getId());
    }

    /**
     * 后台受控重建只处理区域资格申请合同。企宗旧流程必须先撤销，随后以 CAS 取消本地合同、
     * 解除申请绑定并生成新合同；旧合同、流程号和参与方全部保留用于审计。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public RegionPromotionContractRebuildVO rebuildRegionPromotionContract(Long recordId, Long operatorId,
                                                                            String reason) {
        if (!isNotBlank(reason) || reason.trim().length() > 500) {
            throw new ServiceException("重建原因不能为空且不能超过500个字符");
        }
        DistContractSignRecord oldRecord = getById(recordId);
        if (oldRecord == null) {
            throw new ServiceException("合同记录不存在");
        }
        if (oldRecord.getBizType() != ContractBizType.REGION_PROMOTION_APPLICATION
            || !ContractType.isRegionalOperation(oldRecord.getContractType())) {
            throw new ServiceException("只有区域资格申请的经营协议可以执行受控重建");
        }
        if (oldRecord.getContractStatus() == ContractStatus.SIGNED) {
            throw new ServiceException("已签署合同不能重建");
        }
        DistContractSignRecord active = findRegionPromotionContract(oldRecord.getBizId());
        if (oldRecord.getContractStatus() == ContractStatus.CANCELLED
            && active != null && !Objects.equals(active.getId(), oldRecord.getId())) {
            return rebuildResult(oldRecord, active);
        }
        long signedParticipants = participantMapper.selectCount(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, recordId)
            .eq(DistContractParticipant::getSignStatus, "signed"));
        if (signedParticipants > 0) {
            throw new ServiceException("已有参与方完成签署，不能重建合同");
        }
        if (!"qizong".equals(oldRecord.getProviderCode())) {
            throw new ServiceException("区域经营协议未冻结为企宗电子签，不能执行企宗流程重建");
        }
        if (isNotBlank(oldRecord.getProviderFlowId())) {
            // 即使拒签、过期回调已把本地合同置为 cancelled，也必须先向企宗执行幂等撤销。
            // 只有外部确认撤销后，旧流程证据才会被标记为受控重建并允许生成新合同。
            electronicSignProviderRegistry.require("qizong").cancelFlow(oldRecord);
        }
        int cancelled = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .eq(DistContractSignRecord::getContractStatus, oldRecord.getContractStatus())
            .set(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
            .set(DistContractSignRecord::getSignatureProgressStatus, ContractSignatureProgressStatus.TERMINAL)
            .set(DistContractSignRecord::getProviderStatus, "admin_rebuild_cancelled")
            .set(DistContractSignRecord::getProviderRequestId, oldRecord.getProviderRequestId())
            .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveStatus, "not_required")
            .set(DistContractSignRecord::getRemark, "后台受控重建：" + reason.trim())
            .set(DistContractSignRecord::getUpdateBy, "admin:" + operatorId));
        if (cancelled != 1) {
            throw new ServiceException("合同状态已变化，请刷新后重试");
        }
        participantMapper.update(null, new LambdaUpdateWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, recordId)
            .ne(DistContractParticipant::getSignStatus, "signed")
            .set(DistContractParticipant::getSignStatus, "cancelled")
            .set(DistContractParticipant::getFailureReason, "后台受控重建：" + reason.trim())
            .set(DistContractParticipant::getUpdateTime, LocalDateTime.now()));
        regionPromotionService.resetContractForAdminRebuild(
            oldRecord.getBizId(), oldRecord.getId(), operatorId, reason);
        AppContractDetailVO rebuilt = prepareRegionPromotionContract(oldRecord.getUserId(), oldRecord.getBizId());
        DistContractSignRecord newRecord = getById(rebuilt.getId());
        return rebuildResult(oldRecord, newRecord);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelPendingMarketingManagerContract(Long distUserId) {
        if (distUserId == null) {
            return;
        }
        DistContractSignRecord record = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractType, ContractType.MARKETING_MANAGER)
                .eq(DistContractSignRecord::getBizId, distUserId)
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .last("LIMIT 1"), false);
        if (record != null) {
            record.setContractStatus(ContractStatus.CANCELLED);
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
            record.setProviderStatus("qualification_lost");
            record.setUpdateBy("manager-qualification-compensation");
            if (!updateById(record)) {
                throw new ServiceException("撤销待签门店合作协议失败");
            }
            marketingManagerApplicationAuditService.recordContractCancelled(distUserId, "营销主管资格失效，已撤销待签协议");
        }
        marketingManagerOnboardingService.rollbackForQualificationLoss(distUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO prepareStoreCooperationContract(Long distUserId, Long storeId) {
        DistUser user = requireCurrentUser(distUserId);
        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        if (!Objects.equals(store.getUserId(), distUserId)) {
            throw new ServiceException("只有门店负责人本人可以发起门店合作合同");
        }
        DistContractSignRecord existing = findActiveContract(ContractType.STORE_COOPERATION, storeId);
        if (existing != null) {
            contractConfigurationValidationService.validatePendingRecord(existing);
            backfillPendingUserCompanySnapshot(existing, user);
            if (existing.getContractStatus() == ContractStatus.PENDING_SIGN && !hasExternalEvidence(existing)) {
                existing.setPartyBName(firstNonBlank(existing.getSignerName(), user.getRealName(), user.getUsername()));
                existing.setUpdateBy("store-contract-party-snapshot");
                if (!updateById(existing)) throw new ServiceException("更新门店合作合同乙方快照失败");
            }
            ensureParticipants(existing);
            return toDetailVo(existing);
        }
        DistContractSignRecord record = baseContract(user, ContractType.STORE_COOPERATION,
                ContractBizType.DIST_STORE, storeId, "一车科技城市标准门店合作服务协议");
        record.setPartyBName(firstNonBlank(record.getSignerName(), user.getRealName(), user.getUsername()));
        record.setContentSnapshot(writeSnapshot(java.util.Map.of(
                "storeId", storeId, "storeName", store.getStoreName(),
                "signerName", defaultString(record.getSignerName()),
                "signerPhone", defaultString(record.getSignerPhone()),
                "signerIdCardNo", defaultString(record.getSignerIdCardNo()),
                "location", defaultString(store.getLocation()),
                "referrerUserId", store.getReferrerUserId() == null ? 0L : store.getReferrerUserId())));
        if (!save(record)) throw new ServiceException("生成门店合作合同失败");
        store.setContractStatus(ContractStatus.PENDING_SIGN.getCode());
        distStoreService.updateById(store);
        ensureParticipants(record);
        return toDetailVo(record);
    }

    /**
     * 后台审核线下签约证明后的合同生效入口。
     *
     * <p>线下证明已经是双方完成签署后的凭据，因此不再创建第三方签署流程，也不投递电子合同归档任务。
     * 但门店摘要同步和签约领域事件仍必须复用统一收口，保证荐店奖励、区域资格与电子签约的口径一致。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveOfflineStoreContractProof(Long storeId, String proofUrls) {
        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        if (!isNotBlank(proofUrls)) {
            throw new ServiceException("门店未上传签约证明，无法审核");
        }
        DistContractSignRecord record = findActiveContract(ContractType.STORE_COOPERATION, storeId);
        if (record != null && record.getContractStatus() == ContractStatus.SIGNED) {
            throw new ServiceException("门店合作合同已生效，无需重复审核");
        }
        if (record != null && isNotBlank(record.getProviderFlowId())) {
            // 外部流程一旦发起，不能再用线下附件覆盖其法律证据；须先由合同流程处理完毕或作废。
            throw new ServiceException("门店已发起电子签流程，无法审核线下签约证明");
        }

        LocalDateTime signedAt = LocalDateTime.now();
        if (record == null) {
            if (store.getUserId() == null) {
                throw new ServiceException("门店未绑定管理员，无法生成门店合作合同");
            }
            DistUser manager = requireCurrentUser(store.getUserId());
            record = baseContract(manager, ContractType.STORE_COOPERATION,
                ContractBizType.DIST_STORE, storeId, "一车科技城市标准门店合作服务协议", false);
            applyOfflineStoreContractPlatformSnapshot(record);
            record.setPartyBName(firstNonBlank(record.getSignerName(), manager.getRealName(), manager.getUsername()));
            record.setContentSnapshot(writeSnapshot(java.util.Map.of(
                "storeId", storeId, "storeName", store.getStoreName(),
                "signerName", defaultString(record.getSignerName()),
                "signerPhone", defaultString(record.getSignerPhone()),
                "signerIdCardNo", defaultString(record.getSignerIdCardNo()),
                "location", defaultString(store.getLocation()),
                "referrerUserId", store.getReferrerUserId() == null ? 0L : store.getReferrerUserId())));
            applyOfflineProofSignature(record, proofUrls, signedAt);
            if (!save(record)) {
                throw new ServiceException("创建线下门店合作合同失败");
            }
            ensureParticipants(record);
            completeActivatedContract(record, false);
            return;
        }

        int activated = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, record.getId())
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .set(DistContractSignRecord::getContractUrl, proofUrls)
            .set(DistContractSignRecord::getEvidenceUrl, proofUrls)
            .set(DistContractSignRecord::getProviderCode, OFFLINE_PROOF_PROVIDER)
            .set(DistContractSignRecord::getProviderStatus, "completed")
            .set(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .set(DistContractSignRecord::getSignedAt, signedAt)
            .set(DistContractSignRecord::getViewedAt, record.getViewedAt() == null ? signedAt : record.getViewedAt())
            .set(DistContractSignRecord::getConfirmSource, OFFLINE_PROOF_CONFIRM_SOURCE)
            .set(DistContractSignRecord::getSignChannel, "admin")
            .set(DistContractSignRecord::getArchiveStatus, "not_required")
            .set(DistContractSignRecord::getArchiveNextRetryAt, null)
            .set(DistContractSignRecord::getArchiveError, null));
        if (activated != 1) {
            throw new ServiceException("合同状态已变化，请刷新后重试");
        }
        applyOfflineProofSignature(record, proofUrls, signedAt);
        completeActivatedContract(record, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO prepareAreaAuthorizationContract(Long distUserId) {
        throw new ServiceException("历史区域授权合同已合并为省级代理合作合同，请通过代理开通流程发起签约");
    }

    @Override
    @Transactional(rollbackFor = Exception.class, noRollbackFor = ElectronicSignFlowCreationException.class)
    public ElectronicContractLaunchVO startSigning(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            return blockedLaunch(record, terminalFailureMessage(record));
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return ElectronicContractLaunchVO.builder()
                    .recordId(record.getId()).mode("COMPLETED").providerCode(record.getProviderCode())
                    .providerName(providerName(record.getProviderCode())).channelVersion(record.getElectronicSignChannelVersion())
                    .remoteStage(remoteStage(record)).message("合同已签署，归档状态以后台处理结果为准").actionEnabled(false)
                    .providerFlowId(record.getProviderFlowId())
                    .contractStatus(record.getContractStatus().getCode()).build();
        }
        if (isUnlaunchedPendingAuthorization(record)) {
            DistUser signer = distUserService.getById(distUserId);
            Long qualificationOrderId = distributorEligibilityService.getPromotionEligibility(signer)
                .qualificationOrderId();
            if (qualificationOrderId == null || !qualificationOrderId.equals(record.getBizId())) {
                throw new ServiceException("这份授权合同对应其他订单；请签署标记为推广资格的合同即可");
            }
        }
        if (PROVIDER_STATUS_MANUAL_RECONCILIATION.equals(record.getProviderStatus())) {
            return blockedLaunch(record, "企宗电子签流程创建结果待人工核对，已禁止重复发起");
        }
        contractConfigurationValidationService.validatePendingRecord(record);
        boolean simulatedRegionOperation = isRegionOperationSimulation(record);
        /*
         * 区域资格申请的合同快照已经在 prepareRegionPromotionContract 中按“集团甲方 +
         * 目标分公司级别模板 + 原申请人个人”冻结。这里的 record.userId 是原申请门店，
         * 不能再把门店的 store 主体带入通用快照回填；否则区县协议会被错误解析为
         * district_operation + store，并误报缺少模板。该保护对企宗真实签署和历史模拟
         * 签署均生效，避免 Provider 不同导致主体规则漂移。
         */
        boolean regionPromotionApplication = record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION
            && ContractType.isRegionalOperation(record.getContractType());
        if (record.getContractType() == ContractType.CAR_PURCHASE) {
            CarOrder order = carOrderService.getById(record.getBizId());
            if (order == null || !canSignPurchaseContract(order)) {
                throw new ServiceException(order != null && PaymentType.FREE_CAR.equals(order.getPaymentType())
                    ? "免费车订单未绑定有效兑换资格，暂不能签署合同"
                    : "购车定金支付成功后才能签署合同");
            }
            assertContractQuoteConfirmed(order);
            refreshPendingPurchaseContractForGroup(record, order);
            backfillPendingPurchaseFields(record, order);
            assertPurchaseContractUsesGroupSubject(record);
        } else if (record.getContractType() == ContractType.DISTRIBUTOR_AUTHORIZATION
            && !isPurchaseContractSigned(record.getBizId(), record.getUserId())) {
            throw new ServiceException("关联购车合同尚未完成签署，不能发起分销授权签署");
        } else if (!simulatedRegionOperation && !regionPromotionApplication
            && record.getContractType() != ContractType.MARKETING_MANAGER) {
            backfillPendingUserCompanySnapshot(record, distUserService.getById(record.getUserId()));
        }
        if (regionPromotionApplication && "qizong".equals(record.getProviderCode())
            && !isNotBlank(record.getProviderFlowId())) {
            refreshPendingRegionPromotionSignerIdentity(record);
        }
        /*
         * 区域经营协议必须保留创建时冻结的“集团甲方 + 目标分公司模板 + 个人签署人”快照，
         * 不允许通用补齐逻辑按 record.userId 覆盖主体或模板角色键。
         * 企宗真实签署仍由 assertQizongSigningReady 收口校验集团主体资料。
         */
        assertMarketingManagerStillQualified(record);
        List<DistContractParticipant> participants = ensureParticipants(record);
        // 模拟签署和真实电子签必须使用同一参与人校验，避免开发开关成为越权签署入口。
        DistContractParticipant current = participants.stream()
                .filter(item -> Objects.equals(item.getParticipantUserId(), distUserId))
                .findFirst()
                .orElseThrow(() -> new ServiceException("当前用户不是该合同的授权经办人"));
        if (record.getContractType() == ContractType.CAR_PURCHASE
                && "signed".equalsIgnoreCase(current.getSignStatus())) {
            return blockedLaunch(record, "您已完成签署，等待甲方签署；可查看合同");
        }
        // 模拟开关是测试环境的全局开关：购车合同和代理经营协议都应复用本地签署闭环。
        // 代理经营协议仅额外需要跳过通用公司快照回填，避免覆盖其创建时冻结的甲乙方信息。
        if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            if (!isSimulationPermitted()) {
                throw new ServiceException("该合同已冻结为本地模拟签署，请在受保护的模拟环境完成或取消合同");
            }
            return simulateSigning(record, participants);
        }
        if (!isNotBlank(record.getProviderFlowId())) {
            assertQizongSigningReady(record);
            freezeRelativeDates(record);
            record = ensureProviderFlow(record, participants);
        } else if (regionPromotionApplication
            && QizongTemplateMappingService.PROVIDER_CODE.equals(record.getProviderCode())
            && !hasCompleteRegionPromotionSigningSnapshot(record)) {
            throw new ContractConfigurationException("ADMIN_REBUILD_REQUIRED",
                "当前合同仍绑定旧版企宗流程，模板或字段配置已变更；请后台重建区域经营协议后再签署",
                Map.of("recordId", record.getId(), "action", "ADMIN_REBUILD_REGION_PROMOTION"));
        }
        if ("document_creating".equals(record.getProviderStatus())) {
            // 兼容历史文档准备状态；企宗模板发起本身不再创建独立文档。
            return ElectronicContractLaunchVO.builder().recordId(record.getId()).mode("PREPARING").providerCode(record.getProviderCode())
                .providerName(providerName(record.getProviderCode())).channelVersion(record.getElectronicSignChannelVersion())
                .remoteStage(remoteStage(record)).message("合同文档正在企宗电子签合成，请稍后刷新").actionEnabled(false)
                .providerFlowId(record.getProviderFlowId()).contractStatus(record.getContractStatus().getCode()).build();
        }
        if ("document_failed".equals(record.getProviderStatus())) {
            return blockedLaunch(record, "企宗电子签合同文档合成失败，请联系管理员处理");
        }
        String miniProgramPath;
        try {
            miniProgramPath = electronicSignProviderRegistry.require(record.getProviderCode())
                .createMiniProgramPath(record, current);
        } catch (RuntimeException exception) {
            // 企宗流程已创建并在本事务内保存；签署链接失败不能回滚流程号，
            // 否则 App 重试会再次创建远端合同。保留流程号，下一次只重新获取签署入口。
            return blockedLaunch(record, "企宗合同已创建，签署入口暂不可用，请稍后重试："
                + firstNonBlank(exception.getMessage(), "未知错误"));
        }
        if (ContractType.isRegionalOperation(record.getContractType())
            && record.getBizType() != ContractBizType.REGION_PROMOTION_APPLICATION) {
            agentActivationService.markSigning(distUserId, record.getId());
        }
        if (record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION) {
            // 只有成功取得当前用户的短时签署地址，区域申请才真正进入 signing。
            // 文档合成中或供应商异常都必须保留原状态，避免 App 把“准备中”误解为已进入签署。
            regionPromotionService.markContractSigning(record.getBizId(), record.getId());
        }
        String miniProgramOriginalId = qizongProperties.effectiveMiniProgramOriginalId();
        log.debug("电子签微信小程序跳转参数已准备：contractId={}, originalIdPrefix={}, originalIdType={}, pathLength={}",
            record.getId(), safePrefix(miniProgramOriginalId), miniProgramIdType(miniProgramOriginalId),
            miniProgramPath == null ? 0 : miniProgramPath.length());
        return ElectronicContractLaunchVO.builder()
                .recordId(record.getId())
                .mode("QIZONG_MINIPROGRAM")
                .providerCode(record.getProviderCode())
                .providerName(providerName(record.getProviderCode()))
                .channelVersion(record.getElectronicSignChannelVersion())
                .remoteStage(remoteStage(record))
                .message("即将跳转企宗电子签微信小程序完成身份核验与签署")
                .actionEnabled(true)
                .providerFlowId(record.getProviderFlowId())
                .miniProgram(ElectronicContractMiniProgramVO.builder()
                    .appId(qizongProperties.getMiniProgramAppId())
                    .originalId(miniProgramOriginalId)
                    .path(miniProgramPath)
                    .type(0)
                    .build())
                .contractStatus(record.getContractStatus().getCode())
                .build();
    }

    @Override
    public ElectronicContractLaunchVO getSigningSession(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        // 已签合同的主体、模板和签署证据均已冻结；查看归档时不应再按当前配置校验待签快照。
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return ElectronicContractLaunchVO.builder()
                .recordId(record.getId())
                .mode("COMPLETED")
                .providerCode(record.getProviderCode())
                .providerName(providerName(record.getProviderCode()))
                .channelVersion(record.getElectronicSignChannelVersion())
                .remoteStage(remoteStage(record))
                .message("合同已签署，可查看合同内容；归档状态以后台处理结果为准")
                .actionEnabled(false)
                .providerFlowId(record.getProviderFlowId())
                .contractStatus(record.getContractStatus().getCode())
                .build();
        }
        boolean currentParticipantSigned = participantMapper.selectCount(new LambdaQueryWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId())
                    .eq(DistContractParticipant::getParticipantUserId, distUserId)
                    .eq(DistContractParticipant::getSignStatus, "signed")) > 0;
        if (currentParticipantSigned && record.getContractStatus() != ContractStatus.SIGNED) {
            if (record.getContractType() == ContractType.CAR_PURCHASE) {
                return blockedLaunch(record, "您已完成签署，等待甲方签署；可查看合同");
            }
            if (record.getContractType() == ContractType.MARKETING_MANAGER) {
                return blockedLaunch(record, "您已完成劳务合同签署，等待其他签署方完成；可查看合同");
            }
        }
        try {
            contractConfigurationValidationService.validatePendingRecord(record);
        } catch (ContractConfigurationException exception) {
            return blockedLaunch(record, exception.getMessage(), exception.getErrorCode(),
                exception.getContext().get("action") == null ? null : String.valueOf(exception.getContext().get("action")));
        }
        String mode;
        boolean enabled = false;
        String message;
        String errorCode = null;
        String action = null;
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            mode = "BLOCKED";
            message = terminalFailureMessage(record);
        } else if (PROVIDER_STATUS_MANUAL_RECONCILIATION.equals(record.getProviderStatus())) {
            mode = "BLOCKED";
            message = "企宗电子签流程创建结果待人工核对，暂不可重复发起";
        } else if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            mode = "SIMULATION";
            enabled = isSimulationPermitted();
            message = enabled ? "当前合同使用测试环境模拟签署" : "该合同冻结为模拟签署，但当前环境不允许模拟";
        } else if ("document_creating".equals(record.getProviderStatus())) {
            mode = "PREPARING";
            message = "合同文档正在企宗电子签合成，请稍后刷新";
        } else if ("document_failed".equals(record.getProviderStatus())) {
            mode = "BLOCKED";
            message = "企宗电子签合同文档合成失败，请联系管理员处理";
        } else if ("qizong".equals(record.getProviderCode())) {
            try {
                contractConfigurationValidationService.validateRuntimeReadiness();
                mode = "QIZONG_MINIPROGRAM";
                enabled = true;
                message = "可跳转企宗电子签微信小程序完成签署";
            } catch (ContractConfigurationException exception) {
                mode = "BLOCKED";
                message = exception.getMessage();
                errorCode = exception.getErrorCode();
                action = exception.getContext().get("action") == null ? null
                    : String.valueOf(exception.getContext().get("action"));
            }
        } else {
            mode = "BLOCKED";
            message = "合同未冻结可用电子签渠道，请联系管理员处理";
        }
        return ElectronicContractLaunchVO.builder().recordId(record.getId()).mode(mode)
            .providerCode(record.getProviderCode()).providerName(providerName(record.getProviderCode()))
            .channelVersion(record.getElectronicSignChannelVersion()).remoteStage(remoteStage(record))
            .message(message).errorCode(errorCode).action(action).actionEnabled(enabled)
            .contractStatus(getContractStatusCode(record.getContractStatus())).build();
    }

    private DistContractSignRecord ensureProviderFlow(DistContractSignRecord record,
                                                      List<DistContractParticipant> participants) {
        String providerCode = isNotBlank(record.getProviderCode()) ? record.getProviderCode() : resolveSignProviderCode();
        ElectronicSignProvider provider = electronicSignProviderRegistry.require(providerCode);
        int claimed = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .and(wrapper -> wrapper.isNull(DistContractSignRecord::getProviderFlowId)
                        .or().eq(DistContractSignRecord::getProviderFlowId, ""))
                .set(DistContractSignRecord::getProviderCode, providerCode)
                .set(DistContractSignRecord::getProviderStatus, "creating"));
        if (claimed != 1) {
            DistContractSignRecord latest = getById(record.getId());
            if (latest == null || latest.getContractStatus() == ContractStatus.CANCELLED) {
                throw new ServiceException("合同已取消，不能继续签署");
            }
            if (!isNotBlank(latest.getProviderFlowId())) {
                throw new ServiceException("电子签流程正在发起，请稍后重试");
            }
            return latest;
        }

        /*
         * creating 状态在当前事务内持有数据库行锁，只有抢占成功的请求能产生外部流程。
         * 供应商调用失败会回滚抢占状态；成功后再以 creating 为条件固化唯一流程 ID。
         */
        record.setProviderCode(providerCode);
        record.setProviderStatus("creating");
        String providerFlowId;
        try {
            refreshPendingTemplateMappingSnapshot(record);
            providerFlowId = provider.createAndStartFlow(record, participants);
        } catch (ElectronicSignFlowCreationException exception) {
            if (exception.isReconciliationRequired()) {
                markCreationReconciliation(record, exception.getProviderFlowId(),
                    exception.getProviderRequestId(), exception.getMessage());
            } else {
                // 企宗尚未返回创建结果时，模板/参数错误可以安全回滚 creating 抢占，允许修正后重试。
                markCurrentTransactionRollbackOnly();
            }
            throw exception;
        }
        int saved = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderStatus, "creating")
                .and(wrapper -> wrapper.isNull(DistContractSignRecord::getProviderFlowId)
                        .or().eq(DistContractSignRecord::getProviderFlowId, ""))
                .set(DistContractSignRecord::getProviderFlowId, providerFlowId)
                .set(DistContractSignRecord::getProviderDocumentId, record.getProviderDocumentId())
                .set(DistContractSignRecord::getProviderRequestId, record.getProviderRequestId())
                .set(DistContractSignRecord::getProviderCallbackCustomerDataHash,
                    record.getProviderCallbackCustomerDataHash())
                .set(DistContractSignRecord::getProviderStatus,
                    defaultString(record.getProviderStatus(), "signing"))
                .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
                .set(DistContractSignRecord::getProviderCode, providerCode));
        if (saved != 1) {
            /*
             * 另一个并发请求可能已经把同一合同的 flowId 固化成功；此时不能因为当前
             * CAS 返回 0 就再次创建远端流程。只有确认数据库中仍没有流程号时才报告
             * 保存失败，调用方应进入人工核对/重试流程。
             */
            DistContractSignRecord latest = getById(record.getId());
            if (latest != null && isNotBlank(latest.getProviderFlowId())) {
        return latest;
    }

            ElectronicSignFlowCreationException exception = new ElectronicSignFlowCreationException(
                "企宗流程已创建但本地合同保存失败，已转人工核对",
                providerFlowId, record.getProviderRequestId(), true, null);
            markCreationReconciliation(record, providerFlowId, record.getProviderRequestId(), exception.getMessage());
            throw exception;
        }
        record.setProviderFlowId(providerFlowId);
        record.setProviderStatus(defaultString(record.getProviderStatus(), "signing"));
        record.setProviderStatusChangedAt(LocalDateTime.now());
        return record;
    }

    /** 同步尚未创建远端流程的待签合同映射，确保后台新增固定值能进入请求快照。 */
    private void refreshPendingTemplateMappingSnapshot(DistContractSignRecord record) {
        if (record == null || record.getTemplateId() == null || isNotBlank(record.getProviderFlowId())) return;
        DistContractTemplate template = distContractTemplateMapper.selectById(record.getTemplateId());
        if (template == null) return;
        List<DistContractTemplateFieldMapping> mappings = distContractTemplateFieldMappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getTemplateId, template.getId())
                .orderByAsc(DistContractTemplateFieldMapping::getId));
        String fingerprint = QizongContractMappingFingerprint.template(template, mappings);
        if (Objects.equals(record.getTemplateFingerprint(), fingerprint)) return;
        try {
            record.setTemplateFieldMappingSnapshot(objectMapper.writeValueAsString(mappings));
        } catch (Exception exception) {
            throw new ServiceException("刷新待签合同模板字段映射失败");
        }
        record.setTemplateFingerprint(fingerprint);
        record.setUpdateBy("pending-template-mapping-refresh");
        if (!updateById(record)) throw new ServiceException("刷新待签合同模板字段映射失败");
    }

    /**
     * 供本地或测试环境直接驱动合同完成态。实际操作仍沿用 startSigning 的用户归属、
     * 定金、资格和参与方校验，不能将任意合同直接改为已签。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ElectronicContractLaunchVO simulateSigning(Long distUserId, Long recordId) {
        if (!isSimulationPermitted()) {
            throw new ServiceException("当前环境未开启本地模拟签署");
        }
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (!LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            throw new ServiceException("该合同已冻结为正式电子签提供方，不能改走本地模拟签署");
        }
        return startSigning(distUserId, recordId);
    }

    /**
     * 测试环境中的本地签署模拟。它复用正式签署完成后的业务回写，但不会调用第三方，
     * 且以独立的 providerCode、确认来源和签署渠道标识，防止与真实电子签证据混淆。
     */
    private ElectronicContractLaunchVO simulateSigning(DistContractSignRecord record,
                                                       List<DistContractParticipant> participants) {
        LocalDateTime signedAt = LocalDateTime.now();
        String simulatedFlowId = "simulation-" + record.getId();
        /*
         * 本地模拟签署与企宗回调保持同一口径：当前事务只落签署事实并写入归档命令。
         * PDF 渲染、哈希计算及对象存储上传都由合同集成消费者异步处理，避免外部 I/O
         * 失败把已经合法完成的签署状态回滚为待签状态。
         */
        int activated = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderCode, LocalSimulationElectronicSignProvider.CODE)
                .eq(DistContractSignRecord::getArchiveStatus, "waiting_signature")
                .set(DistContractSignRecord::getProviderCode, "local_simulation")
                .set(DistContractSignRecord::getProviderFlowId, simulatedFlowId)
                .set(DistContractSignRecord::getProviderStatus, "completed")
                .set(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
                .set(DistContractSignRecord::getSignedAt, signedAt)
                .set(DistContractSignRecord::getViewedAt,
                        record.getViewedAt() == null ? signedAt : record.getViewedAt())
                .set(DistContractSignRecord::getConfirmSource, "local_simulation")
                .set(DistContractSignRecord::getSignChannel, "simulation")
                .set(DistContractSignRecord::getArchiveStatus, "pending")
                .set(DistContractSignRecord::getArchiveRetryCount, 0)
                .set(DistContractSignRecord::getArchiveNextRetryAt, null)
                .set(DistContractSignRecord::getArchivedAt, null)
                .set(DistContractSignRecord::getArchiveError, null));
        if (activated != 1) {
            DistContractSignRecord latest = getById(record.getId());
            if (latest != null && latest.getContractStatus() == ContractStatus.SIGNED) {
                return ElectronicContractLaunchVO.builder()
                        .recordId(latest.getId()).mode("COMPLETED").providerCode(latest.getProviderCode())
                        .providerName(providerName(latest.getProviderCode())).channelVersion(latest.getElectronicSignChannelVersion())
                        .remoteStage(remoteStage(latest)).message("模拟签署已完成，正在归档").actionEnabled(false)
                        .providerFlowId(latest.getProviderFlowId())
                        .contractStatus(latest.getContractStatus().getCode()).build();
            }
            throw new ServiceException("合同状态已变化，请刷新后重试");
        }
        record.setProviderCode("local_simulation");
        record.setProviderFlowId(simulatedFlowId);
        record.setProviderStatus("completed");
        record.setContractStatus(ContractStatus.SIGNED);
        record.setSignedAt(signedAt);
        record.setViewedAt(record.getViewedAt() == null ? signedAt : record.getViewedAt());
        record.setConfirmSource("local_simulation");
        record.setSignChannel("simulation");
        record.setArchiveStatus("pending");
        record.setArchiveRetryCount(0);
        record.setArchiveNextRetryAt(null);
        record.setArchivedAt(null);
        record.setArchiveError(null);
        completeActivatedContract(record);
        return ElectronicContractLaunchVO.builder()
                .recordId(record.getId()).mode("SIMULATION").providerCode(record.getProviderCode())
                .providerName(providerName(record.getProviderCode())).channelVersion(record.getElectronicSignChannelVersion())
                .remoteStage(remoteStage(record)).message("模拟签署已完成，正在生成测试归档文件").actionEnabled(false)
                .providerFlowId(record.getProviderFlowId())
                .contractStatus(record.getContractStatus().getCode()).build();
    }

    @Override
    @Transactional(readOnly = true)
    public Long validateProviderCallback(ElectronicContractCallbackDTO callback) {
        if (!isSupportedCallbackEvent(callback)) {
            throw new ServiceException("企宗电子签回调消息类型不支持");
        }
        return findAndValidateProviderCallbackRecord(callback).getId();
    }

    @Override
    public QizongHistoryPreviewVO previewPurchaseContractHistory(String flowId, String orderNo) {
        CarOrder order = findPurchaseOrderByNumber(orderNo);
        DistUser owner = requireCurrentUser(resolveOrderOwnerUserId(order));
        DistContractSignRecord queryContext = purchaseContractQueryContext(order);
        QizongFlowQueryResult flow = qizongElectronicSignProvider.describeFlowDetailInfo(queryContext, flowId);
        List<HistoryParticipantMatch> matches = matchHistoryParticipants(order, owner, queryContext, flow);
        DistContractSignRecord existing = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getProviderCode, "qizong")
            .eq(DistContractSignRecord::getProviderFlowId, flow.getFlowId()).last("LIMIT 1"), false);
        if (existing != null && (!ContractType.CAR_PURCHASE.equals(existing.getContractType())
                || !Objects.equals(existing.getBizId(), order.getId()))) {
            throw new ServiceException("该企宗流程已关联其他合同或订单，不能重复补录");
        }
        QizongHistoryPreviewVO preview = new QizongHistoryPreviewVO();
        preview.setFlowId(flow.getFlowId());
        preview.setFlowName(flow.getFlowName());
        preview.setFlowStatus(normalizeProviderStatus(flow.getFlowStatus()));
        preview.setFlowMessage(flow.getFlowMessage());
        preview.setContractType(ContractType.CAR_PURCHASE.getValue());
        preview.setAlreadyImported(existing != null);
        preview.setExistingRecordId(existing == null ? null : existing.getId());
        preview.setParticipants(matches.stream().map(match -> {
            QizongHistoryParticipantPreviewVO item = new QizongHistoryParticipantPreviewVO();
            item.setParticipantType(match.role().equals("buyer") ? "person" : "organization");
            item.setParticipantRoleName(match.role().equals("buyer") ? "购车人" : "甲方企业");
            item.setParticipantName(match.remote().getParticipantName());
            item.setParticipantMobileMasked(maskMobile(match.remote().getParticipantMobile()));
            item.setSignStatus(participantStatus(match.remote().getCallbackShowStatus()));
            item.setSignedAt(toParticipantSignedAt(match.remote()));
            return item;
        }).toList());
        return preview;
    }

    /** 预览仅依赖 FlowId 和合同类型；远端主体由后台按配置自动定位。 */
    @Override
    public QizongHistoryPreviewVO previewContractHistory(String flowId, ContractType contractType, Long companyId) {
        HistoryFlowResolution resolution = queryHistoryFlow(flowId, contractType, companyId);
        QizongFlowQueryResult flow = resolution.flow();
        List<HistoryParticipantMatch> matches = readHistoryParticipants(flow);
        DistContractSignRecord existing = findQizongFlowRecord(flow.getFlowId());
        if (existing != null && existing.getContractType() != contractType) {
            throw new ServiceException("该企宗流程已登记为其他合同类型，请到原合同记录查看");
        }
        QizongHistoryPreviewVO preview = new QizongHistoryPreviewVO();
        preview.setFlowId(flow.getFlowId());
        preview.setFlowName(flow.getFlowName());
        preview.setFlowStatus(normalizeProviderStatus(flow.getFlowStatus()));
        preview.setFlowMessage(flow.getFlowMessage());
        preview.setContractType(contractType.getValue());
        preview.setCompanyId(resolution.company().getId());
        preview.setCompanyName(firstNonBlank(resolution.company().getCompanyName(),
            resolution.context().getPartyAName(), flow.getProxyOrganizationOpenId()));
        preview.setAlreadyImported(existing != null);
        preview.setExistingRecordId(existing == null ? null : existing.getId());
        preview.setParticipants(matches.stream().map(match -> {
            QizongHistoryParticipantPreviewVO item = new QizongHistoryParticipantPreviewVO();
            item.setParticipantType(match.role().startsWith("person_") ? "person" : "organization");
            item.setParticipantRoleName("person".equals(item.getParticipantType()) ? "个人签署方" : "企业签署方");
            item.setParticipantName(match.remote().getParticipantName());
            item.setParticipantMobileMasked(maskMobile(match.remote().getParticipantMobile()));
            item.setSignStatus(participantStatus(match.remote().getCallbackShowStatus()));
            item.setSignedAt(toParticipantSignedAt(match.remote()));
            return item;
        }).toList());
        return preview;
    }

    /** 读取企宗实际返回的参与方用于预览和后续状态映射，不以本地用户缓存反向否定历史流程。 */
    private List<HistoryParticipantMatch> readHistoryParticipants(QizongFlowQueryResult flow) {
        if (flow == null || !isNotBlank(flow.getFlowId()) || !isNotBlank(flow.getFlowName())) {
            throw new ServiceException("企宗未返回有效合同流程信息");
        }
        List<ElectronicContractParticipantCallbackDTO> remote = flow.getParticipants() == null
            ? List.of() : flow.getParticipants();
        int people = 0;
        int organizations = 0;
        List<HistoryParticipantMatch> result = new ArrayList<>();
        for (ElectronicContractParticipantCallbackDTO participant : remote) {
            if (Integer.valueOf(1).equals(participant.getApproverType())) {
                people++;
                result.add(new HistoryParticipantMatch(participant, "person_" + people));
            } else if (Integer.valueOf(0).equals(participant.getApproverType())) {
                organizations++;
                result.add(new HistoryParticipantMatch(participant, "organization_" + organizations));
            }
        }
        return result;
    }

    /** 通用正式合同历史补录。主体按管理员选择的后台配置解析，不接受前端传入的 OpenId。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long importContractHistory(String flowId, ContractType contractType, Long companyId, Long operatorSysUserId) {
        HistoryFlowResolution resolution = queryHistoryFlow(flowId, contractType, companyId);
        DistContractSignRecord context = resolution.context();
        QizongFlowQueryResult flow = resolution.flow();
        List<HistoryParticipantMatch> matches = readHistoryParticipants(flow);
        String providerStatus = normalizeProviderStatus(flow.getFlowStatus());
        if (!isSupportedFlowStatus(providerStatus)) throw new ServiceException("企宗返回了不支持的合同流程状态");
        LocalDateTime signedAt = latestParticipantSignedAt(matches);
        DistContractSignRecord existing = findQizongFlowRecord(flow.getFlowId());
        if (existing != null) {
            if (!Objects.equals(existing.getContractType(), contractType)) {
                throw new ServiceException("该企宗流程已登记为其他合同类型，请到原合同记录查看");
            }
            if (isNotBlank(existing.getProviderCallbackCustomerDataHash()) && isNotBlank(flow.getCustomerData())
                    && !existing.getProviderCallbackCustomerDataHash().equalsIgnoreCase(sha256(flow.getCustomerData()))) {
                throw new ServiceException("企宗历史流程的业务关联令牌与本地合同不一致，不能补录");
            }
            refreshQizongRecord(existing, flow, matches, signedAt);
            return existing.getId();
        }
        DistContractSignRecord record = new DistContractSignRecord();
        record.setContractNo("HC" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        record.setContractType(contractType);
        record.setContractStatus(ContractStatus.PENDING_SIGN);
        record.setSignatureProgressStatus(ContractSignatureProgressStatus.UNKNOWN);
        record.setUserId(null);
        record.setBizType(null);
        record.setBizId(null);
        record.setCreateBy("qizong-history-import:" + defaultString(operatorSysUserId == null ? null : operatorSysUserId.toString(), "system"));
        // 查询时自动定位到创建该 FlowId 的本地配置主体；这个是服务端查询事实，不要求管理员填写。
        record.setCompanyId(resolution.company().getId());
        record.setCompanyTenantId(context.getCompanyTenantId());
        record.setPartyAName(context.getPartyAName());
        record.setContractTitle(firstNonBlank(flow.getFlowName(), contractType.getValue()));
        record.setContentSnapshot(null);
        record.setProviderCode("qizong");
        record.setProviderFlowId(flow.getFlowId());
        record.setProviderRequestId(flow.getRequestId());
        record.setProviderCallbackCustomerDataHash(isNotBlank(flow.getCustomerData()) ? sha256(flow.getCustomerData()) : null);
        record.setProviderStatus(providerStatus);
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setProviderFailureReason(isTerminalProviderStatus(providerStatus) ? truncate(flow.getFlowMessage(), 500) : null);
        record.setConfirmSource("qizong_history_import");
        record.setSignChannel(SIGN_CHANNEL_MINIAPP);
        record.setSignedAt("all".equals(providerStatus) ? signedAt : null);
        record.setViewedAt(record.getSignedAt());
        record.setContractStatus("all".equals(providerStatus) ? ContractStatus.SIGNED
            : (isTerminalProviderStatus(providerStatus) ? ContractStatus.CANCELLED : ContractStatus.PENDING_SIGN));
        record.setSignatureProgressStatus(historyProgressFor(providerStatus, matches));
        record.setArchiveStatus("all".equals(providerStatus) ? "pending" : "waiting_signature");
        record.setArchiveRetryCount(0);
        record.setArchiveNextRetryAt(null);
        record.setArchivedAt(null);
        record.setArchiveError(null);
        if (!save(record)) throw new ServiceException("补录企宗历史合同失败");
        saveObservedHistoryParticipants(record, matches);
        if (record.getContractStatus() == ContractStatus.SIGNED) completeActivatedContract(record);
        return record.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long completeHistoryBusinessAssociation(Long recordId, ContractBizType bizType, Long bizId,
            Long operatorSysUserId) {
        DistContractSignRecord record = baseMapper.selectByIdForUpdate(recordId);
        if (record == null) throw new ServiceException("合同记录不存在");
        if (!"qizong".equals(record.getProviderCode()) || !"qizong_history_import".equals(record.getConfirmSource())
                || record.getContractType() == null) {
            throw new ServiceException("只有已补录且尚未完成业务关联的企宗历史合同可以补充关联");
        }
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            throw new ServiceException("已终止的历史合同不能再补充业务关联");
        }
        if (bizType == null || bizId == null || bizType == ContractBizType.TEST_ELECTRONIC_SIGN) {
            throw new ServiceException("请选择有效的正式业务对象");
        }
        if (record.getBizType() != null || record.getBizId() != null || record.getUserId() != null) {
            if (record.getBizType() == bizType && Objects.equals(record.getBizId(), bizId)) return record.getId();
            throw new ServiceException("该历史合同已关联业务对象，不能直接替换；请先核对台账");
        }
        HistoryBusinessBinding binding = resolveHistoryBusinessBinding(record.getContractType(), bizType, bizId);
        DistContractSignRecord duplicate = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractType, record.getContractType())
            .eq(DistContractSignRecord::getBizType, bizType)
            .eq(DistContractSignRecord::getBizId, bizId)
            .ne(DistContractSignRecord::getId, recordId)
            .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
            .last("LIMIT 1"), false);
        if (duplicate != null) throw new ServiceException("该业务对象已有其他未取消合同记录，不能重复关联");
        if (bizType == ContractBizType.REGION_PROMOTION_APPLICATION) {
            DistRegionPromotionApplication application = regionPromotionService.getById(bizId);
            if (application != null && application.getContractRecordId() != null
                    && !Objects.equals(application.getContractRecordId(), recordId)) {
                throw new ServiceException("区域资格申请已绑定其他合同记录，不能重复关联");
            }
        }
        record.setBizType(bizType);
        record.setBizId(bizId);
        record.setUserId(binding.signer().getId());
        record.setUpdateBy("qizong-history-association:" + defaultString(operatorSysUserId == null
            ? null : operatorSysUserId.toString(), "system"));
        if (!updateById(record)) throw new ServiceException("保存历史合同业务关联失败");
        activateHistoryBusinessIfReady(record);
        return record.getId();
    }

    private void activateHistoryBusinessIfReady(DistContractSignRecord record) {
        if (record == null || !hasHistoryBusinessAssociation(record)) return;
        if (record.getContractType() != null && ContractType.isRegionalOperation(record.getContractType())
                && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION
                && record.getContractStatus() != ContractStatus.SIGNED) {
            regionPromotionService.markContractPrepared(record.getBizId(), record.getId());
        }
        if (record.getContractStatus() == ContractStatus.SIGNED && record.getSignedAt() != null) {
            if (record.getContractType() != null && ContractType.isRegionalOperation(record.getContractType())
                    && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION) {
                DistRegionPromotionApplication application = regionPromotionService.getById(record.getBizId());
                if (application != null && !Objects.equals(application.getContractRecordId(), record.getId())) {
                    regionPromotionService.markContractPrepared(record.getBizId(), record.getId());
                }
            }
            // 同一事务内完成补关联后的业务生效；Outbox 固定幂等键避免重复回调重复投递。
            completeActivatedContract(record, false);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long importPurchaseContractHistory(String flowId, String orderNo, Long operatorSysUserId) {
        CarOrder order = findPurchaseOrderByNumber(orderNo);
        DistUser owner = requireCurrentUser(resolveOrderOwnerUserId(order));
        DistContractSignRecord queryContext = purchaseContractQueryContext(order);
        QizongFlowQueryResult flow = qizongElectronicSignProvider.describeFlowDetailInfo(queryContext, flowId);
        List<HistoryParticipantMatch> matches = matchHistoryParticipants(order, owner, queryContext, flow);
        CarOrder lockedOrder = distOrderMapper == null ? order : distOrderMapper.selectByIdForUpdate(order.getId());
        if (lockedOrder == null || !Objects.equals(lockedOrder.getOrderNo(), order.getOrderNo())
                || !Objects.equals(resolveOrderOwnerUserId(lockedOrder), owner.getId())) {
            throw new ServiceException("购车订单在补录期间已变化，请重新查询");
        }
        order = lockedOrder;
        String providerStatus = normalizeProviderStatus(flow.getFlowStatus());
        if (!isSupportedFlowStatus(providerStatus)) {
            throw new ServiceException("企宗返回了不支持的合同流程状态");
        }
        if (!isNotBlank(flow.getCustomerData())) {
            throw new ServiceException("企宗历史合同缺少业务关联令牌，不能安全补录");
        }
        LocalDateTime signedAt = latestParticipantSignedAt(matches);
        if ("all".equals(providerStatus) && (signedAt == null || matches.stream().anyMatch(item ->
                !"signed".equals(participantStatus(item.remote().getCallbackShowStatus()))))) {
            throw new ServiceException("企宗返回 ALL，但参与方签署状态或时间不完整，不能安全补录");
        }

        DistContractSignRecord existingByFlow = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getProviderCode, "qizong")
            .eq(DistContractSignRecord::getProviderFlowId, flow.getFlowId()).last("LIMIT 1"), false);
        if (existingByFlow != null) {
            if (!ContractType.CAR_PURCHASE.equals(existingByFlow.getContractType())
                    || !Objects.equals(existingByFlow.getBizId(), order.getId())) {
                throw new ServiceException("该企宗流程已关联其他合同或订单，不能重复补录");
            }
            if (isNotBlank(existingByFlow.getProviderCallbackCustomerDataHash())
                    && isNotBlank(flow.getCustomerData())
                    && !existingByFlow.getProviderCallbackCustomerDataHash().equalsIgnoreCase(sha256(flow.getCustomerData()))) {
                throw new ServiceException("企宗历史流程的业务关联令牌与本地合同不一致，不能补录");
            }
            refreshQizongRecord(existingByFlow, flow, matches, signedAt);
            return existingByFlow.getId();
        }

        DistContractSignRecord existingOrderContract = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
            .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
            .eq(DistContractSignRecord::getBizId, order.getId())
            .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
            .orderByDesc(DistContractSignRecord::getId).last("LIMIT 1"), false);
        DistContractSignRecord record = existingOrderContract;
        if (record != null && (record.getContractStatus() != ContractStatus.PENDING_SIGN
                || isNotBlank(record.getProviderFlowId()))) {
            throw new ServiceException("该订单已有其他购车合同流程，请先核对合同台账");
        }
        if (record == null) {
            record = new DistContractSignRecord();
            record.setContractNo("CP" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
            record.setContractType(ContractType.CAR_PURCHASE);
            record.setBizType(ContractBizType.CAR_ORDER);
            record.setBizId(order.getId());
            record.setUserId(owner.getId());
            record.setCreateBy("qizong-history-import:" + defaultString(operatorSysUserId == null
                ? null : operatorSysUserId.toString(), "system"));
        }
        // 补录只冻结已核对的企宗签约主体，不重新查询当前模板或伪造历史模板快照。
        record.setCompanyId(queryContext.getCompanyId());
        record.setCompanyTenantId(queryContext.getCompanyTenantId());
        record.setSealId(queryContext.getSealId());
        record.setContractTitle(firstNonBlank(flow.getFlowName(), CAR_PURCHASE_CONTRACT_TITLE));
        record.setPartyBName(isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        record.setSignerName(record.getPartyBName());
        record.setSignerPhone(owner.getPhone());
        record.setSignerIdCardNo(owner.getIdCardNo());
        // 企宗历史流程没有本地冻结正文快照，不能把当前订单内容冒充为签约时的合同正文。
        record.setContentSnapshot(null);
        record.setProviderCode("qizong");
        record.setProviderFlowId(flow.getFlowId());
        record.setProviderRequestId(flow.getRequestId());
        record.setProviderCallbackCustomerDataHash(sha256(flow.getCustomerData()));
        record.setProviderStatus(providerStatus);
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setProviderFailureReason(isTerminalProviderStatus(providerStatus) ? truncate(flow.getFlowMessage(), 500) : null);
        record.setConfirmSource("qizong_history_import");
        record.setSignChannel(SIGN_CHANNEL_MINIAPP);
        record.setSignedAt("all".equals(providerStatus) ? signedAt : null);
        record.setViewedAt(record.getSignedAt());
        record.setContractStatus("all".equals(providerStatus) ? ContractStatus.SIGNED
            : (isTerminalProviderStatus(providerStatus) ? ContractStatus.CANCELLED : ContractStatus.PENDING_SIGN));
        record.setSignatureProgressStatus(progressStatusFor(providerStatus, matches));
        record.setArchiveStatus("all".equals(providerStatus) ? "pending" : "waiting_signature");
        record.setArchiveRetryCount(0);
        record.setArchiveNextRetryAt(null);
        record.setArchivedAt(null);
        record.setArchiveError(null);
        record.setOrganizationRoleKey(matches.stream().filter(item -> "party_a_company".equals(item.role()))
            .map(item -> item.remote().getParticipantId()).findFirst().orElse(null));
        record.setPersonRoleKey(matches.stream().filter(item -> "buyer".equals(item.role()))
            .map(item -> item.remote().getParticipantId()).findFirst().orElse(null));
        if (existingOrderContract == null) {
            if (!save(record)) throw new ServiceException("补录企宗历史合同失败");
        } else if (!updateById(record)) {
            throw new ServiceException("关联企宗历史合同到本地订单失败");
        }
        participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, record.getId()));
        saveHistoryParticipants(record, queryContext, matches);
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            completeActivatedContract(record);
        } else if (record.getContractStatus() == ContractStatus.CANCELLED
                && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION) {
            regionPromotionService.markContractSignFailed(record.getBizId(), record.getId(),
                ContractStatus.CANCELLED.getCode(), record.getProviderFailureReason());
        }
        return record.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshQizongSignatureProgress(Long recordId) {
        DistContractSignRecord before = getById(recordId);
        if (before == null) throw new ServiceException("合同记录不存在");
        if (!"qizong".equals(before.getProviderCode()) || !isNotBlank(before.getProviderFlowId())) {
            throw new ServiceException("当前合同没有可查询的企宗流程编号");
        }
        QizongFlowQueryResult flow = qizongElectronicSignProvider.describeFlowDetailInfo(
            before, before.getProviderFlowId());
        DistContractSignRecord record = baseMapper.selectByIdForUpdate(recordId);
        if (record == null || !Objects.equals(record.getProviderFlowId(), flow.getFlowId())) {
            throw new ServiceException("合同流程已变化，请刷新后重试");
        }
        boolean callbackAdvancedDuringQuery = !Objects.equals(before.getProviderCallbackMessageId(),
            record.getProviderCallbackMessageId()) || (record.getProviderStatusChangedAt() != null
            && (before.getProviderStatusChangedAt() == null
                || record.getProviderStatusChangedAt().isAfter(before.getProviderStatusChangedAt())));
        if (callbackAdvancedDuringQuery) return;
        if (!isSupportedFlowStatus(normalizeProviderStatus(flow.getFlowStatus()))) {
            throw new ServiceException("企宗返回了不支持的合同流程状态");
        }
        if (isNotBlank(record.getProviderCallbackCustomerDataHash()) && isNotBlank(flow.getCustomerData())
                && !record.getProviderCallbackCustomerDataHash().equalsIgnoreCase(sha256(flow.getCustomerData()))) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.CONFLICT);
            record.setProviderFailureReason("企宗业务关联令牌与本地合同摘要不一致；需人工核对流程号");
            updateById(record);
            return;
        }
        String queriedStatus = normalizeProviderStatus(flow.getFlowStatus());
        if (record.getContractStatus() == ContractStatus.SIGNED && !"all".equals(queriedStatus)) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.CONFLICT);
            record.setProviderStatus(queriedStatus);
            record.setProviderStatusChangedAt(LocalDateTime.now());
            record.setProviderFailureReason("本地已记为签署完成，但企宗查询仍未返回 ALL；需人工核对流程号及历史回调");
            updateById(record);
            return;
        }
        if (record.getContractStatus() == ContractStatus.CANCELLED && !isTerminalProviderStatus(queriedStatus)) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.CONFLICT);
            record.setProviderFailureReason("本地合同已取消，但企宗流程仍处于非终态；需人工核对");
            updateById(record);
            return;
        }
        if (isStaleProviderCallback(record.getProviderStatus(), queriedStatus)) return;
        List<ElectronicContractParticipantCallbackDTO> remoteParticipants = flow.getParticipants();
        record.setProviderStatus(queriedStatus);
        record.setProviderRequestId(flow.getRequestId());
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setProviderFailureReason(isTerminalProviderStatus(queriedStatus)
            ? truncate(flow.getFlowMessage(), 500) : null);
        if (remoteParticipants != null && !remoteParticipants.isEmpty()) {
            updateParticipantProgress(record, remoteParticipants);
        }
        if ("all".equals(queriedStatus)) {
            LocalDateTime signedAt = latestSignedAt(remoteParticipants);
            if (record.getContractStatus() == ContractStatus.PENDING_SIGN) {
                activateQizongCompletion(record, signedAt, null, null);
                return;
            }
            boolean timeBackfilled = record.getSignedAt() == null && signedAt != null;
            if (timeBackfilled) record.setSignedAt(signedAt);
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.COMPLETED);
            updateById(record);
            if (timeBackfilled) {
                activateHistoryBusinessIfReady(record);
                requestContractArchive(record);
            }
            return;
        }
        if (isTerminalProviderStatus(queriedStatus) && record.getContractStatus() == ContractStatus.PENDING_SIGN) {
            record.setContractStatus(ContractStatus.CANCELLED);
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
            record.setArchiveStatus("not_required");
            record.setUpdateBy("qizong-status-query");
            updateById(record);
            markUnsignedParticipantsFailed(record.getId(), participantTerminalStatus(queriedStatus),
                record.getProviderFailureReason());
            return;
        }
        if ("part".equals(queriedStatus)) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.PARTIALLY_SIGNED);
        } else if (remoteParticipants == null || remoteParticipants.isEmpty()) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.UNKNOWN);
        } else {
            record.setSignatureProgressStatus(resolveSignatureProgressStatus(record,
                participantMapper.selectList(new LambdaQueryWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId()))));
        }
        record.setUpdateBy("qizong-status-query");
        updateById(record);
    }

    private void activateQizongCompletion(DistContractSignRecord record, LocalDateTime signedAt,
                                          String callbackMessageId, String callbackDigest) {
        LambdaUpdateWrapper<DistContractSignRecord> activation = new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, record.getId())
            .eq(DistContractSignRecord::getProviderFlowId, record.getProviderFlowId())
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .set(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .set(DistContractSignRecord::getSignatureProgressStatus, ContractSignatureProgressStatus.COMPLETED)
            .set(DistContractSignRecord::getProviderStatus, "all")
            .set(DistContractSignRecord::getProviderFailureReason, null)
            .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
            .set(DistContractSignRecord::getSignedAt, signedAt)
            .set(DistContractSignRecord::getViewedAt, record.getViewedAt() == null ? signedAt : record.getViewedAt())
            .set(DistContractSignRecord::getConfirmSource, callbackMessageId == null
                ? "qizong_reconciliation" : "qizong_callback")
            .set(DistContractSignRecord::getSignChannel, SIGN_CHANNEL_MINIAPP)
            .set(DistContractSignRecord::getArchiveStatus, "pending")
            .set(DistContractSignRecord::getArchiveRetryCount, 0)
            .set(DistContractSignRecord::getArchiveNextRetryAt, null)
            .set(DistContractSignRecord::getArchiveError, null)
            .set(DistContractSignRecord::getArchivedAt, null)
            .set(callbackMessageId != null, DistContractSignRecord::getProviderCallbackMessageId, callbackMessageId)
            .set(callbackDigest != null, DistContractSignRecord::getProviderCallbackDigest, callbackDigest);
        int updated = baseMapper.update(null, activation);
        if (updated != 1) {
            DistContractSignRecord latest = getById(record.getId());
            if (latest == null || latest.getContractStatus() != ContractStatus.SIGNED) {
                throw new ServiceException("企宗完成状态已变化，请刷新后重试");
            }
            latest.setSignatureProgressStatus(ContractSignatureProgressStatus.COMPLETED);
            latest.setProviderStatus("all");
            latest.setProviderFailureReason(null);
            latest.setProviderStatusChangedAt(LocalDateTime.now());
            updateById(latest);
            return;
        }
        record.setContractStatus(ContractStatus.SIGNED);
        record.setSignatureProgressStatus(ContractSignatureProgressStatus.COMPLETED);
        record.setSignedAt(signedAt);
        record.setViewedAt(record.getViewedAt() == null ? signedAt : record.getViewedAt());
        record.setProviderStatus("all");
        record.setConfirmSource(callbackMessageId == null ? "qizong_reconciliation" : "qizong_callback");
        record.setSignChannel(SIGN_CHANNEL_MINIAPP);
        record.setProviderFailureReason(null);
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setArchiveStatus("pending");
        record.setArchiveRetryCount(0);
        record.setArchiveNextRetryAt(null);
        record.setArchiveError(null);
        record.setArchivedAt(null);
        completeActivatedContract(record);
    }

    private CarOrder findPurchaseOrderByNumber(String orderNo) {
        if (!isNotBlank(orderNo)) throw new ServiceException("购车订单号不能为空");
        CarOrder order = distOrderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getOrderNo, orderNo.trim())
            .in(CarOrder::getOrderType, "new_car", "used_car")
            .last("LIMIT 1"));
        if (order == null) throw new ServiceException("未找到对应的车辆购车订单");
        return order;
    }

    private DistContractSignRecord findQizongFlowRecord(String flowId) {
        return getOne(new LambdaQueryWrapper<DistContractSignRecord>().eq(DistContractSignRecord::getProviderCode, "qizong")
            .eq(DistContractSignRecord::getProviderFlowId, flowId).last("LIMIT 1"), false);
    }

    private HistoryBusinessBinding resolveHistoryBusinessBinding(ContractType type, ContractBizType bizType, Long bizId) {
        if (type == null || bizType == null || bizId == null || bizType == ContractBizType.TEST_ELECTRONIC_SIGN) {
            throw new ServiceException("测试签署流程或缺少业务关联的合同不能导入正式合同台账");
        }
        DistUser signer;
        String name;
        if (type == ContractType.CAR_PURCHASE || type == ContractType.DISTRIBUTOR_AUTHORIZATION) {
            if (bizType != ContractBizType.CAR_ORDER) throw new ServiceException("该合同类型必须关联购车订单");
            CarOrder order = distOrderMapper.selectById(bizId);
            if (order == null || !java.util.List.of("new_car", "used_car").contains(order.getOrderType())) throw new ServiceException("未找到有效的车辆购车订单");
            Long userId = resolveOrderOwnerUserId(order);
            signer = distUserService.getById(userId);
            name = order.getOrderNo();
        } else if (bizType == ContractBizType.DIST_USER_ROLE) {
            if (!(type == ContractType.MARKETING_MANAGER || type == ContractType.AREA_AUTHORIZATION
                    || ContractType.isRegionalOperation(type))) throw new ServiceException("该合同类型不能关联用户角色");
            // 这些合同的历史业务键一直是 distUserId（dist_user.id），并非 dist_user_role 中
            // 一定存在的独立申请 ID。部分历史账号没有角色缓存行，但合同申请/签署事实仍有效。
            signer = distUserService.getById(bizId);
            name = signer == null ? null : firstNonBlank(signer.getRealName(), signer.getUsername());
        } else if (bizType == ContractBizType.DIST_STORE) {
            if (type != ContractType.STORE_COOPERATION) throw new ServiceException("该合同类型不能关联门店");
            DistStore store = distStoreService.getById(bizId);
            if (store == null || store.getUserId() == null) throw new ServiceException("门店不存在或未绑定负责人账号");
            signer = distUserService.getById(store.getUserId());
            name = store.getStoreName();
        } else if (bizType == ContractBizType.REGION_PROMOTION_APPLICATION) {
            if (!ContractType.isRegionalOperation(type)) throw new ServiceException("区域资格申请只能关联区域运营协议");
            DistRegionPromotionApplication application = regionPromotionService.getById(bizId);
            if (application == null || !Objects.equals(type, regionPromotionContractType(application.getTargetLevel()))) {
                throw new ServiceException("区域协议级别与资格申请目标级别不一致");
            }
            signer = distUserService.getById(application.getApplicantUserId());
            name = application.getTargetLevel() + "级区域资格申请 #" + application.getId();
        } else {
            throw new ServiceException("该合同类型与业务关联类型不匹配");
        }
        if (signer == null || signer.getId() == null) throw new ServiceException("业务关联对象未绑定有效签署账号");
        return new HistoryBusinessBinding(signer, name);
    }

    private HistoryFlowResolution queryHistoryFlow(String flowId, ContractType type, Long companyId) {
        if (!isNotBlank(flowId)) throw new ServiceException("企宗流程编号不能为空");
        if (companyId == null) throw new ServiceException("请选择企宗签约主体");
        DistCompany company = distCompanyMapper.selectById(companyId);
        if (company == null || !"0".equals(company.getStatus())) {
            throw new ServiceException("所选企宗签约主体不存在或已停用");
        }
        if (!"ready".equals(company.getQizongStatus())) {
            throw new ServiceException("所选主体尚未通过企宗校验，当前不可签署");
        }
        if (!isNotBlank(company.getQizongOperatorOpenId()) || !isNotBlank(company.getQizongOrganizationName())) {
            throw new ServiceException("所选主体未配置企宗经办人 ID 或企业名称");
        }
        if (!isNotBlank(company.getQizongOrganizationOpenId())
                && (!"group".equals(company.getCompanyType()) || company.getParentId() != null)) {
            throw new ServiceException("所选非集团默认主体未配置企宗企业身份 OpenId");
        }
        DistContractSignRecord context = historyQueryContext(type, company);
        QizongFlowQueryResult flow = qizongElectronicSignProvider.describeFlowDetailInfo(context, flowId.trim());
        return new HistoryFlowResolution(company, context, flow);
    }

    private DistContractSignRecord historyQueryContext(ContractType type, DistCompany company) {
        DistContractSignRecord context = new DistContractSignRecord();
        context.setContractType(type);
        context.setCompanyId(company.getId());
        context.setCompanyTenantId(company.getQizongOrganizationOpenId());
        context.setPartyAName(firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName()));
        return context;
    }

    private List<HistoryParticipantMatch> matchHistoryParticipants(DistUser signer,
            DistContractSignRecord context, QizongFlowQueryResult flow) {
        if (flow == null || !isNotBlank(flow.getFlowId()) || !isNotBlank(flow.getFlowName())) {
            throw new ServiceException("企宗未返回有效合同流程信息");
        }
        List<ElectronicContractParticipantCallbackDTO> remote = flow.getParticipants() == null ? List.of() : flow.getParticipants();
        List<ElectronicContractParticipantCallbackDTO> people = remote.stream().filter(item -> Integer.valueOf(1).equals(item.getApproverType())).toList();
        List<ElectronicContractParticipantCallbackDTO> organizations = remote.stream().filter(item -> Integer.valueOf(0).equals(item.getApproverType())).toList();
        if (remote.size() != 2 || people.size() != 1 || organizations.size() != 1) {
            throw new ServiceException("企宗合同签署方与本地业务对象结构不符，不能自动补录");
        }
        ElectronicContractParticipantCallbackDTO person = people.get(0);
        String expectedName = firstNonBlank(signer.getRealName(), signer.getUsername());
        if (!sameIdentity(person.getParticipantName(), expectedName) || !sameMobile(person.getParticipantMobile(), signer.getPhone())) {
            throw new ServiceException("企宗个人签署方与所选业务对象的负责人不匹配，不能自动补录");
        }
        ElectronicContractParticipantCallbackDTO organization = organizations.get(0);
        boolean tenantMatches = isNotBlank(context.getCompanyTenantId()) && Objects.equals(context.getCompanyTenantId(), organization.getParticipantOrganizationOpenId());
        boolean nameMatches = sameIdentity(context.getPartyAName(), organization.getParticipantOrganizationName());
        if (!tenantMatches && !nameMatches) throw new ServiceException("企宗企业签署方与本地集团签约主体不匹配，不能自动补录");
        if (!isNotBlank(person.getParticipantId()) || !isNotBlank(organization.getParticipantId())) throw new ServiceException("企宗历史合同缺少签署角色编号，不能补录参与方");
        return List.of(new HistoryParticipantMatch(person, "buyer"), new HistoryParticipantMatch(organization, "party_a_company"));
    }

    /** 构造只用于查询 Agent 主体的临时快照，不保存或生成本地合同记录。 */
    private DistContractSignRecord purchaseContractQueryContext(CarOrder order) {
        DistContractSignRecord context = new DistContractSignRecord();
        context.setContractType(ContractType.CAR_PURCHASE);
        context.setBizType(ContractBizType.CAR_ORDER);
        context.setBizId(order.getId());
        // 查询既有流程只需要确定原发起主体，不应要求当前模板映射仍然可用。
        DistCompany company = resolveHeadquartersCompany();
        context.setCompanyId(company.getId());
        context.setCompanyTenantId(company.getQizongOrganizationOpenId());
        context.setSealId(company.getQizongSealId());
        context.setPartyAName(firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName()));
        return context;
    }

    private List<HistoryParticipantMatch> matchHistoryParticipants(CarOrder order, DistUser owner,
            DistContractSignRecord context, QizongFlowQueryResult flow) {
        if (flow == null || !isNotBlank(flow.getFlowId()) || !isNotBlank(flow.getFlowName())) {
            throw new ServiceException("企宗未返回有效合同流程信息");
        }
        List<ElectronicContractParticipantCallbackDTO> remote = flow.getParticipants() == null
            ? List.of() : flow.getParticipants();
        List<ElectronicContractParticipantCallbackDTO> people = remote.stream()
            .filter(item -> Integer.valueOf(1).equals(item.getApproverType())).toList();
        List<ElectronicContractParticipantCallbackDTO> organizations = remote.stream()
            .filter(item -> Integer.valueOf(0).equals(item.getApproverType())).toList();
        if (remote.size() != 2 || people.size() != 1 || organizations.size() != 1) {
            throw new ServiceException("企宗购车合同签署方与本地订单结构不符，不能自动补录");
        }
        ElectronicContractParticipantCallbackDTO person = people.get(0);
        String expectedName = firstNonBlank(owner.getRealName(), owner.getUsername());
        if (!sameIdentity(person.getParticipantName(), expectedName)
                || !sameMobile(person.getParticipantMobile(), owner.getPhone())) {
            throw new ServiceException("企宗个人签署方与订单购车人不匹配，不能自动补录");
        }
        ElectronicContractParticipantCallbackDTO organization = organizations.get(0);
        boolean tenantMatches = isNotBlank(context.getCompanyTenantId())
            && Objects.equals(context.getCompanyTenantId(), organization.getParticipantOrganizationOpenId());
        boolean nameMatches = sameIdentity(context.getPartyAName(), organization.getParticipantOrganizationName());
        if (!tenantMatches && !nameMatches) {
            throw new ServiceException("企宗企业签署方与订单甲方主体不匹配，不能自动补录");
        }
        if (!isNotBlank(person.getParticipantId()) || !isNotBlank(organization.getParticipantId())) {
            throw new ServiceException("企宗历史合同缺少签署角色编号，不能补录参与方");
        }
        return List.of(new HistoryParticipantMatch(person, "buyer"),
            new HistoryParticipantMatch(organization, "party_a_company"));
    }

    private void saveHistoryParticipants(DistContractSignRecord record, DistContractSignRecord context,
                                        List<HistoryParticipantMatch> matches) {
        for (HistoryParticipantMatch match : matches) {
            ElectronicContractParticipantCallbackDTO remote = match.remote();
            boolean buyer = "buyer".equals(match.role());
            DistContractParticipant participant = new DistContractParticipant();
            participant.setContractRecordId(record.getId());
            participant.setParticipantType(buyer ? "person" : "organization");
            participant.setParticipantRole(match.role());
            participant.setParticipantUserId(buyer ? record.getUserId() : null);
            participant.setOrganizationId(buyer ? null : context.getCompanyId());
            participant.setParticipantName(remote.getParticipantName());
            participant.setParticipantMobile(remote.getParticipantMobile());
            participant.setProviderParticipantId(remote.getParticipantId());
            participant.setSignOrder(buyer ? 2 : 1);
            participant.setSignStatus(participantStatus(remote.getCallbackShowStatus()));
            participant.setSignedAt(toParticipantSignedAt(remote));
            participant.setFailureReason(remote.getCallbackMessage());
            participant.setCreateTime(LocalDateTime.now());
            participantMapper.insert(participant);
        }
    }

    /** 导入历史台账时只保存企宗实际返回的参与方快照，不把它们猜配到所选本地账号或企业。 */
    private void saveObservedHistoryParticipants(DistContractSignRecord record,
            List<HistoryParticipantMatch> matches) {
        int signOrder = 0;
        for (HistoryParticipantMatch match : matches) {
            ElectronicContractParticipantCallbackDTO remote = match.remote();
            boolean person = match.role().startsWith("buyer") || match.role().startsWith("person");
            DistContractParticipant participant = new DistContractParticipant();
            participant.setContractRecordId(record.getId());
            participant.setParticipantType(person ? "person" : "organization");
            participant.setParticipantRole(truncate(match.role(), 32));
            participant.setParticipantName(firstNonBlank(remote.getParticipantName(), "企宗签署方"));
            participant.setParticipantMobile(remote.getParticipantMobile());
            participant.setProviderParticipantId(remote.getParticipantId());
            participant.setSignOrder(++signOrder);
            participant.setSignStatus(participantStatus(remote.getCallbackShowStatus()));
            participant.setSignedAt(toParticipantSignedAt(remote));
            participant.setFailureReason(remote.getCallbackMessage());
            participant.setCreateTime(LocalDateTime.now());
            participantMapper.insert(participant);
        }
    }

    private void refreshQizongRecord(DistContractSignRecord record, QizongFlowQueryResult flow,
                                     List<HistoryParticipantMatch> matches, LocalDateTime signedAt) {
        if (record.getContractStatus() == ContractStatus.CANCELLED
                && !isTerminalProviderStatus(normalizeProviderStatus(flow.getFlowStatus()))) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.CONFLICT);
            record.setProviderStatus(normalizeProviderStatus(flow.getFlowStatus()));
            record.setProviderStatusChangedAt(LocalDateTime.now());
            record.setProviderFailureReason("本地合同已取消，但企宗流程仍处于非终态；需人工核对");
            updateById(record);
            return;
        }
        if (record.getContractStatus() == ContractStatus.SIGNED
                && !"all".equals(normalizeProviderStatus(flow.getFlowStatus()))) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.CONFLICT);
            record.setProviderStatus(normalizeProviderStatus(flow.getFlowStatus()));
            record.setProviderStatusChangedAt(LocalDateTime.now());
            record.setProviderFailureReason("本地已记为签署完成，但企宗查询仍未返回 ALL；需人工核对流程号及历史回调");
            updateById(record);
            return;
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.COMPLETED);
            record.setProviderStatus("all");
            record.setProviderFailureReason(null);
            record.setProviderStatusChangedAt(LocalDateTime.now());
            if (record.getSignedAt() == null && signedAt != null) {
                record.setSignedAt(signedAt);
                record.setUpdateBy("qizong-history-import");
                if (!updateById(record)) throw new ServiceException("回填企宗历史合同签署时间失败");
                activateHistoryBusinessIfReady(record);
                requestContractArchive(record);
                return;
            }
            updateById(record);
            return;
        }
        record.setProviderCode("qizong");
        record.setProviderFlowId(flow.getFlowId());
        record.setProviderRequestId(flow.getRequestId());
        if (isNotBlank(flow.getCustomerData())) {
            record.setProviderCallbackCustomerDataHash(sha256(flow.getCustomerData()));
        }
        record.setProviderStatus(normalizeProviderStatus(flow.getFlowStatus()));
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setProviderFailureReason(isTerminalProviderStatus(record.getProviderStatus())
            ? truncate(flow.getFlowMessage(), 500) : null);
        if ("all".equals(record.getProviderStatus())) {
            updateParticipantProgress(record, remoteParticipants(matches));
            activateQizongCompletion(record, signedAt, null, null);
            return;
        }
        if (isTerminalProviderStatus(record.getProviderStatus())) {
            record.setContractStatus(ContractStatus.CANCELLED);
            record.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
            record.setArchiveStatus("not_required");
            record.setUpdateBy("qizong-history-import");
            updateById(record);
            updateParticipantProgress(record, remoteParticipants(matches));
            markUnsignedParticipantsFailed(record.getId(), participantTerminalStatus(record.getProviderStatus()),
                record.getProviderFailureReason());
            return;
        }
        updateParticipantProgress(record, remoteParticipants(matches));
        record.setSignatureProgressStatus(historyProgressFor(record.getProviderStatus(), matches));
        record.setUpdateBy("qizong-history-import");
        updateById(record);
    }

    private List<ElectronicContractParticipantCallbackDTO> remoteParticipants(List<HistoryParticipantMatch> matches) {
        return matches.stream().map(HistoryParticipantMatch::remote).toList();
    }

    private ContractSignatureProgressStatus progressStatusFor(String providerStatus,
            List<HistoryParticipantMatch> matches) {
        if ("all".equals(providerStatus)) return ContractSignatureProgressStatus.COMPLETED;
        if (isTerminalProviderStatus(providerStatus)) return ContractSignatureProgressStatus.TERMINAL;
        boolean ownerSigned = matches.stream().anyMatch(item -> "buyer".equals(item.role())
            && "signed".equals(participantStatus(item.remote().getCallbackShowStatus())));
        boolean anySigned = matches.stream().anyMatch(item ->
            "signed".equals(participantStatus(item.remote().getCallbackShowStatus())));
        boolean companyPending = matches.stream().anyMatch(item -> "party_a_company".equals(item.role())
            && !"signed".equals(participantStatus(item.remote().getCallbackShowStatus())));
        if (ownerSigned && companyPending) return ContractSignatureProgressStatus.WAITING_PARTY_A;
        if (anySigned) return ContractSignatureProgressStatus.PARTIALLY_SIGNED;
        if ("part".equals(providerStatus)) return ContractSignatureProgressStatus.UNKNOWN;
        return ContractSignatureProgressStatus.WAITING_OWNER;
    }

    private ContractSignatureProgressStatus historyProgressFor(String providerStatus,
            List<HistoryParticipantMatch> matches) {
        if ("all".equals(providerStatus)) return ContractSignatureProgressStatus.COMPLETED;
        if (isTerminalProviderStatus(providerStatus)) return ContractSignatureProgressStatus.TERMINAL;
        if ("part".equals(providerStatus)) return ContractSignatureProgressStatus.PARTIALLY_SIGNED;
        return ContractSignatureProgressStatus.UNKNOWN;
    }

    private LocalDateTime latestParticipantSignedAt(List<HistoryParticipantMatch> matches) {
        return latestSignedAt(remoteParticipants(matches));
    }

    private LocalDateTime latestSignedAt(List<ElectronicContractParticipantCallbackDTO> participants) {
        return participants == null ? null : participants.stream()
            .filter(item -> "signed".equals(participantStatus(item.getCallbackShowStatus())))
            .map(this::toParticipantSignedAt).filter(Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);
    }

    private LocalDateTime toParticipantSignedAt(ElectronicContractParticipantCallbackDTO participant) {
        if (participant == null || participant.getOccurredAt() == null
                || !"signed".equals(participantStatus(participant.getCallbackShowStatus()))) return null;
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(participant.getOccurredAt()), ZoneId.systemDefault());
    }

    private boolean isSupportedFlowStatus(String value) {
        return List.of("init", "part", "all", "reject", "cancel", "willexpire", "deadline",
            "relieved", "invalid", "exception").contains(normalizeProviderStatus(value));
    }

    private boolean sameIdentity(String first, String second) {
        if (!isNotBlank(first) || !isNotBlank(second)) return false;
        return first.trim().replaceAll("\\s+", "").equalsIgnoreCase(second.trim().replaceAll("\\s+", ""));
    }

    private boolean sameMobile(String first, String second) {
        if (!isNotBlank(first) || !isNotBlank(second)) return false;
        String firstDigits = first.replaceAll("\\D", "");
        String secondDigits = second.replaceAll("\\D", "");
        return !firstDigits.isBlank() && firstDigits.equals(secondDigits);
    }

    private String maskMobile(String mobile) {
        if (!isNotBlank(mobile)) return "";
        String digits = mobile.replaceAll("\\D", "");
        return digits.length() >= 7 ? digits.substring(0, 3) + "****" + digits.substring(digits.length() - 4)
            : "****";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyProviderCallback(ElectronicContractCallbackDTO callback) {
        if (!isSupportedCallbackEvent(callback)) {
            log.warn("忽略未支持的企宗电子签回调消息类型，msgId={}, eventType={}",
                callback.getMessageId(), callback.getEventType());
            return;
        }
        if (!isNotBlank(callback.getFlowId()) && !isNotBlank(callback.getDocumentId())) {
            throw new ServiceException("企宗电子签回调缺少流程或文档编号");
        }
        DistContractSignRecord record = findAndValidateProviderCallbackRecord(callback);
        if (!isNotBlank(record.getProviderCallbackCustomerDataHash())) {
            String callbackHash = isNotBlank(callback.getCustomerDataSha256())
                ? callback.getCustomerDataSha256()
                : (isNotBlank(callback.getCustomerData()) ? sha256(callback.getCustomerData()) : null);
            if (isNotBlank(callbackHash)) {
                baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                    .eq(DistContractSignRecord::getId, record.getId())
                    .isNull(DistContractSignRecord::getProviderCallbackCustomerDataHash)
                    .set(DistContractSignRecord::getProviderCallbackCustomerDataHash, callbackHash));
                record.setProviderCallbackCustomerDataHash(callbackHash);
            }
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            if (!isProviderFlowCompleted(callback)) return;
            updateParticipantProgress(record, callback);
            LocalDateTime callbackSignedAt = callback.getOccurredAt() == null
                ? latestSignedAt(callback.getParticipants())
                : LocalDateTime.ofInstant(Instant.ofEpochSecond(callback.getOccurredAt()), ZoneId.systemDefault());
            record.setProviderStatus("all");
            record.setProviderCallbackMessageId(callback.getMessageId());
            record.setProviderCallbackDigest(callback.getRawBodySha256());
            record.setProviderStatusChangedAt(LocalDateTime.now());
            if (record.getSignedAt() == null && callbackSignedAt != null) {
                record.setSignedAt(callbackSignedAt);
                if (record.getViewedAt() == null) record.setViewedAt(callbackSignedAt);
                if (!updateById(record)) throw new ServiceException("回填历史合同签署时间失败");
                activateHistoryBusinessIfReady(record);
                requestContractArchive(record);
            } else {
                updateById(record);
            }
            return;
        }
        // 本地补偿已撤销的合同，不能因为供应商延迟回调而重新生效。
        if (record.getContractStatus() == ContractStatus.CANCELLED) return;
        if (record.getContractType() == ContractType.MARKETING_MANAGER && record.getUserId() != null
                && !hasCurrentMarketingManagerQualification(record)) {
            // 签约供应商的流程可能已经完成，但三位不同车主资格在此期间因退款失效了。
            // 仅取消本地待签记录，保留供应商回调审计；不能将其落成正式员工关系。
            cancelPendingMarketingManagerContract(record.getUserId());
            return;
        }
        String incomingProviderStatus = providerFlowStatus(callback);
        if (isStaleProviderCallback(record.getProviderStatus(), incomingProviderStatus)) {
            // 企宗可能重试或乱序投递 INIT/PART；只接受不低于当前阶段的回调，避免状态倒退。
            return;
        }
        record.setProviderStatus(incomingProviderStatus);
        // ALL 也要先同步参与方状态；否则回调中的 STOP/拒签参与方会被完成态统一改成 signed。
        updateParticipantProgress(record, callback);
        if (!isProviderFlowCompleted(callback)) {
            if (isProviderFlowTerminalFailure(callback)) {
                record.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
                int cancelled = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                    .eq(DistContractSignRecord::getId, record.getId())
                    .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                    .set(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                    .set(DistContractSignRecord::getSignatureProgressStatus, record.getSignatureProgressStatus())
                    .set(DistContractSignRecord::getProviderStatus, record.getProviderStatus())
                    .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                    .set(DistContractSignRecord::getProviderCallbackDigest, callback.getRawBodySha256())
                    .set(DistContractSignRecord::getProviderFailureReason, providerFailureReason(callback))
                    .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
                    .set(DistContractSignRecord::getArchiveStatus, "not_required"));
                if (cancelled == 1 && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION) {
                    regionPromotionService.markContractSignFailed(record.getBizId(), record.getId(),
                        ContractStatus.CANCELLED.getCode(), providerFailureReason(callback));
                }
                if (cancelled == 1) {
                    markUnsignedParticipantsFailed(record.getId(), participantTerminalStatus(record.getProviderStatus()),
                        providerFailureReason(callback));
                }
                return;
            }
            record.setSignatureProgressStatus(resolveSignatureProgressStatus(record,
                participantMapper.selectList(new LambdaQueryWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId()))));
            /*
             * 非完成回调只能刷新供应商过程状态，禁止整行回写旧快照。
             * 如果签署完成或业务补偿取消与本回调并发，pending_sign 条件会使迟到回调自然失效。
             */
            baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                    .eq(DistContractSignRecord::getId, record.getId())
                    .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                    .set(DistContractSignRecord::getProviderStatus, record.getProviderStatus())
                    .set(DistContractSignRecord::getSignatureProgressStatus, record.getSignatureProgressStatus())
                    .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                    .set(DistContractSignRecord::getProviderCallbackDigest, callback.getRawBodySha256())
                    .set(DistContractSignRecord::getProviderFailureReason, null)
                    .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
            return;
        }

        LocalDateTime signedAt = callback.getOccurredAt() == null
                ? latestSignedAt(callback.getParticipants())
                : LocalDateTime.ofInstant(Instant.ofEpochSecond(callback.getOccurredAt()),
                java.time.ZoneId.systemDefault());
        // 回调只固化供应商完成事实，不在企宗回调线程内请求归档文件 URL。
        // 归档消费者会在 CONTRACT_ARCHIVE_REQUESTED 阶段主动查询 URL 并下载。
        // 企宗资源 URL 只有短时有效期，归档消费者必须通过 DescribeResourceUrlsByFlows
        // 重新获取，不能把回调中可能携带的临时地址写入合同并在重试时复用。
        String archiveUrl = "qizong".equals(record.getProviderCode()) ? null : callback.getSignedFileUrl();
        String evidenceUrl = firstNonBlank(callback.getEvidenceUrl(), archiveUrl);
        LocalDateTime viewedAt = record.getViewedAt() == null ? signedAt : record.getViewedAt();
        /*
         * 回调事务只校验并固化供应商签署事实、签署文件地址和合同状态；归档文件的远程下载、
         * 校验与上传由 CONTRACT_ARCHIVE_REQUESTED 事件处理。这样归档故障不会影响已验签
         * 的合同签署结果，下载端则根据 pending/failed 状态明确提示归档处理中。
         */
        int activated = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getProviderFlowId, callback.getFlowId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .set(DistContractSignRecord::getContractUrl, archiveUrl)
                .set(DistContractSignRecord::getEvidenceUrl, evidenceUrl)
                .set(DistContractSignRecord::getArchivedAt, null)
                .set(DistContractSignRecord::getSignedAt, signedAt)
                .set(DistContractSignRecord::getViewedAt, viewedAt)
                .set(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
                .set(DistContractSignRecord::getSignatureProgressStatus, ContractSignatureProgressStatus.COMPLETED)
                .set(DistContractSignRecord::getConfirmSource, "qizong_callback")
                .set(DistContractSignRecord::getSignChannel, SIGN_CHANNEL_MINIAPP)
                .set(DistContractSignRecord::getProviderStatus, providerFlowStatus(callback))
                .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                .set(DistContractSignRecord::getProviderCallbackDigest, callback.getRawBodySha256())
                .set(DistContractSignRecord::getProviderFailureReason, null)
                .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
                .set(DistContractSignRecord::getArchiveStatus, "pending")
                .set(DistContractSignRecord::getArchiveRetryCount, 0)
                .set(DistContractSignRecord::getArchiveNextRetryAt, null)
                .set(DistContractSignRecord::getArchiveError, null));
        if (activated != 1) {
            DistContractSignRecord latest = getById(record.getId());
            if (latest != null && (latest.getContractStatus() == ContractStatus.SIGNED
                    || latest.getContractStatus() == ContractStatus.CANCELLED)) {
                return;
            }
            throw new ServiceException("回调生效前合同状态已变化，请人工核查");
        }

        record.setContractUrl(archiveUrl);
        record.setEvidenceUrl(evidenceUrl);
        record.setArchivedAt(null);
        record.setSignedAt(signedAt);
        record.setViewedAt(viewedAt);
        record.setContractStatus(ContractStatus.SIGNED);
        record.setSignatureProgressStatus(ContractSignatureProgressStatus.COMPLETED);
        record.setConfirmSource("qizong_callback");
        record.setSignChannel(SIGN_CHANNEL_MINIAPP);
        record.setProviderStatus(providerFlowStatus(callback));
        record.setProviderCallbackMessageId(callback.getMessageId());
        record.setProviderCallbackDigest(callback.getRawBodySha256());
        record.setProviderFailureReason(null);
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setArchiveStatus("pending");
        record.setArchiveRetryCount(0);
        record.setArchiveNextRetryAt(null);
        record.setArchiveError(null);
        completeActivatedContract(record);
    }

    @Transactional(rollbackFor = Exception.class)
    AppContractDetailVO confirmSignedLegacy(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            throw new ServiceException("该合同已取消，无法确认签署");
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return toDetailVo(record);
        }

        // 历史上如果已经带了签署时间，就沿用原值，避免二次确认把真实签约时刻覆盖掉。
        LocalDateTime signedAt = record.getSignedAt() != null ? record.getSignedAt() : LocalDateTime.now();
        LocalDateTime viewedAt = record.getViewedAt() != null ? record.getViewedAt() : signedAt;
        String confirmSource = isNotBlank(record.getConfirmSource()) ? record.getConfirmSource() : CONFIRM_SOURCE_APP_MANUAL;
        String signChannel = isNotBlank(record.getSignChannel()) ? record.getSignChannel() : SIGN_CHANNEL_MINIAPP;
        if (baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getUserId, distUserId)
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .set(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
                .set(DistContractSignRecord::getViewedAt, viewedAt)
                .set(DistContractSignRecord::getSignedAt, signedAt)
                .set(DistContractSignRecord::getConfirmSource, confirmSource)
                .set(DistContractSignRecord::getSignChannel, signChannel)
                .set(DistContractSignRecord::getArchiveStatus, "pending")
                .set(DistContractSignRecord::getArchiveRetryCount, 0)
                .set(DistContractSignRecord::getArchiveNextRetryAt, null)
                .set(DistContractSignRecord::getArchiveError, null)) != 1) {
            DistContractSignRecord latest = requireAccessibleRecord(distUserId, recordId);
            if (latest.getContractStatus() == ContractStatus.CANCELLED) {
                throw new ServiceException("该合同已取消，无法确认签署");
            }
            if (latest.getContractStatus() == ContractStatus.SIGNED) {
                return toDetailVo(latest);
            }
            throw new ServiceException("合同状态已变更，请刷新后重试");
        }

        record.setViewedAt(viewedAt);
        record.setContractStatus(ContractStatus.SIGNED);
        record.setSignedAt(signedAt);
        record.setConfirmSource(confirmSource);
        record.setSignChannel(signChannel);
        record.setArchiveStatus("pending");
        record.setArchiveRetryCount(0);
        record.setArchiveNextRetryAt(null);
        record.setArchiveError(null);
        // 旧确认入口也必须走同一收口，保证同步摘要、签署事件与归档命令在一个事务中产生。
        completeActivatedContract(record);
        return toDetailVo(record);
    }

    /**
     * 校验当前用户存在，作为所有签约操作的统一前置条件。
     */
    private List<DistContractParticipant> ensureParticipants(DistContractSignRecord record) {
        if (contractFlowConfigResolver != null && contractFlowConfigResolver.ensureFrozenSnapshot(record)) {
            record.setUpdateBy("contract-flow-snapshot-backfill");
            if (!updateById(record)) {
                throw new ServiceException("补齐电子签流程冻结快照失败");
            }
        }
        List<DistContractParticipant> existing = participantMapper.selectList(
                new LambdaQueryWrapper<DistContractParticipant>()
                        .eq(DistContractParticipant::getContractRecordId, record.getId())
                        .orderByAsc(DistContractParticipant::getSignOrder));
        if (existing != null && !existing.isEmpty()
                && record.getContractStatus() == ContractStatus.PENDING_SIGN
                && !isNotBlank(record.getProviderFlowId())
                && ((record.getContractType() == ContractType.MARKETING_MANAGER
                        && existing.stream().noneMatch(item -> "organization".equals(item.getParticipantType())))
                    || (ContractType.isRegionalOperation(record.getContractType())
                        && existing.stream().anyMatch(item -> "party_b_company".equals(item.getParticipantRole()))))) {
            // 旧实现把门店负责人和主管都建成个人参与方，尚未发起第三方流程时可安全重建。
            participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId()));
            existing = List.of();
        }
        if (existing != null && !existing.isEmpty()) {
            syncPendingParticipantRoleKeys(record, existing);
            return existing;
        }

        if (record.getFlowConfigId() != null) {
            List<DistContractParticipant> configured = createConfiguredParticipants(record);
            if (!configured.isEmpty()) {
                return configured;
            }
        }

        List<DistContractParticipant> created = new ArrayList<>();
        if (record.getContractType() == ContractType.MARKETING_MANAGER) {
            DistUser manager = distUserService.getById(record.getUserId());
            created.add(insertCompanyParticipant(record, 1));
            created.add(insertPersonParticipant(record, "marketing_manager", manager, 2));
            return created;
        }

        created.add(insertCompanyParticipant(record, 1));
        DistUser applicantUser = distUserService.getById(record.getUserId());
        created.add(insertPersonParticipant(record,
                record.getContractType() == ContractType.CAR_PURCHASE ? "buyer" : "applicant",
                applicantUser, 2));
        return created;
    }

    /**
     * 按后台已冻结的参与方配置生成参与人。姓名、手机号和企业主体仍由业务快照计算，
         * 后台只能控制模板角色键、签署类型和顺序，避免通过配置伪造签署人身份。
     */
    private List<DistContractParticipant> createConfiguredParticipants(DistContractSignRecord record) {
        List<com.ruoyi.server.entity.domain.DistContractFlowParticipant> rules =
            contractFlowConfigResolver.participants(record.getFlowConfigId());
        if (rules.isEmpty()) return List.of();
        List<DistContractParticipant> result = new ArrayList<>();
        for (com.ruoyi.server.entity.domain.DistContractFlowParticipant rule : rules) {
            String role = rule.getParticipantRole();
            if ("organization".equals(rule.getParticipantType())) {
                Long companyId = "party_b_company".equals(role) ? record.getPartyBCompanyId() : record.getCompanyId();
                String name = "party_b_company".equals(role) ? record.getPartyBName() : record.getPartyAName();
                result.add(insertOrganizationParticipant(record, companyId, role,
                    "party_b_company".equals(role) ? record.getUserId() : null,
                    name, rule.getRoleKey(), rule.getSignOrder() == null ? 1 : rule.getSignOrder()));
            } else if ("person".equals(rule.getParticipantType())) {
                DistUser user = distUserService.getById(record.getUserId());
                result.add(insertPersonParticipant(record, role, user,
                    rule.getSignOrder() == null ? 1 : rule.getSignOrder(), rule.getRoleKey()));
            } else {
                throw new ServiceException("电子签流程参与方类型不支持：" + rule.getParticipantType());
            }
        }
        return result;
    }

    private DistContractParticipant insertCompanyParticipant(DistContractSignRecord record, int signOrder) {
        DistContractParticipant company = new DistContractParticipant();
        company.setContractRecordId(record.getId());
        company.setParticipantType("organization");
        company.setParticipantRole("company");
        company.setOrganizationId(record.getCompanyId());
        company.setParticipantName(defaultString(record.getPartyAName(), DEFAULT_PLATFORM_PARTY_A_NAME));
        company.setProviderParticipantId(record.getOrganizationRoleKey());
        company.setSignOrder(signOrder);
        company.setSignStatus("pending");
        company.setCreateTime(LocalDateTime.now());
        participantMapper.insert(company);
        return company;
    }

    private DistContractParticipant insertOrganizationParticipant(DistContractSignRecord record,
                                                                  Long companyId,
                                                                  String role,
                                                                  Long operatorUserId,
                                                                  String name,
                                                                  String roleKey,
                                                                  int signOrder) {
        if (companyId == null || !isNotBlank(name)) {
            throw new ServiceException("企业签署参与方快照不完整");
        }
        DistContractParticipant participant = new DistContractParticipant();
        participant.setContractRecordId(record.getId());
        participant.setParticipantType("organization");
        participant.setParticipantRole(role);
        participant.setParticipantUserId(operatorUserId);
        participant.setOrganizationId(companyId);
        participant.setParticipantName(name);
        participant.setProviderParticipantId(roleKey);
        participant.setSignOrder(signOrder);
        participant.setSignStatus("pending");
        participant.setCreateTime(LocalDateTime.now());
        participantMapper.insert(participant);
        return participant;
    }

    /** 联系方式和证件号在发起合同流前冻结，后续个人资料修改不应改变已发起签署人。 */
    private DistContractParticipant insertPersonParticipant(DistContractSignRecord record, String role,
                                                            DistUser user, int signOrder) {
        return insertPersonParticipant(record, role, user, signOrder, record.getPersonRoleKey());
    }

    private DistContractParticipant insertPersonParticipant(DistContractSignRecord record, String role,
                                                            DistUser user, int signOrder, String roleKey) {
        if (user == null || !isNotBlank(user.getPhone())) {
            throw new ServiceException("合同签署人的实名姓名和手机号不完整");
        }
        DistContractParticipant participant = new DistContractParticipant();
        participant.setContractRecordId(record.getId());
        participant.setParticipantType("person");
        participant.setParticipantRole(role);
        participant.setParticipantUserId(user.getId());
        participant.setParticipantName(isNotBlank(user.getRealName()) ? user.getRealName() : user.getUsername());
        participant.setParticipantMobile(user.getPhone());
        participant.setParticipantIdCardNo(user.getIdCardNo());
        participant.setProviderParticipantId(roleKey);
        participant.setSignOrder(signOrder);
        participant.setSignStatus("pending");
        participant.setCreateTime(LocalDateTime.now());
        participantMapper.insert(participant);
        return participant;
    }

    /**
     * 历史待签合同在尚未创建企宗流程时，可以补齐模板角色键。流程一旦创建，参与方
     * 已成为供应商侧法律事实，不再随模板配置变化而改写。
     */
    private void syncPendingParticipantRoleKeys(DistContractSignRecord record,
                                                    List<DistContractParticipant> participants) {
        if (record.getContractStatus() != ContractStatus.PENDING_SIGN
                || isNotBlank(record.getProviderFlowId())) {
            return;
        }
        for (DistContractParticipant participant : participants) {
            String expected;
            expected = "organization".equals(participant.getParticipantType())
                ? record.getOrganizationRoleKey() : record.getPersonRoleKey();
            if (!isNotBlank(expected) || Objects.equals(expected, participant.getProviderParticipantId())) {
                continue;
            }
            participant.setProviderParticipantId(expected);
            participant.setUpdateTime(LocalDateTime.now());
            participantMapper.updateById(participant);
        }
    }

    private void updateParticipantProgress(DistContractSignRecord record,
                                           ElectronicContractCallbackDTO callback) {
        List<ElectronicContractParticipantCallbackDTO> participants = callback.getParticipants();
        if (participants == null || participants.isEmpty()) {
            ElectronicContractParticipantCallbackDTO legacy = new ElectronicContractParticipantCallbackDTO();
            legacy.setParticipantId(callback.getParticipantId());
            legacy.setParticipantRole(callback.getParticipantRole());
            legacy.setCallbackShowStatus(callback.getParticipantStatus());
            legacy.setOccurredAt(callback.getOccurredAt());
            participants = List.of(legacy);
        }
        updateParticipantProgress(record, participants);
    }

    /** 回调和按 FlowId 主动查询共用参与方状态映射，避免两条同步路径口径漂移。 */
    private void updateParticipantProgress(DistContractSignRecord record,
                                           List<ElectronicContractParticipantCallbackDTO> participants) {
        for (ElectronicContractParticipantCallbackDTO participant : participants) {
            if (!isNotBlank(participant.getParticipantRole())
                    && !isNotBlank(participant.getParticipantId())) continue;
            if ("qizong_history_import".equals(record.getConfirmSource())
                    && isNotBlank(participant.getParticipantId())
                    && participantMapper.selectCount(new LambdaQueryWrapper<DistContractParticipant>()
                        .eq(DistContractParticipant::getContractRecordId, record.getId())
                        .eq(DistContractParticipant::getProviderParticipantId, participant.getParticipantId())) == 0) {
                insertObservedCallbackParticipant(record, participant);
            }
            var update = new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId());
            boolean providerRoleMatches = isNotBlank(participant.getParticipantId())
                && participantMapper.selectCount(new LambdaQueryWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId())
                    .eq(DistContractParticipant::getProviderParticipantId, participant.getParticipantId())) > 0;
            if (providerRoleMatches) {
                update.eq(DistContractParticipant::getProviderParticipantId, participant.getParticipantId());
            } else if (participant.getSignOrder() != null) {
                update.eq(DistContractParticipant::getSignOrder, participant.getSignOrder());
            } else if (isNotBlank(participant.getParticipantMobile())) {
                update.eq(DistContractParticipant::getParticipantMobile, participant.getParticipantMobile());
            } else if (isNotBlank(participant.getParticipantRole())
                    && participant.getParticipantRole().matches("\\d+")) {
                update.eq(DistContractParticipant::getSignOrder,
                    Integer.valueOf(participant.getParticipantRole()));
            } else if (isNotBlank(participant.getParticipantRole())) {
                update.eq(DistContractParticipant::getParticipantRole, participant.getParticipantRole());
            } else {
                update.eq(DistContractParticipant::getProviderParticipantId, participant.getParticipantId());
            }
            String callbackStatus = firstNonBlank(
                    participant.getCallbackStatus() == null ? null : String.valueOf(participant.getCallbackStatus()),
                    participant.getCallbackShowStatus(), "processing");
            String status = participantStatus(callbackStatus);
            LocalDateTime signedAt = participant.getOccurredAt() == null ? null
                    : LocalDateTime.ofInstant(Instant.ofEpochSecond(participant.getOccurredAt()),
                    java.time.ZoneId.systemDefault());
            // 完成态统一存为 signed，并以数据库条件阻止迟到的处理中回调把签署结果倒退。
            update.notIn(DistContractParticipant::getSignStatus, PARTICIPANT_TERMINAL_STATUSES)
                    .set(DistContractParticipant::getSignStatus, status)
                    .set(DistContractParticipant::getUpdateTime, LocalDateTime.now());
            if ("signed".equals(status) && signedAt != null) {
                update.set(DistContractParticipant::getSignedAt, signedAt);
            }
            participantMapper.update(null, update);
        }
    }

    /** Older FlowId imports may not contain a participant snapshot; callbacks can fill it without user matching. */
    private void insertObservedCallbackParticipant(DistContractSignRecord record,
            ElectronicContractParticipantCallbackDTO remote) {
        boolean organization = Integer.valueOf(0).equals(remote.getApproverType())
            || (!Integer.valueOf(1).equals(remote.getApproverType())
                && (isNotBlank(remote.getParticipantOrganizationOpenId())
                    || isNotBlank(remote.getParticipantOrganizationName())));
        int order = remote.getSignOrder() == null ? 1 : Math.max(1, remote.getSignOrder() + 1);
        String role = organization ? "organization_" + order : "person_" + order;
        DistContractParticipant participant = new DistContractParticipant();
        participant.setContractRecordId(record.getId());
        participant.setParticipantType(organization ? "organization" : "person");
        participant.setParticipantRole(truncate(role, 32));
        participant.setParticipantName(firstNonBlank(remote.getParticipantName(), "企宗签署方"));
        participant.setParticipantMobile(remote.getParticipantMobile());
        participant.setProviderParticipantId(remote.getParticipantId());
        participant.setSignOrder(order);
        participant.setSignStatus(participantStatus(remote.getCallbackShowStatus()));
        participant.setSignedAt(toParticipantSignedAt(remote));
        participant.setFailureReason(remote.getCallbackMessage());
        participant.setCreateTime(LocalDateTime.now());
        participantMapper.insert(participant);
    }

    /** 签署进度是展示/对账状态；合同全局状态和订单生效仍只由 ALL 推进。 */
    private ContractSignatureProgressStatus resolveSignatureProgressStatus(
            DistContractSignRecord record, List<DistContractParticipant> participants) {
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return ContractSignatureProgressStatus.COMPLETED;
        }
        if (record.getContractStatus() == ContractStatus.CANCELLED
                || isTerminalProviderStatus(record.getProviderStatus())) {
            return ContractSignatureProgressStatus.TERMINAL;
        }
        List<DistContractParticipant> signers = participants == null ? List.of() : participants;
        boolean ownerSigned = signers.stream().anyMatch(item -> "signed".equalsIgnoreCase(item.getSignStatus())
            && (Objects.equals(item.getParticipantUserId(), record.getUserId())
                || "buyer".equalsIgnoreCase(item.getParticipantRole())));
        boolean partyAPending = signers.stream().anyMatch(item ->
            ("party_a_company".equalsIgnoreCase(item.getParticipantRole())
                || "company".equalsIgnoreCase(item.getParticipantRole()))
                && !"signed".equalsIgnoreCase(item.getSignStatus()));
        if (ownerSigned && partyAPending) return ContractSignatureProgressStatus.WAITING_PARTY_A;
        if (signers.stream().anyMatch(item -> "signed".equalsIgnoreCase(item.getSignStatus()))) {
            return ContractSignatureProgressStatus.PARTIALLY_SIGNED;
        }
        if (List.of("not_started", "creating", "init", "pending", "signing")
                .contains(normalizeProviderStatus(record.getProviderStatus()))) {
            return ContractSignatureProgressStatus.WAITING_OWNER;
        }
        return ContractSignatureProgressStatus.UNKNOWN;
    }

    private boolean isTerminalProviderStatus(String status) {
        return List.of("reject", "cancel", "deadline", "invalid", "relieved", "exception")
            .contains(normalizeProviderStatus(status));
    }

    private boolean isProviderFlowCompleted(ElectronicContractCallbackDTO callback) {
        return "all".equals(normalizeProviderStatus(callback.getFlowStatus()));
    }

    /**
     * 供应商可能返回 unsigned、not_signed、complete_failed 等包含关键字的失败态，
     * 因此参与方和合同完成状态都只能使用明确白名单，不能使用 contains 模糊判断。
     */
    private boolean isParticipantSignedStatus(String status) {
        return List.of("accept", "accepted", "sign", "signed", "complete", "completed", "finish", "finished")
                .contains(normalizeProviderStatus(status));
    }

    private String participantStatus(String status) {
        String normalized = normalizeProviderStatus(status);
        if (isParticipantSignedStatus(normalized)) return "signed";
        return switch (normalized) {
            case "pending" -> "pending";
            case "reject", "rejected" -> "rejected";
            case "stop", "stopped" -> "stopped";
            case "deadline", "expired" -> "expired";
            case "cancel", "cancelled" -> "cancelled";
            default -> normalized.isBlank() ? "processing" : normalized;
        };
    }

    private String providerFlowStatus(ElectronicContractCallbackDTO callback) {
        String status = normalizeProviderStatus(callback.getFlowStatus());
        return switch (status) {
            case "init" -> "init";
            case "part" -> "part";
            case "all" -> "all";
            case "reject" -> "reject";
            case "cancel" -> "cancel";
            case "willexpire" -> "willexpire";
            case "deadline" -> "deadline";
            case "relieved" -> "relieved";
            case "invalid" -> "invalid";
            case "exception" -> "exception";
            default -> firstNonBlank(callback.getFlowStatus(), callback.getEventType(), "unknown");
        };
    }

    private boolean isProviderFlowTerminalFailure(ElectronicContractCallbackDTO callback) {
        return List.of("reject", "deadline", "cancel", "relieved", "invalid", "exception")
            .contains(providerFlowStatus(callback));
    }

    /**
     * 企宗回调的关联校验只依赖冻结合同事实：流程号、供应商、主体 OpenId 和 customerData 摘要。
     * 不把回调中的姓名、手机号或完整正文写回合同，也不把关联校验误称为供应商签名验签。
     */
    private DistContractSignRecord findAndValidateProviderCallbackRecord(ElectronicContractCallbackDTO callback) {
        if (callback == null) throw new ServiceException("企宗电子签回调不能为空");
        if (!isNotBlank(callback.getFlowId()) && !isNotBlank(callback.getDocumentId())) {
            throw new ServiceException("企宗电子签回调缺少流程或文档编号");
        }
        String status = normalizeProviderStatus(callback.getFlowStatus());
        if (!List.of("init", "part", "all", "reject", "cancel", "willexpire", "deadline",
                "relieved", "invalid", "exception").contains(status)) {
            throw new ServiceException("企宗回调状态不支持：" + defaultString(callback.getFlowStatus()));
        }
        LambdaQueryWrapper<DistContractSignRecord> query = new LambdaQueryWrapper<>();
        query.eq(DistContractSignRecord::getProviderCode, "qizong");
        if (isNotBlank(callback.getFlowId())) {
            query.eq(DistContractSignRecord::getProviderFlowId, callback.getFlowId());
        } else {
            query.eq(DistContractSignRecord::getProviderDocumentId, callback.getDocumentId());
        }
        DistContractSignRecord record = getOne(query.last("LIMIT 1"), false);
        if (record == null) throw new ServiceException("电子签流程尚未登记");
        if (isNotBlank(callback.getDocumentId()) && isNotBlank(record.getProviderDocumentId())
            && !Objects.equals(record.getProviderDocumentId(), callback.getDocumentId())) {
            throw new ServiceException("企宗电子签回调的流程号与文档号不匹配");
        }
        // 总部企业自有应用允许不配置 organizationOpenId，此时企宗按应用所属企业发起。
        // 已冻结主体 OpenId 时仍执行严格匹配；未冻结时依靠流程号和 customerData 摘要关联。
        if (isNotBlank(record.getCompanyTenantId())
            && (!isNotBlank(callback.getOrganizationOpenId())
                || !Objects.equals(callback.getOrganizationOpenId(), record.getCompanyTenantId()))) {
            throw new ServiceException("企宗电子签回调主体与合同冻结主体不匹配");
        }
        String callbackCustomerDataHash = isNotBlank(callback.getCustomerDataSha256())
            ? callback.getCustomerDataSha256()
            : (isNotBlank(callback.getCustomerData()) ? sha256(callback.getCustomerData()) : null);
        if (isNotBlank(record.getProviderCallbackCustomerDataHash())
                && (!isNotBlank(callbackCustomerDataHash)
                    || !callbackCustomerDataHash.equalsIgnoreCase(record.getProviderCallbackCustomerDataHash()))) {
            throw new ServiceException("企宗电子签回调 customerData 与合同不匹配");
        }
        if (!isNotBlank(record.getProviderCallbackCustomerDataHash())
                && !isNotBlank(record.getCompanyTenantId())) {
            throw new ServiceException("历史合同缺少回调关联摘要和企宗主体，无法安全关联签署回调");
        }
        return record;
    }

    /**
     * 企宗结果不确定或本地固化失败时保存最小核对信息。该更新与外层事务一起提交；
     * startSigning 对此类异常设置 noRollbackFor，确保不会回滚为可重复发起的 creating/pending。
     */
    private void markCreationReconciliation(DistContractSignRecord record, String providerFlowId,
                                            String providerRequestId, String reason) {
        String flowId = firstNonBlank(providerFlowId, record.getProviderFlowId());
        String requestId = firstNonBlank(providerRequestId, record.getProviderRequestId());
        String failureReason = truncate(reason, 500);
        record.setProviderFlowId(flowId);
        record.setProviderRequestId(requestId);
        record.setProviderStatus(PROVIDER_STATUS_MANUAL_RECONCILIATION);
        record.setProviderFailureReason(failureReason);
        int updated = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, record.getId())
            .set(DistContractSignRecord::getProviderFlowId, flowId)
            .set(DistContractSignRecord::getProviderRequestId, requestId)
            .set(DistContractSignRecord::getProviderStatus, PROVIDER_STATUS_MANUAL_RECONCILIATION)
            .set(DistContractSignRecord::getProviderFailureReason, failureReason)
            .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
        if (updated != 1) {
            throw new ServiceException("企宗流程结果待核对，但本地核对状态保存失败");
        }
    }

    private void markCurrentTransactionRollbackOnly() {
        try {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        } catch (IllegalStateException ignored) {
            // 直接单测调用时没有 Spring 事务；生产入口始终由 startSigning 事务包裹。
        }
    }

    /** 仅允许供应商阶段单调前进；终态由合同状态 CAS 进一步保护。 */
    private boolean isStaleProviderCallback(String currentStatus, String incomingStatus) {
        String current = normalizeProviderStatus(currentStatus);
        if (current.isBlank() || List.of("not_started", "creating", "signing", "document_creating").contains(current)) {
            return false;
        }
        return providerStatusRank(current) > providerStatusRank(incomingStatus);
    }

    private int providerStatusRank(String status) {
        return switch (normalizeProviderStatus(status)) {
            case "init" -> 10;
            case "part" -> 20;
            case "willexpire" -> 25;
            case "all" -> 30;
            case "reject", "cancel", "deadline", "relieved", "invalid", "exception" -> 40;
            default -> 0;
        };
    }

    private boolean isSupportedCallbackEvent(ElectronicContractCallbackDTO callback) {
        if (callback == null) return false;
        String event = normalizeProviderStatus(callback.getEventType());
        return "flowstatuschange".equals(event);
    }

    /** DocumentFill SUCCESS 仅代表文档已可用；此时才启动此前已创建但尚未发起的流程。 */
    private void handleDocumentFillCallback(DistContractSignRecord record, ElectronicContractCallbackDTO callback) {
        String documentStatus = normalizeProviderStatus(callback.getFlowStatus());
        if (!"success".equals(documentStatus)) {
            int failed = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderStatus, "document_creating")
                .set(DistContractSignRecord::getProviderStatus, "document_failed")
                .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
            if (failed == 1 && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION) {
                regionPromotionService.markContractSignFailed(record.getBizId(), record.getId(),
                    ContractStatus.PENDING_SIGN.getCode(), "企宗电子签合同文档合成失败，请联系平台处理");
            }
            if (failed == 1) {
                markUnsignedParticipantsFailed(record.getId(), "failed",
                    "企宗电子签合同文档合成失败，请联系平台处理");
            }
            return;
        }
        if (!"document_creating".equals(record.getProviderStatus())) {
            return;
        }
        electronicSignProviderRegistry.require("qizong").startFlow(record);
        int started = baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, record.getId())
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .eq(DistContractSignRecord::getProviderStatus, "document_creating")
            .set(DistContractSignRecord::getProviderStatus, "signing")
            .set(DistContractSignRecord::getProviderRequestId, record.getProviderRequestId())
            .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
            .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
        if (started != 1) {
            throw new ServiceException("文档合成完成后启动签署流程失败，请人工核查");
        }
    }

    private boolean isDocumentFillCallback(ElectronicContractCallbackDTO callback) {
        String event = normalizeProviderStatus(callback.getEventType());
        return "documentfill".equals(event) || "document_fill".equals(event);
    }

    private String normalizeProviderStatus(String value) {
        return defaultString(value).trim().toLowerCase()
                .replace('-', '_').replace(' ', '_');
    }

    /**
     * 合同记录通过 CAS 变为已签后，模拟签署与供应商回调都在同一处同步完成参与方和业务摘要更新。
     * CONTRACT_SIGNED 用于签署后的领域派生动作；CONTRACT_ARCHIVE_REQUESTED 只驱动外部文件归档，
     * 两者分别具备稳定幂等键，因此归档失败不会改变已经确认的签署事实。
     */
    private void completeActivatedContract(DistContractSignRecord record) {
        completeActivatedContract(record, true);
    }

    /**
     * 完成合同生效后的领域动作。线下证明本身已由后台核验，不具备统一电子归档对象，因此只投递签约事件。
     */
    private void completeActivatedContract(DistContractSignRecord record, boolean requestArchive) {
        record.setSignatureProgressStatus(ContractSignatureProgressStatus.COMPLETED);
        baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, record.getId())
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .set(DistContractSignRecord::getSignatureProgressStatus, ContractSignatureProgressStatus.COMPLETED));
        participantMapper.update(null, new LambdaUpdateWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, record.getId())
                .notIn(DistContractParticipant::getSignStatus, PARTICIPANT_TERMINAL_STATUSES)
                .set(DistContractParticipant::getSignStatus, "signed")
                .set(DistContractParticipant::getUpdateTime, record.getSignedAt()));
        // 保留回调/主动查询已给出的逐方签署时间；只有缺少签署时间的历史参与方才回填合同完成时间。
        participantMapper.update(null, new LambdaUpdateWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, record.getId())
            .eq(DistContractParticipant::getSignStatus, "signed")
            .isNull(DistContractParticipant::getSignedAt)
            .set(DistContractParticipant::getSignedAt, record.getSignedAt())
            .set(DistContractParticipant::getUpdateTime, record.getSignedAt()));
        if (!isTestElectronicSign(record) && hasHistoryBusinessAssociation(record)
                && record.getSignedAt() != null) {
            syncBusinessSummary(record);
            outboxService.append(
                "contract", record.getId(), "CONTRACT_SIGNED", "CONTRACT_SIGNED:" + record.getId(),
                java.util.Map.of("contractRecordId", record.getId(),
                        "contractType", record.getContractType().getValue(),
                        "bizId", String.valueOf(record.getBizId()),
                        "signedAt", record.getSignedAt().toString())
            );
        }
        if (requestArchive) requestContractArchive(record);
    }

    private void requestContractArchive(DistContractSignRecord record) {
        if (record == null || record.getSignedAt() == null || record.getContractType() == null) return;
        outboxService.append(
                "contract", record.getId(), "CONTRACT_ARCHIVE_REQUESTED",
                "CONTRACT_ARCHIVE_REQUESTED:" + record.getId(),
                java.util.Map.of("contractRecordId", record.getId(),
                        "providerCode", record.getProviderCode(),
                        "contractType", record.getContractType().getValue(),
                        "signedAt", record.getSignedAt().toString())
        );
    }

    /** 测试合同只保留签署事实和归档命令，绝不能激活正式业务。 */
    private boolean isTestElectronicSign(DistContractSignRecord record) {
        return record != null && record.getBizType() == ContractBizType.TEST_ELECTRONIC_SIGN;
    }

    private boolean hasHistoryBusinessAssociation(DistContractSignRecord record) {
        return record != null && record.getContractType() != null && record.getUserId() != null
            && record.getBizType() != null && record.getBizId() != null;
    }

    /** 将线下证明审核结果写为已签合同事实，调用方必须已完成状态 CAS。 */
    private void applyOfflineProofSignature(DistContractSignRecord record, String proofUrls, LocalDateTime signedAt) {
        record.setContractUrl(proofUrls);
        record.setEvidenceUrl(proofUrls);
        record.setProviderCode(OFFLINE_PROOF_PROVIDER);
        record.setProviderStatus("completed");
        record.setContractStatus(ContractStatus.SIGNED);
        record.setSignedAt(signedAt);
        record.setViewedAt(record.getViewedAt() == null ? signedAt : record.getViewedAt());
        record.setConfirmSource(OFFLINE_PROOF_CONFIRM_SOURCE);
        record.setSignChannel("admin");
        record.setArchiveStatus("not_required");
        record.setArchiveNextRetryAt(null);
        record.setArchiveError(null);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (isNotBlank(value)) return value.trim();
        }
        return null;
    }

    private String safePrefix(String value) {
        if (value == null || value.isBlank()) return "";
        return value.substring(0, Math.min(value.length(), 12));
    }

    private String miniProgramIdType(String value) {
        if (value == null || value.isBlank()) return "blank";
        if (value.startsWith("gh_")) return "original-gh";
        if (value.startsWith("wx")) return "appid-like";
        return "other";
    }

    private DistUser requireCurrentUser(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("用户未登录");
        }
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        return user;
    }

    /**
     * 合同记录既要存在，也必须属于当前用户本人，防止跨账号查看或确认。
     */
    private DistContractSignRecord requireAccessibleRecord(Long distUserId, Long recordId) {
        requireCurrentUser(distUserId);
        DistContractSignRecord record = getById(recordId);
        if (record == null) {
            throw new ServiceException("合同记录不存在");
        }
        boolean participant = participantMapper.selectCount(
                new LambdaQueryWrapper<DistContractParticipant>()
                        .eq(DistContractParticipant::getContractRecordId, recordId)
                        .eq(DistContractParticipant::getParticipantUserId, distUserId)) > 0;
        if (!Objects.equals(record.getUserId(), distUserId) && !participant) {
            throw new ServiceException("无权查看该合同");
        }
        return record;
    }

    /**
     * 签约中心按用户拉取全部记录，再由内存排序决定展示优先级。
     */
    private List<DistContractSignRecord> listUserRecords(Long userId) {
        List<Long> participantRecordIds = participantMapper.selectList(
                        new LambdaQueryWrapper<DistContractParticipant>()
                                .eq(DistContractParticipant::getParticipantUserId, userId))
                .stream().map(DistContractParticipant::getContractRecordId).distinct().toList();
        LambdaQueryWrapper<DistContractSignRecord> query = new LambdaQueryWrapper<>();
        query.eq(DistContractSignRecord::getUserId, userId);
        if (!participantRecordIds.isEmpty()) {
            query.or().in(DistContractSignRecord::getId, participantRecordIds);
        }
        List<DistContractSignRecord> records = list(
                query
        );
        return records != null ? records : new ArrayList<>();
    }

    /**
     * 合同展示优先级先看合同类型，再看待签/已签/已取消状态，最后按主键稳定排序。
     */
    private Comparator<DistContractSignRecord> buildRecordComparator() {
        return Comparator
                .comparingInt((DistContractSignRecord record) -> getContractTypeOrder(record.getContractType()))
                .thenComparingInt(record -> record.getContractStatus() == ContractStatus.PENDING_SIGN ? 0 : record.getContractStatus() == ContractStatus.SIGNED ? 1 : 2)
                .thenComparing(DistContractSignRecord::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    /**
     * 卡片视图保留签约中心列表最关心的摘要信息。
     */
    private AppContractSignCenterVO.ContractCardVO toCardVo(DistContractSignRecord record) {
        return AppContractSignCenterVO.ContractCardVO.builder()
                .id(record.getId())
                .contractNo(defaultString(record.getContractNo()))
                .contractType(getContractTypeCode(record.getContractType()))
                .contractTypeText(resolveContractTypeText(record.getContractType()))
                .contractTitle(defaultDisplay(record.getContractTitle()))
                .contractStatus(getContractStatusCode(record.getContractStatus()))
                .contractStatusText(resolveContractStatusText(record.getContractStatus()))
                .contractUrl(defaultString(record.getContractUrl()))
                .bizType(record.getBizType() != null ? record.getBizType().getValue() : "")
                .bizId(record.getBizId())
                .partyAName(resolvePartyADisplayName(record))
                .partyBName(resolvePartyBDisplayName(record))
                .signedAt(record.getSignedAt())
                .signedAtText(formatDateTime(record.getSignedAt()))
                .actionText(resolveActionText(record.getContractStatus()))
                .actionEnabled(resolveActionEnabled(record.getContractStatus()))
                .providerCode(defaultString(record.getProviderCode()))
                .providerName(providerName(record.getProviderCode()))
                .channelVersion(record.getElectronicSignChannelVersion())
                .providerStatus(defaultString(record.getProviderStatus()))
                .archiveStatus(defaultString(record.getArchiveStatus()))
                .build();
    }

    /**
     * 详情视图输出完整签约快照，供小程序详情页直接渲染。
     */
    private AppContractDetailVO toDetailVo(DistContractSignRecord record) {
        return AppContractDetailVO.builder()
                .id(record.getId())
                .contractNo(defaultString(record.getContractNo()))
                .contractType(getContractTypeCode(record.getContractType()))
                .contractTypeText(resolveContractTypeText(record.getContractType()))
                .contractTitle(defaultDisplay(record.getContractTitle()))
                .contractStatus(getContractStatusCode(record.getContractStatus()))
                .contractStatusText(resolveContractStatusText(record.getContractStatus()))
                .contractUrl(defaultString(record.getContractUrl()))
                .templateCode(defaultString(record.getTemplateCode()))
                .templateVersion(defaultString(record.getTemplateVersion()))
                .contentSnapshot(defaultString(record.getContentSnapshot()))
                .partyAName(resolvePartyADisplayName(record))
                .partyBName(resolvePartyBDisplayName(record))
                .signerName(defaultString(record.getSignerName()))
                .signerPhone(defaultString(record.getSignerPhone()))
                .signerIdCardNo(defaultString(record.getSignerIdCardNo()))
                .bizType(record.getBizType() != null ? record.getBizType().getValue() : "")
                .bizId(record.getBizId())
                .viewedAt(record.getViewedAt())
                .viewedAtText(formatDateTime(record.getViewedAt()))
                .signedAt(record.getSignedAt())
                .signedAtText(formatDateTime(record.getSignedAt()))
                .confirmSource(defaultString(record.getConfirmSource()))
                .signChannel(defaultString(record.getSignChannel()))
                .actionText(resolveActionText(record.getContractStatus()))
                .actionEnabled(resolveActionEnabled(record.getContractStatus()))
                .providerCode(defaultString(record.getProviderCode()))
                .providerName(providerName(record.getProviderCode()))
                .channelVersion(record.getElectronicSignChannelVersion())
                .providerFlowId(defaultString(record.getProviderFlowId()))
                .providerStatus(defaultString(record.getProviderStatus()))
                .evidenceUrl(defaultString(record.getEvidenceUrl()))
                .archivedAt(record.getArchivedAt())
                .build();
    }

    private DistContractSignRecord findActiveContract(ContractType type, Long bizId) {
        return getOne(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractType, type)
                .eq(DistContractSignRecord::getBizId, bizId)
                .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                .last("LIMIT 1"), false);
    }

    private DistContractSignRecord findRegionPromotionContract(Long applicationId) {
        return getOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getBizType, ContractBizType.REGION_PROMOTION_APPLICATION)
            .eq(DistContractSignRecord::getBizId, applicationId)
            .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
            .orderByDesc(DistContractSignRecord::getId)
            .last("LIMIT 1"), false);
    }

    private DistContractSignRecord requireRegionPromotionContractForApplicant(Long storeUserId, Long applicationId) {
        requireCurrentUser(storeUserId);
        DistRegionPromotionApplication application = regionPromotionService.requireApplication(applicationId);
        if (!Objects.equals(application.getApplicantUserId(), storeUserId)) {
            throw new ServiceException("无权操作该区域经营协议");
        }
        DistContractSignRecord record = application.getContractRecordId() == null ? null
            : getById(application.getContractRecordId());
        if (record == null || record.getBizType() != ContractBizType.REGION_PROMOTION_APPLICATION
            || !Objects.equals(record.getBizId(), applicationId)) {
            throw new ServiceException("区域经营协议尚未生成，请先生成协议");
        }
        return record;
    }

    private boolean hasRegionPromotionExternalEvidence(Long applicationId) {
        List<DistContractSignRecord> records = list(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getBizType, ContractBizType.REGION_PROMOTION_APPLICATION)
            .eq(DistContractSignRecord::getBizId, applicationId));
        return records.stream()
            // 后台受控重建已先撤销企宗流程并以 CAS 固化该状态；旧流程号必须保留审计，
            // 但不能再反向阻断同一事务内按当前有效配置生成的新合同。
            .filter(record -> !"admin_rebuild_cancelled".equals(record.getProviderStatus()))
            .anyMatch(this::hasExternalEvidence);
    }

    /** 企宗流程、签署结果、归档结果或未知远端状态均属于外部法律证据，禁止自动改写主体。 */
    private boolean hasExternalEvidence(DistContractSignRecord record) {
        if (record == null) return false;
        // 历史模拟合同同样是已经落库的签署台账，不能在 prepare 中静默转换为企宗合同。
        // 是否作废必须走独立、可审计的人工流程；已签合同无论渠道如何都永久视为已有证据。
        if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())
            || record.getContractStatus() == ContractStatus.SIGNED) {
            return true;
        }
        if (isNotBlank(record.getProviderFlowId()) || record.getContractStatus() == ContractStatus.SIGNED
            || record.getArchivedAt() != null) {
            return true;
        }
        String providerStatus = defaultString(record.getProviderStatus());
        return !providerStatus.isBlank() && !"not_started".equals(providerStatus)
            && !"binding_repaired".equals(providerStatus);
    }

    private boolean isReusableRegionPromotionContract(DistContractSignRecord record, ContractType expectedType,
                                                       DistRegionPromotionApplication application) {
        boolean sameBusinessContract = record.getContractStatus() == ContractStatus.PENDING_SIGN
            && record.getContractType() == expectedType
            && Objects.equals(record.getUserId(), application.getApplicantUserId())
            && record.getPartyBCompanyId() == null;
        if (!sameBusinessContract || !Objects.equals(record.getProviderCode(), resolveSignProviderCode())) {
            return false;
        }
        if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            return isSimulationPermitted() && !isNotBlank(record.getProviderFlowId())
                && record.getArchivedAt() == null && hasCompleteRegionPromotionSigningSnapshot(record);
        }
        if (hasExternalEvidence(record)) {
            // 企宗流程一旦创建，合同主体、模板和参与方已经冻结在远端流程中。
            // 此后即使后台模板或主体配置变更，也必须复用原流程，不能按当前配置替换合同。
            return QizongTemplateMappingService.PROVIDER_CODE.equals(record.getProviderCode())
                && isNotBlank(record.getProviderFlowId())
                // 模板配置发生变化后，旧远端流程仍然是法律证据，不能继续把用户送入旧模板；
                // 交由后台“重建区域协议”先撤销旧流程，再按新配置生成新合同。
                && hasCompleteRegionPromotionSigningSnapshot(record);
        }
        return hasCompleteRegionPromotionSigningSnapshot(record);
    }

    /** 按已冻结的签署渠道校验待签快照；模拟协议只需本地业务主体，企宗协议仍需完整远端映射。 */
    private boolean hasCompleteRegionPromotionSigningSnapshot(DistContractSignRecord record) {
        if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            // 测试协议只校验本地业务主体快照，不要求企宗身份、印章或模板映射。
            DistCompany company = record.getCompanyId() == null ? null : distCompanyMapper.selectById(record.getCompanyId());
            return company != null && "0".equals(company.getStatus())
                && "group".equals(company.getCompanyType())
                && Objects.equals(record.getPartyACompanyId(), company.getId())
                && isNotBlank(record.getPartyAName()) && isNotBlank(record.getSignerName());
        }
        if (record.getCompanyId() == null
            || !isNotBlank(record.getSealId())
            || !Objects.equals(record.getPartyACompanyId(), record.getCompanyId())
            || !Objects.equals(record.getPartyACompanyTenantId(), record.getCompanyTenantId())
            || !Objects.equals(record.getPartyASealId(), record.getSealId())
            || !QizongTemplateMappingService.PROVIDER_CODE.equals(record.getProviderCode())
            || record.getTemplateId() == null
            || !isNotBlank(record.getTemplateCode())
            || !isNotBlank(record.getTemplateVersion())
            || "pending-template-upload".equals(record.getTemplateVersion())
            || !isNotBlank(record.getTemplateFingerprint())
            || !isNotBlank(record.getTemplateFieldMappingSnapshot())
            || !isNotBlank(record.getOrganizationRoleKey())
            || !isNotBlank(record.getPersonRoleKey())) {
            return false;
        }
        DistCompany company = distCompanyMapper.selectById(record.getCompanyId());
        if (company == null
            || !"0".equals(company.getStatus())
            || !"ready".equals(company.getQizongStatus())
            || !Objects.equals(record.getCompanyTenantId(), company.getQizongOrganizationOpenId())
            || !Objects.equals(record.getSealId(), company.getQizongSealId())
            || !Objects.equals(record.getPartyAName(), resolveQizongOrganizationName(company))) {
            return false;
        }
        DistContractTemplate template = distContractTemplateMapper.selectById(record.getTemplateId());
        if (template == null) return false;
        List<DistContractTemplateFieldMapping> mappings = distContractTemplateFieldMappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getTemplateId, template.getId())
                .orderByAsc(DistContractTemplateFieldMapping::getId));
        return Objects.equals(record.getTemplateFingerprint(),
            QizongContractMappingFingerprint.template(template, mappings));
    }

    private void cancelUnstartedRegionPromotionContract(DistContractSignRecord record) {
        record.setContractStatus(ContractStatus.CANCELLED);
        record.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
        boolean localSimulation = LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode());
        record.setProviderStatus(localSimulation ? "superseded_by_qizong" : "binding_repaired");
        record.setRemark(localSimulation
            ? "历史本地模拟签署记录已作废；区域资格经营协议将按企宗电子签模板重新生成"
            : "签署快照不完整或已与当前配置不一致，已自动作废；新合同将按当前签署配置重新生成");
        record.setUpdateBy(localSimulation ? "region-promotion-qizong-migration" : "contract-snapshot-rebuild");
        if (!updateById(record)) {
            throw new ServiceException("作废旧区域经营协议失败");
        }
        participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, record.getId()));
    }

    private ContractType regionPromotionContractType(String level) {
        return switch (level) {
            case IDistRegionPromotionApplicationService.PROVINCE -> ContractType.PROVINCE_OPERATION;
            case IDistRegionPromotionApplicationService.CITY -> ContractType.CITY_OPERATION;
            case IDistRegionPromotionApplicationService.DISTRICT -> ContractType.DISTRICT_OPERATION;
            default -> throw new ServiceException("资格申请目标级别无效，请联系管理员核查");
        };
    }

    private String regionalContractTitle(String level) {
        return switch (level) {
            case IDistRegionPromotionApplicationService.PROVINCE -> "一车科技省级事业合伙人服务协议";
            case IDistRegionPromotionApplicationService.CITY -> "一车科技市级事业合伙人服务协议";
            case IDistRegionPromotionApplicationService.DISTRICT -> "一车科技区县级事业合伙人服务协议";
            default -> "区域经营协议";
        };
    }

    private String regionalContractTitle(ContractType contractType) {
        return switch (contractType) {
            case PROVINCE_OPERATION -> "一车科技省级事业合伙人服务协议";
            case CITY_OPERATION -> "一车科技市级事业合伙人服务协议";
            case DISTRICT_OPERATION -> "一车科技区县级事业合伙人服务协议";
            default -> "区域合作协议";
        };
    }

    private DistContractSignRecord baseContract(DistUser signer, ContractType type,
                                                ContractBizType bizType, Long bizId,
                                                String title) {
        return baseContract(signer, type, bizType, bizId, title, true);
    }

    private DistContractSignRecord baseContract(DistUser signer, ContractType type,
                                                ContractBizType bizType, Long bizId,
                                                String title, boolean electronicSnapshot) {
        DistContractSignRecord record = new DistContractSignRecord();
        record.setContractNo(type.name().substring(0, Math.min(3, type.name().length()))
                + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        record.setContractType(type);
        record.setContractTitle(title);
        record.setContractStatus(ContractStatus.PENDING_SIGN);
        record.setUserId(signer.getId());
        record.setBizType(bizType);
        record.setBizId(bizId);
        record.setTemplateVersion("pending-template-upload");
        // 区域经营协议的企宗模板按代理层级选择，甲方主体在 applyRegionOperationSnapshot
        // 中解析为集团；这里不能先按代理账号主体套用 region_operation 通用模板。
        if (electronicSnapshot && type != ContractType.REGION_OPERATION && type != ContractType.MARKETING_MANAGER) {
            applyUserCompanySnapshot(record, signer);
        }
        record.setPartyBName(isNotBlank(signer.getRealName()) ? signer.getRealName() : signer.getUsername());
        record.setSignerName(record.getPartyBName());
        record.setSignerPhone(signer.getPhone());
        record.setSignerIdCardNo(signer.getIdCardNo());
        // 真实/模拟 Provider 在主体确定后由公司×合同模板快照统一解析；
        // 不读取本地流程配置或渠道配置作为前置条件。
        record.setProviderStatus("not_started");
        record.setArchiveStatus("waiting_signature");
        record.setSignChannel(SIGN_CHANNEL_MINIAPP);
        record.setCreateBy("app:" + signer.getId());
        return record;
    }

    /** 线下证明合同仍冻结业务主体，但不需要读取企宗模板或渠道配置。 */
    private void applyBusinessCompanySnapshot(DistContractSignRecord record, DistUser signer) {
        DistCompany company = signer == null || signer.getCompanyId() == null
            ? null : distCompanyMapper.selectById(signer.getCompanyId());
        if (company == null && signer != null && signer.getStoreId() != null) {
            company = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, signer.getStoreId())
                .last("LIMIT 1"), false);
        }
        if (company == null || !isNotBlank(company.getCompanyName())) {
            throw new ServiceException("账号尚未绑定有效的分公司主体");
        }
        record.setCompanyId(company.getId());
        record.setCompanyTenantId(company.getQizongOrganizationOpenId());
        record.setSealId(company.getQizongSealId());
        // 企宗 API 的企业主体名称必须与合同甲方快照一致；
        // 后台允许企业工商名称与企宗电子签展示名称不同，因此优先冻结企宗名称。
        record.setPartyAName(firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName()));
    }

    /** 购车合同始终冻结订单门店所属集团的企业身份和模板，门店只承担履约职责。 */
    private void applyPurchaseCompanySnapshot(DistContractSignRecord record, CarOrder order) {
        applyCompanySnapshot(record, resolvePurchaseContractGroupCompany(order));
    }

    /**
     * 旧购车合同在企宗流程尚未创建时，可以安全升级为“集团甲方 + 集团模板”。
     * 一旦已经有企宗流程标识，企业参与方已经成为供应商侧事实，只能撤销后重新生成。
     */
    private void refreshPendingPurchaseContractForGroup(DistContractSignRecord record, CarOrder order) {
        if (!canBackfillCompanySnapshot(record)) {
            return;
        }
        DistCompany group = resolvePurchaseContractGroupCompany(order);
        boolean groupChanged = !Objects.equals(record.getCompanyId(), group.getId());
        boolean legacyFlowSnapshot = record.getFlowConfigId() != null
            || record.getFlowConfigVersion() != null
            || isNotBlank(record.getFlowConfigSnapshot())
            || isNotBlank(record.getFlowSelectionSnapshot());
        boolean currentModeRequiresQizongTemplate = "qizong".equals(resolveSignProviderCode());
        boolean snapshotIncomplete = record.getCompanyId() == null
            || !isNotBlank(record.getPartyAName())
            || LEGACY_PLATFORM_PARTY_A_NAME.equals(record.getPartyAName())
            || (currentModeRequiresQizongTemplate && isCompanySnapshotIncomplete(record));
        if (!groupChanged && !legacyFlowSnapshot && !snapshotIncomplete
                && Objects.equals(record.getPartyAName(), resolveCompanyPartyAName(group))) {
            return;
        }

        record.setFlowConfigId(null);
        record.setFlowConfigVersion(null);
        record.setFlowConfigSnapshot(null);
        record.setFlowSelectionSnapshot(null);
        record.setProviderDocumentId(null);
        record.setProviderRequestId(null);
        record.setProviderCallbackMessageId(null);
        record.setProviderStatus("not_started");
        record.setProviderStatusChangedAt(LocalDateTime.now());
        record.setArchiveStatus("waiting_signature");
        applyCompanySnapshot(record, group, true);
        record.setContentSnapshot(refreshPurchaseContractPartyASnapshot(record, order, group));
        record.setUpdateBy("purchase-contract-group-subject-refresh");
        if (!updateById(record)) {
            throw new ServiceException("刷新购车合同集团签约主体失败");
        }
        participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, record.getId()));
    }

    /** 旧待签合同仅补充此前未记录的车辆和费用字段，不改动已有的成交价等冻结事实。 */
    private void backfillPendingPurchaseFields(DistContractSignRecord record, CarOrder order) {
        if (!canBackfillCompanySnapshot(record) || !isNotBlank(record.getContentSnapshot())) return;
        try {
            JsonNode saved = objectMapper.readTree(record.getContentSnapshot());
            if (!(saved instanceof ObjectNode fields)) return;
            DistUser owner = distUserService.getById(record.getUserId());
            if (owner == null) return;
            JsonNode current = objectMapper.readTree(buildPurchaseContractSnapshot(order, owner));
            boolean changed = false;
            for (String key : List.of("vehicleBrand", "vehicleBrandModel", "vehicleModelName",
                "vehicleVariantName", "vehicleColor", "vehiclePriceUppercase", "totalAmountUppercase",
                "customerServiceFeeCents", "gpsFeeCents", "otherFeeCents")) {
                JsonNode value = current.get(key);
                if (!fields.hasNonNull(key) && value != null && !value.isNull()) {
                    fields.set(key, value);
                    changed = true;
                }
            }
            if (changed) {
                record.setContentSnapshot(objectMapper.writeValueAsString(fields));
                record.setUpdateBy("purchase-contract-fields-backfill");
                if (!updateById(record)) throw new ServiceException("补齐待签购车合同业务字段失败");
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("待签购车合同业务快照格式异常，无法补齐字段");
        }
    }
    private void backfillPendingUserCompanySnapshot(DistContractSignRecord record, DistUser signer) {
        if (!canBackfillCompanySnapshot(record) || !isCompanySnapshotIncomplete(record)) {
            return;
        }
        applyUserCompanySnapshot(record, signer);
        persistCompanySnapshotBackfill(record, "user-contract-company-backfill");
    }

    private boolean canBackfillCompanySnapshot(DistContractSignRecord record) {
        return record != null
                && record.getContractStatus() == ContractStatus.PENDING_SIGN
                && !isNotBlank(record.getProviderFlowId());
    }

    private boolean isCompanySnapshotIncomplete(DistContractSignRecord record) {
        boolean region = ContractType.isRegionalOperation(record.getContractType());
        boolean roleKeyIncomplete = !isNotBlank(record.getOrganizationRoleKey())
            || (region
                ? !isNotBlank(record.getCounterpartyOrganizationRoleKey())
                    && !isNotBlank(record.getPersonRoleKey())
                : !isNotBlank(record.getPersonRoleKey()));
        return record.getCompanyId() == null
                || !isNotBlank(record.getSealId())
                || !isNotBlank(record.getTemplateCode())
                || roleKeyIncomplete
                || !isNotBlank(record.getPartyAName())
                || LEGACY_PLATFORM_PARTY_A_NAME.equals(record.getPartyAName());
    }

    private void persistCompanySnapshotBackfill(DistContractSignRecord record, String updateBy) {
        record.setUpdateBy(updateBy);
        if (!updateById(record)) {
            throw new ServiceException("补齐合同主体和模板快照失败");
        }
    }

    private void applyUserCompanySnapshot(DistContractSignRecord record, DistUser signer) {
        applyCompanySnapshot(record, resolveHeadquartersCompany());
    }

    private void applyCompanySnapshot(DistContractSignRecord record, DistCompany company) {
        applyCompanySnapshot(record, company, false);
    }

    private void applyCompanySnapshot(DistContractSignRecord record, DistCompany company,
                                      boolean replaceLegacyFrozenSnapshot) {
        // 当前签约模式固定为总部企业代发；业务门店/区域公司不再充当合同甲方。
        company = resolveHeadquartersCompany();
        record.setCompanyId(company.getId());
        record.setCompanyTenantId(company.getQizongOrganizationOpenId());
        record.setSealId(company.getQizongSealId());
        // 企宗 API 的企业主体名称必须与合同甲方快照一致；
        // 企宗后台展示名称可能与工商名称不同，真实签约优先冻结企宗企业名称。
        record.setPartyAName(firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName()));
        // 已有旧合同保留原流程/渠道快照，后台配置调整不得改写历史法律证据。
        boolean legacyFrozen = !replaceLegacyFrozenSnapshot && record.getId() != null && record.getTemplateId() == null
            && (record.getFlowConfigId() != null || isNotBlank(record.getProviderCode()));
        if (legacyFrozen) {
            // 历史合同只允许补齐企业名称快照，不重新读取当前模板、流程或渠道配置。
            return;
        }

        // 新合同只使用部署选择的 Provider 和公司×合同模板映射，不读取本地流程配置或渠道表。
        String providerCode = resolveDirectProviderCode();
        record.setProviderCode(providerCode);
        record.setElectronicSignChannelConfigId(null);
        record.setElectronicSignChannelVersion(0);
        record.setElectronicSignChannelSnapshot(
            "{\"providerCode\":\"" + providerCode + "\",\"source\":\"company_template_mapping\"}");
        DistContractTemplate template = "qizong".equals(providerCode)
            ? contractConfigurationValidationService.validateNewContract(record.getContractType(), company) : null;
        if (template != null) {
            List<DistContractTemplateFieldMapping> mappings = distContractTemplateFieldMappingMapper.selectList(
                new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                    .eq(DistContractTemplateFieldMapping::getTemplateId, template.getId())
                    .orderByAsc(DistContractTemplateFieldMapping::getId));
            record.setTemplateId(template.getId());
            record.setTemplateCode(template.getTemplateCode());
            record.setTemplateVersion(isNotBlank(template.getTemplateVersion())
                ? template.getTemplateVersion() : "pending-template-upload");
            record.setOrganizationRoleKey(template.getOrganizationRoleKey());
            record.setCounterpartyOrganizationRoleKey(null);
            record.setPersonRoleKey(template.getPersonRoleKey());
            record.setTemplateFingerprint(QizongContractMappingFingerprint.template(template, mappings));
            try {
                record.setTemplateFieldMappingSnapshot(objectMapper.writeValueAsString(mappings));
            } catch (Exception exception) {
                throw new ServiceException("冻结企宗电子签模板字段映射失败");
            }
        } else {
            record.setTemplateVersion("pending-template-upload");
        }
    }

    private DistCompany resolveHeadquartersCompany() {
        List<DistCompany> companies = distCompanyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "group")
            .isNull(DistCompany::getParentId)
            .eq(DistCompany::getStatus, "0")
            .orderByAsc(DistCompany::getId));
        if (companies.size() != 1) {
            throw new ContractConfigurationException("HEADQUARTERS_NOT_READY", companies.isEmpty()
                ? "请先在分公司管理维护一个启用的集团类型总公司"
                : "存在多个启用的集团类型总公司，请先完成主体资料核对",
                Map.of("action", "ADMIN_CONFIG_REQUIRED"));
        }
        return companies.get(0);
    }

    /** 新合同的真实/模拟 provider 只由部署开关决定，绝不因缺配置静默回退模拟。 */
    private String resolveDirectProviderCode() {
        String providerCode = resolveSignProviderCode();
        if ("qizong".equals(providerCode)) {
            contractConfigurationValidationService.validateRuntimeReadiness();
        } else if (!isSimulationPermitted()) {
            throw new ServiceException("本地模拟签署未获授权；请启用企宗电子签真实模式");
        }
        return providerCode;
    }

    /** 营销主管使用独立劳务合作协议模板，不能复用门店负责人合作协议。 */
    private String resolveTemplateKey(ContractType contractType) {
        return contractType.getValue();
    }

    private String buildMarketingManagerStoreSnapshot(DistUser user, DistStore store,
                                                         DistCompany company,
                                                         int completedOrders, int target) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        long managerRewardCents = marketingManagerOnboardingService.getConfiguredManagerRewardCents();
        LocalDateTime createdAt = LocalDateTime.now();
        snapshot.put("agreementType", ContractType.MARKETING_MANAGER.getValue());
        snapshot.put("contractTitle", MARKETING_MANAGER_CONTRACT_TITLE);
        snapshot.put("templateVersion", MARKETING_MANAGER_TEMPLATE_VERSION);
        snapshot.put("applicantUserId", user.getId());
        snapshot.put("applicantName", defaultString(user.getRealName(), user.getUsername()));
        snapshot.put("signerName", defaultString(user.getRealName(), user.getUsername()));
        snapshot.put("signerPhone", defaultString(user.getPhone()));
        snapshot.put("signerIdCardNo", defaultString(user.getIdCardNo()));
        snapshot.put("promotionCode", defaultString(user.getPromotionCode()));
        snapshot.put("companyId", company.getId());
        snapshot.put("companyName", company.getCompanyName());
        snapshot.put("unifiedSocialCreditCode", defaultString(company.getUnifiedSocialCreditCode()));
        snapshot.put("registeredAddress", defaultString(company.getRegisteredAddress()));
        snapshot.put("storeId", store.getId());
        snapshot.put("storeName", store.getStoreName());
        snapshot.put("storeLocation", defaultString(store.getLocation()));
        snapshot.put("qualifiedOrderCount", completedOrders);
        snapshot.put("targetOrderCount", target);
        snapshot.put("termMonths", 12);
        snapshot.put("monthlyValidOrderTarget", 2);
        snapshot.put("managerRewardCents", managerRewardCents);
        snapshot.put("validOrderRule", "客户下单并成功支付订金，且订单未取消或跳过");
        snapshot.put("ordinaryMemberDepth", "unlimited");
        snapshot.put("peerManagerRule", "同级营销主管本人计入，其下级停止向上穿透");
        snapshot.put("createdAt", createdAt.toString());
        snapshot.put("clauses", List.of(
            Map.of("title", "第一条 合作方式", "content", "乙方以营销主管身份与甲方建立劳务合作关系，协助甲方开展门店日常运营、客户接待、车辆推介及售后跟进等工作。乙方原有车主或业务员账号身份不因本协议改变。"),
            Map.of("title", "第二条 合作期限", "content", "合作期限自本协议签署之日起12个月，期满后双方可协商续签。"),
            Map.of("title", "第三条 管理奖励", "content", "乙方管理团队每产生一笔支付订金的有效订单，按本协议冻结的管理奖规则计一次奖励。普通成员分支持续向下穿透；遇到同级营销主管时，该主管本人计入，其下级不再向上穿透。"),
            Map.of("title", "第四条 有效订单与结算", "content", "有效订单指新车订单已成功支付订金，且订单未取消或跳过。订金或整单退款按平台既有冲正规则处理；同一订单的直推奖励与管理奖继续执行互斥规则。"),
            Map.of("title", "第五条 甲方权利义务", "content", "甲方提供门店业务支持、规则说明和合规结算，并有权核查异常、虚假或违反平台规则的订单。"),
            Map.of("title", "第六条 乙方权利义务", "content", "乙方应遵守业务规范，保护客户信息，不得虚构交易或从事损害甲方权益的行为；合作期间每月目标不少于2笔有效订单。本项目不因未达目标自动暂停资格或扣减奖励。"),
            Map.of("title", "第七条 保密及违约", "content", "乙方应对客户资料、经营数据和奖励规则承担保密义务。违反本协议或平台规则的，甲方可依约追究责任。"),
            Map.of("title", "第八条 变更、终止与争议处理", "content", "本协议的变更、终止以平台留存记录及双方确认结果为准；发生争议时，双方应先协商处理，协商不成的按甲方所属公司主体所在地规则处理。")
        ));
        return writeSnapshot(snapshot);
    }

    /** 尚未发起供应商流程的历史待签合同可以安全刷新为本次审核冻结的分公司和协议模板。 */
    private void refreshPendingMarketingManagerSnapshot(DistContractSignRecord record,
                                                          DistUser user,
                                                          DistStore store,
                                                          DistCompany company,
                                                          int completedOrders,
                                                          int target) {
        if (record.getContractStatus() != ContractStatus.PENDING_SIGN) return;
        if (isNotBlank(record.getProviderFlowId())) {
            if (!Objects.equals(record.getCompanyId(), company.getId())) {
                throw new ServiceException("电子签流程已发起，合同主体不能再变更");
            }
            return;
        }
        record.setContractTitle(MARKETING_MANAGER_CONTRACT_TITLE);
        applyCompanySnapshot(record, company);
        if (!"qizong".equals(record.getProviderCode())) {
            record.setTemplateVersion(MARKETING_MANAGER_TEMPLATE_VERSION);
        }
        record.setContentSnapshot(buildMarketingManagerStoreSnapshot(
            user, store, company, completedOrders, target));
        record.setUpdateBy("manager-store-contract-refresh");
        if (!updateById(record)) {
            throw new ServiceException("刷新门店合作协议主体失败");
        }
        participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, record.getId()));
    }

    private void applyRegionOperationSnapshot(DistContractSignRecord record, DistCompany agentCompany) {
        // 区域业务保留原分公司归属，电子合同由总部企业与个人用户签署。
        if (agentCompany == null || !isNotBlank(agentCompany.getCompanyName())) {
            throw new ServiceException("代理账号尚未绑定有效的分公司主体");
        }
        DistCompany group = resolveHeadquartersCompany();
        record.setCompanyId(group.getId());
        record.setCompanyTenantId(group.getQizongOrganizationOpenId());
        record.setSealId(group.getQizongSealId());
        record.setPartyACompanyId(group.getId());
        record.setPartyACompanyTenantId(group.getQizongOrganizationOpenId());
        record.setPartyASealId(group.getQizongSealId());
        record.setPartyBCompanyId(null);
        record.setPartyBCompanyTenantId(null);
        record.setPartyBSealId(null);
        record.setPartyAName(resolveQizongOrganizationName(group));
        record.setPartyBName(firstNonBlank(record.getSignerName(), record.getPartyBName()));
        // 当前模板与总部签约主体关联；代理公司只用于业务归属和控件填值。
        String providerCode = resolveDirectProviderCode();
        record.setProviderCode(providerCode);
        record.setElectronicSignChannelConfigId(null);
        record.setElectronicSignChannelVersion(0);
        record.setElectronicSignChannelSnapshot(
            "{\"providerCode\":\"" + providerCode + "\",\"source\":\"company_template_mapping\"}");
        DistContractTemplate template = "qizong".equals(providerCode)
            ? contractConfigurationValidationService.validateNewContract(record.getContractType(), group) : null;
        if (template == null) {
            record.setTemplateVersion("pending-template-upload");
            return;
        }
        List<DistContractTemplateFieldMapping> mappings = distContractTemplateFieldMappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getTemplateId, template.getId())
                .orderByAsc(DistContractTemplateFieldMapping::getId));
        record.setTemplateId(template.getId());
        record.setTemplateCode(template.getTemplateCode());
        record.setTemplateVersion(isNotBlank(template.getTemplateVersion())
            ? template.getTemplateVersion() : "pending-template-upload");
        record.setOrganizationRoleKey(template.getOrganizationRoleKey());
        record.setCounterpartyOrganizationRoleKey(null);
        record.setPersonRoleKey(template.getPersonRoleKey());
        record.setTemplateFingerprint(QizongContractMappingFingerprint.template(template, mappings));
        try {
            record.setTemplateFieldMappingSnapshot(objectMapper.writeValueAsString(mappings));
        } catch (Exception exception) {
            throw new ServiceException("冻结企宗电子签模板字段映射失败");
        }
    }

    /** 企宗企业名称误填为 OrganizationOpenId 时，使用本系统企业名称构造展示和签署数据。 */
    private String resolveQizongOrganizationName(DistCompany company) {
        String configuredName = company == null ? null : firstNonBlank(company.getQizongOrganizationName());
        if (company != null && configuredName != null
            && configuredName.equals(company.getQizongOrganizationOpenId())) {
            configuredName = null;
        }
        return company == null ? null : firstNonBlank(configuredName, company.getCompanyName());
    }

    /**
     * 区域资格申请的合同乙方是原申请人个人；分公司只作为目标区域和业务快照的依据。
     */
    private void applyRegionPromotionSnapshot(DistContractSignRecord record, DistCompany businessCompany) {
        applyRegionOperationSnapshot(record, businessCompany);
        record.setPartyBCompanyId(null);
        record.setPartyBCompanyTenantId(null);
        record.setPartyBSealId(null);
        record.setCounterpartyOrganizationRoleKey(null);
        record.setPartyBName(firstNonBlank(record.getSignerName(), record.getPartyBName()));
    }

    /**
     * 本地模拟允许在企宗尚未开通时验证业务回写；正式签署则必须使用后台已审核并启用的完整主体配置。
     * 合同创建后冻结企业身份、印章和模板，后台换绑不会静默改变待签合同的法律主体。
     */
    private void assertQizongSigningReady(DistContractSignRecord record) {
        if (record.getCompanyId() == null) {
            throw new ServiceException("合同未冻结签约主体，请重新生成合同");
        }
        DistCompany company = distCompanyMapper.selectById(record.getCompanyId());
        if (company == null || !"0".equals(company.getStatus())) {
            throw new ServiceException("合同对应的签约主体不存在或已停用");
        }
        if (record.getContractType() == ContractType.CAR_PURCHASE && !"group".equals(company.getCompanyType())) {
            throw new ServiceException("购车合同必须由集团总部主体发起签约");
        }
        String subjectLabel = firstNonBlank(company.getCompanyName(), "当前签约主体");
        if (!"ready".equals(company.getQizongStatus())) {
            throw new ServiceException(record.getContractType() == ContractType.CAR_PURCHASE
                ? "集团总部“" + subjectLabel + "”企宗电子签企业身份尚未就绪，请先在主体资料完成企业认证"
                : "签约主体“" + subjectLabel + "”企宗电子签企业身份尚未就绪，请先在主体资料完成企业认证");
        }
        List<String> missingQizongFields = new ArrayList<>();
        if (!isNotBlank(company.getQizongOperatorOpenId())) {
            missingQizongFields.add("企宗经办人 OpenId");
        }
        if (!isNotBlank(company.getQizongSealId())) {
            missingQizongFields.add("企宗印章 ID");
        }
        if (!missingQizongFields.isEmpty()) {
            String message = "签约主体“" + subjectLabel + "”企宗电子签配置不完整：缺少"
                + String.join("、", missingQizongFields) + "。请在管理端“主体资料”补齐后重新发起签署";
            throw new ServiceException(record.getContractType() == ContractType.CAR_PURCHASE
                ? "集团总部" + message
                : message);
        }
        if (!Objects.equals(record.getCompanyTenantId(), company.getQizongOrganizationOpenId())) {
            throw new ServiceException("合同冻结的企宗企业身份已与当前主体配置不一致，请取消后重新生成合同");
        }
        boolean roleKeyIncomplete = !isNotBlank(record.getOrganizationRoleKey())
            || !isNotBlank(record.getPersonRoleKey());
        if (!isNotBlank(record.getSealId()) || !isNotBlank(record.getTemplateCode())
                || !isNotBlank(record.getTemplateVersion())
                || "pending-template-upload".equals(record.getTemplateVersion())
                || roleKeyIncomplete) {
            throw new ServiceException("合同冻结的企宗印章、模板或角色键不完整，请维护配置后重新生成合同");
        }
        // 后台联机校验是配置诊断结果，不是用户签署的前置审批。
        // 真实发起时 Provider 会按合同冻结的模板 ID、版本、角色和控件重新查询企宗，
        // 再调用 CreateFlowsByTemplates；以该实时结果判断模板能否签署。
    }

    /**
     * 合同甲方必须与发起企宗电子签时选定的企业主体保持一致。部署未配置企业名称时，
     * 使用中文兜底文案，避免把内部英文占位符展示给用户或写入新的合同参与方记录。
     */
    private String resolvePlatformPartyAName(ContractType contractType) {
        return DEFAULT_PLATFORM_PARTY_A_NAME;
    }

    /**
     * 已创建的待签合同可能仍保存英文占位甲方。展示时按所属集团主体解析甲方名称，
     * 使历史数据无需等待迁移也能正确显示；真实签署前仍建议执行迁移脚本同步参与方快照。
     */
    private String resolvePartyADisplayName(DistContractSignRecord record) {
        if (record != null && record.getContractType() == ContractType.CAR_PURCHASE
                && LEGACY_PLATFORM_PARTY_A_NAME.equals(record.getPartyAName())) {
            CarOrder order = record.getBizId() == null ? null : carOrderService.getById(record.getBizId());
            if (order != null) {
                return resolvePurchaseContractPartyAName(order);
            }
        }
        if (record != null && LEGACY_PLATFORM_PARTY_A_NAME.equals(record.getPartyAName())
                && record.getContractType() != null) {
            return resolvePlatformPartyAName(record.getContractType());
        }
        return defaultString(record == null ? null : record.getPartyAName());
    }

    /** 门店合同的签约相对方是门店负责人；门店名称留在业务快照，不充当签署人姓名。 */
    private String resolvePartyBDisplayName(DistContractSignRecord record) {
        if (record != null && record.getContractType() == ContractType.STORE_COOPERATION) {
            return firstNonBlank(record.getSignerName(), record.getPartyBName());
        }
        return defaultString(record == null ? null : record.getPartyBName());
    }

    /** 线下证明不要求企宗模板配置，但合同甲方仍冻结为集团平台主体。 */
    private void applyOfflineStoreContractPlatformSnapshot(DistContractSignRecord record) {
        DistCompany group = resolveHeadquartersCompany();
        record.setCompanyId(group.getId());
        record.setCompanyTenantId(group.getQizongOrganizationOpenId());
        record.setSealId(group.getQizongSealId());
        record.setPartyAName(firstNonBlank(group.getQizongOrganizationName(), group.getCompanyName()));
    }

    /**
     * 购车合同由订单门店所属的集团总部签署。订单的 storeId 仍冻结提车和履约归属，
     * 但不再决定合同甲方或企宗电子签企业主体。
     */
    private String resolvePurchaseContractPartyAName(CarOrder order) {
        return resolveCompanyPartyAName(resolvePurchaseContractGroupCompany(order));
    }

    private String resolveCompanyPartyAName(DistCompany company) {
        if (company == null || !isNotBlank(company.getCompanyName())) {
            throw new ServiceException("集团总部签约主体未配置有效企业名称");
        }
        return firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName());
    }

    /**
     * 先沿门店主体的组织树查找所属集团。旧数据尚未补齐上级关系时，仅在全局唯一集团
     * 的情况下兜底，避免多集团环境把合同错误地签给其他集团。
     */
    private DistCompany resolvePurchaseContractGroupCompany(CarOrder order) {
        if (order == null || order.getStoreId() == null) {
            throw new ServiceException("购车订单缺少提车门店，无法确定集团签约主体");
        }
        DistCompany current = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, order.getStoreId())
                .last("LIMIT 1"), false);
        if (current == null || !isNotBlank(current.getCompanyName())) {
            throw new ServiceException("所选提车门店尚未维护主体信息，无法确定集团签约主体");
        }
        for (int depth = 0; current != null && depth < 10; depth++) {
            if ("group".equals(current.getCompanyType())) {
                if (!"0".equals(current.getStatus())) {
                    throw new ServiceException("所属集团总部已停用，不能发起购车合同签约");
                }
                if (!isNotBlank(current.getCompanyName())) {
                    throw new ServiceException("所属集团总部缺少企业名称，不能发起购车合同签约");
                }
                return current;
            }
            if (current.getParentId() == null) {
                break;
            }
            current = distCompanyMapper.selectById(current.getParentId());
        }

        List<DistCompany> rootGroups = distCompanyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "group")
            .eq(DistCompany::getStatus, "0")
            .isNull(DistCompany::getParentId)
            .orderByAsc(DistCompany::getId));
        if (rootGroups.isEmpty()) {
            throw new ServiceException("未配置启用的集团总部签约主体");
        }
        if (rootGroups.size() > 1) {
            throw new ServiceException("门店未建立完整集团归属，且系统存在多个集团总部，无法确定购车合同甲方");
        }
        return rootGroups.get(0);
    }

    /** 流程尚未创建时仅更新合同甲方字段，保留已冻结的价格、付款和车辆业务事实。 */
    private String refreshPurchaseContractPartyASnapshot(DistContractSignRecord record, CarOrder order,
                                                         DistCompany group) {
        String partyAName = resolveCompanyPartyAName(group);
        if (!isNotBlank(record.getContentSnapshot())) {
            DistUser owner = distUserService.getById(record.getUserId());
            if (owner == null) {
                throw new ServiceException("购车合同缺少购车人信息，无法刷新集团签约主体");
            }
            return buildPurchaseContractSnapshot(order, owner);
        }
        try {
            JsonNode root = objectMapper.readTree(record.getContentSnapshot());
            if (!(root instanceof ObjectNode fields)) {
                throw new ServiceException("购车合同业务快照格式异常，不能自动切换集团签约主体");
            }
            fields.put("partyAName", partyAName);
            fields.put("contractingCompanyId", group.getId());
            fields.put("contractingCompanyType", "group");
            return objectMapper.writeValueAsString(fields);
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("购车合同业务快照格式异常，不能自动切换集团签约主体");
        }
    }

    /** 已创建的企宗流程不可替换企业参与方；防止旧门店主体绕过新规则继续签署。 */
    private void assertPurchaseContractUsesGroupSubject(DistContractSignRecord record) {
        if (record == null || record.getContractType() != ContractType.CAR_PURCHASE) {
            return;
        }
        DistCompany company = record.getCompanyId() == null ? null : distCompanyMapper.selectById(record.getCompanyId());
        if (company != null && "group".equals(company.getCompanyType()) && "0".equals(company.getStatus())) {
            return;
        }
        if (isNotBlank(record.getProviderFlowId())) {
            throw new ServiceException("该购车合同已按旧门店主体创建企宗流程，请由管理员撤销后重新生成集团合同");
        }
        throw new ServiceException("购车合同未冻结集团总部签约主体，请重新生成合同");
    }

    /**
     * 全局模拟模式下，代理经营协议仍需保留创建时冻结的公司快照；
     * 该判断只控制快照回填，不限制模拟签署的合同类型。
     */
    private boolean isRegionOperationSimulation(DistContractSignRecord record) {
        return record != null
                && ContractType.isRegionalOperation(record.getContractType())
                && LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode());
    }

    private String resolveSignProviderCode() {
        String providerCode = defaultString(contractSignProperties.getDefaultProvider()).trim();
        if (!LocalSimulationElectronicSignProvider.CODE.equals(providerCode) && !"qizong".equals(providerCode)) {
            throw new ServiceException("合同默认电子签提供方配置非法：" + providerCode);
        }
        if (!electronicSignProviderRegistry.supports(providerCode)) {
            throw new ServiceException("合同默认电子签提供方未注册：" + providerCode);
        }
        if (LocalSimulationElectronicSignProvider.CODE.equals(providerCode)
                && contractSignProperties.isProductionProfile()) {
            throw new ServiceException("生产环境禁止创建本地模拟合同，请切换企宗电子签提供方");
        }
        return providerCode;
    }


    /** 原申请人补绑身份证后，只更新尚未发起企宗流程的个人签署资料，不改甲方和模板快照。 */
    private void refreshPendingRegionPromotionSignerIdentity(DistContractSignRecord record) {
        if (isNotBlank(record.getSignerIdCardNo())) return;
        DistUser signer = distUserService.getById(record.getUserId());
        if (signer == null || !isNotBlank(signer.getIdCardNo()) || !isNotBlank(signer.getRealName())) {
            throw new ContractConfigurationException("SIGNER_IDENTITY_REQUIRED",
                "签署人尚未绑定真实姓名和身份证号，请先完成身份证绑定",
                Map.of("recordId", record.getId(), "action", "BIND_IDENTITY"));
        }
        if (!isNotBlank(record.getContentSnapshot())) {
            throw new ServiceException("合同业务快照为空，请联系后台重新生成合同");
        }
        try {
            JsonNode snapshot = objectMapper.readTree(record.getContentSnapshot());
            if (!(snapshot instanceof ObjectNode fields)) {
                throw new ServiceException("合同业务快照格式无效，请联系后台重新生成合同");
            }
            fields.put("signerName", signer.getRealName());
            fields.put("signerPhone", defaultString(signer.getPhone()));
            fields.put("signerIdCardNo", signer.getIdCardNo());
            record.setContentSnapshot(objectMapper.writeValueAsString(fields));
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("更新合同签署人身份快照失败");
        }
        record.setSignerName(signer.getRealName());
        record.setSignerPhone(signer.getPhone());
        record.setSignerIdCardNo(signer.getIdCardNo());
        record.setPartyBName(signer.getRealName());
        record.setUpdateBy("app-identity-binding-sync");
        if (!updateById(record)) {
            throw new ServiceException("更新合同签署人身份快照失败");
        }
        List<DistContractParticipant> participants = participantMapper.selectList(
            new LambdaQueryWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, record.getId())
                .eq(DistContractParticipant::getParticipantUserId, signer.getId())
                .eq(DistContractParticipant::getParticipantType, "person"));
        for (DistContractParticipant participant : participants) {
            participant.setParticipantName(signer.getRealName());
            participant.setParticipantMobile(signer.getPhone());
            participant.setParticipantIdCardNo(signer.getIdCardNo());
            if (participantMapper.updateById(participant) != 1) {
                throw new ServiceException("更新合同签署参与人身份失败");
            }
        }
    }

    /** 按合同创建时冻结的规则参数计算一次日期；三个文本控件共用同一结果。 */
    private void freezeRelativeDates(DistContractSignRecord record) {
        if (!isNotBlank(record.getTemplateFieldMappingSnapshot())) return;
        try {
            JsonNode mappings = objectMapper.readTree(record.getTemplateFieldMappingSnapshot());
            if (!mappings.isArray()) return;
            ObjectNode fields = (ObjectNode) objectMapper.readTree(record.getContentSnapshot());
            if (fields == null) throw new ServiceException("合同业务快照缺失，无法计算日期");
            ObjectNode dates = fields.has("relativeDates") && fields.get("relativeDates") instanceof ObjectNode existing
                ? existing : objectMapper.createObjectNode();
            LocalDate base = fields.hasNonNull("relativeDateBase")
                ? LocalDate.parse(fields.get("relativeDateBase").asText())
                : LocalDate.now(ZoneId.of("Asia/Shanghai"));
            boolean changed = false;
            for (JsonNode mapping : mappings) {
                if (!mapping.hasNonNull("dateRuleId") || "0".equals(mapping.path("enabled").asText())) continue;
                String id = mapping.get("dateRuleId").asText();
                if (dates.has(id)) continue;
                int yearOffset = snapshotInteger(mapping, "dateYearOffset", id);
                int monthOffset = snapshotInteger(mapping, "dateMonthOffset", id);
                int dayOffset = snapshotInteger(mapping, "dateDayOffset", id);
                LocalDate deadline = relativeDeadline(base, yearOffset, monthOffset, dayOffset);
                ObjectNode parts = objectMapper.createObjectNode();
                parts.put("YEAR", String.valueOf(deadline.getYear()));
                parts.put("MONTH", String.format(java.util.Locale.ROOT, "%02d", deadline.getMonthValue()));
                parts.put("DAY", String.format(java.util.Locale.ROOT, "%02d", deadline.getDayOfMonth()));
                parts.put("FULL_DATE", deadline.toString());
                dates.set(id, parts);
                changed = true;
            }
            if (changed) {
                fields.put("relativeDateBase", base.toString());
                fields.set("relativeDates", dates);
                record.setContentSnapshot(objectMapper.writeValueAsString(fields));
                record.setUpdateBy("contract-relative-date-freeze");
                if (!updateById(record)) throw new ServiceException("冻结合同日期失败");
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("合同日期规则快照格式异常");
        }
    }

    private static int snapshotInteger(JsonNode mapping, String field, String ruleId) {
        JsonNode value = mapping.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new ServiceException("合同日期规则快照无效：" + ruleId);
        }
        return value.intValue();
    }

    /** 按年、月、日依次调整；LocalDate 会在每一步自然处理月末和闰年。 */
    static LocalDate relativeDeadline(LocalDate base, int yearOffset, int monthOffset, int dayOffset) {
        if (base == null) {
            throw new ServiceException("合同日期偏移参数无效");
        }
        try {
            return base.plusYears(yearOffset).plusMonths(monthOffset).plusDays(dayOffset);
        } catch (DateTimeException | ArithmeticException exception) {
            throw new ServiceException("合同日期偏移后超出支持范围");
        }
    }

    /** 模拟合同只能在明确授权的非生产环境完成，防止单个配置误带导致测试合同流入生产。 */
    private boolean isSimulationPermitted() {
        return qizongProperties.isSimulationEnabled()
                && qizongProperties.isSimulationAllowed()
                && !contractSignProperties.isProductionProfile();
    }

    /** 归档失败摘要仅用于后台定位问题，必须限制长度以适配数据库字段并避免暴露完整异常链。 */
    private String truncate(String value, int limit) {
        if (!isNotBlank(value)) {
            return "模拟合同归档失败";
        }
        return value.length() <= limit ? value : value.substring(0, limit);
    }

    private String buildPurchaseContractSnapshot(CarOrder order, DistUser owner) {
        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        if (info != null && Integer.valueOf(2).equals(info.getContractFeeFlowVersion())) {
            assertContractQuoteConfirmed(order);
        }
        java.util.Map<String, Object> fields = new java.util.LinkedHashMap<>();
        fields.put("orderId", order.getId());
        fields.put("orderNo", order.getOrderNo());
        fields.put("storeId", order.getStoreId());
        fields.put("partyAName", resolvePurchaseContractPartyAName(order));
        fields.put("contractingCompanyId", resolvePurchaseContractGroupCompany(order).getId());
        fields.put("contractingCompanyType", "group");
        fields.put("buyerUserId", owner.getId());
        fields.put("buyerName", isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        fields.put("signerName", isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        fields.put("signerPhone", defaultString(owner.getPhone()));
        fields.put("signerIdCardNo", defaultString(owner.getIdCardNo()));
        PaymentType paymentType = order.getPaymentType();
        if (paymentType != PaymentType.FULL && paymentType != PaymentType.FREE_CAR
            && paymentType != PaymentType.LOAN) {
            throw new ServiceException("购车合同付款方式无效，无法填写全款和按揭勾选框");
        }
        fields.put("purchaseMode", paymentType.getValue());
        // 两个独立勾选控件从同一个付款方式派生，免费车按全款处理，确保任何有效订单都恰好选中一项。
        boolean loanSelected = paymentType == PaymentType.LOAN;
        fields.put("fullPaymentSelected", !loanSelected);
        fields.put("loanSelected", loanSelected);
        fields.put("freeCarSelected", order.getPaymentType() == PaymentType.FREE_CAR);
        fields.put("totalAmountCents", order.getTotalAmount());
        fields.put("depositAmountCents", order.getDepositAmountCents());
        if (order.getTotalAmount() != null) {
            fields.put("totalAmountUppercase", Convert.digitUppercase(order.getTotalAmount() / 100.0));
        }
        fields.put("distributorAuthorizationRequired", Boolean.TRUE);
        fields.put("distributorAuthorizationTrigger", "purchase_contract_signed");
        fields.put("distributorStatusAfterPurchase", "PENDING_AUTHORIZATION_CONTRACT");
        if (info != null) {
            // 车型配置与颜色按签约时的订单信息冻结，避免主数据后续调整影响合同。
            CarVariant variant = info.getVariantId() == null ? null : carVariantMapper.selectById(info.getVariantId());
            CarModel model = variant == null || variant.getModelId() == null ? null : carModelMapper.selectById(variant.getModelId());
            fields.put("vehicleBrand", model == null ? null : model.getBrand());
            fields.put("vehicleModelName", model == null ? null : model.getName());
            if (model != null) {
                String brand = defaultString(model.getBrand()).trim();
                String modelName = defaultString(model.getName()).trim();
                fields.put("vehicleBrandModel", modelName.startsWith(brand) ? modelName : (brand + " " + modelName).trim());
            }
            fields.put("vehicleVariantName", variant == null ? null : variant.getName());
            fields.put("vehicleColor", info.getVehicleColor());
            fields.put("vehiclePriceCents", info.getCarPriceCents());
            if (info.getCarPriceCents() != null) {
                fields.put("vehiclePriceUppercase", Convert.digitUppercase(info.getCarPriceCents() / 100.0));
            }
            fields.put("baseVehiclePriceCents", info.getBaseVehiclePriceCents());
            fields.put("packageAdjustmentCents", info.getPackageAdjustmentCents());
            fields.put("freeCarSubsidyCapCents", info.getFreeCarSubsidyCapCents());
            fields.put("freeCarSubsidyAppliedCents", info.getFreeCarSubsidyAppliedCents());
            fields.put("freeCarVehicleSelfPayCents", info.getFreeCarVehicleSelfPayCents());
            boolean signedQuoteFlow = Integer.valueOf(2).equals(info.getContractFeeFlowVersion());
            if (signedQuoteFlow) {
                // 合同快照明确记录报价性质，签后实额只进入结算确认，不回写法律文件。
                fields.put("contractFeeFlowVersion", 2);
                fields.put("contractFeeRevision", info.getContractFeeRevision());
                fields.put("feeAmountNature", "签约报价；办理实额有差异时由购车人另行确认差额");
            }
            fields.put("purchaseTaxCents", signedQuoteFlow ? info.getContractPurchaseTaxCents() : info.getQuotedPurchaseTaxCents());
            fields.put("insuranceCents", signedQuoteFlow ? info.getContractInsuranceCents() : info.getQuotedInsuranceCents());
            fields.put("insurancePlanSnapshot", defaultString(info.getInsurancePlanSnapshotJson()));
            fields.put("licenseServiceFeeCents", signedQuoteFlow ? info.getContractLicenseFeeCents() : info.getQuotedLicenseFeeCents());
            Long serviceFee = signedQuoteFlow ? info.getContractCustomerServiceFeeCents() : info.getCustomerServiceFeeCents();
            Long gpsFee = signedQuoteFlow ? info.getContractGpsFeeCents() : info.getGpsFeeCents();
            fields.put("customerServiceFeeCents", serviceFee);
            fields.put("gpsFeeCents", gpsFee);
            if (serviceFee != null && gpsFee != null) {
                fields.put("otherFeeCents", Math.addExact(serviceFee, gpsFee));
            }
            fields.put("downPaymentCents", info.getDownPaymentCents());
            fields.put("vehicleDownPaymentCents", info.getVehicleDownPaymentCents());
            fields.put("upfrontPaymentCents", info.getUpfrontPaymentCents());
            fields.put("financedPrincipalCents", info.getLoanAmountCents());
            fields.put("loanYears", info.getLoanYears());
            fields.put("quoteRuleVersion", info.getQuoteRuleVersion());
        }
        return writeSnapshot(fields);
    }

    private String buildDistributorAuthorizationSnapshot(CarOrder order, DistUser owner) {
        java.util.Map<String, Object> fields = new java.util.LinkedHashMap<>();
        fields.put("orderId", order.getId());
        fields.put("orderNo", order.getOrderNo());
        fields.put("partyAName", resolvePurchaseContractPartyAName(order));
        fields.put("contractingCompanyId", resolvePurchaseContractGroupCompany(order).getId());
        fields.put("contractingCompanyType", "group");
        fields.put("buyerUserId", owner.getId());
        fields.put("buyerName", isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        fields.put("signerName", isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        fields.put("signerPhone", defaultString(owner.getPhone()));
        fields.put("signerIdCardNo", defaultString(owner.getIdCardNo()));
        fields.put("purchaseMode", order.getPaymentType() == null ? "" : order.getPaymentType().getValue());
        fields.put("authorizationScope", "推广卖车及转介绍奖励");
        fields.put("effectiveCondition", "购车合同和分销商授权合同均完成签署");
        return writeSnapshot(fields);
    }

    /** 历史代下单记录可能没有 customerUserId，此时回退到订单创建用户作为购车人。 */
    private Long resolveOrderOwnerUserId(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private boolean isPurchaseContractSigned(Long orderId, Long userId) {
        if (orderId == null || userId == null) return false;
        return getOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
            .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
            .eq(DistContractSignRecord::getBizId, orderId)
            .eq(DistContractSignRecord::getUserId, userId)
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .last("LIMIT 1"), false) != null;
    }

    /** 免费车以已绑定核销资格替代定金到账事实，其余订单仍要求真实定金。 */
    private boolean canSignPurchaseContract(CarOrder order) {
        if (order == null) return false;
        if (PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            return ownerReferralProgramService.hasBoundQualification(order.getId());
        }
        return order.getDepositPaidTime() != null;
    }

    private String writeSnapshot(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new ServiceException("合同业务快照生成失败");
        }
    }

    /**
     * 不同合同类型对应不同业务域的回写动作，统一从这里分发。
     */
    private void syncBusinessSummary(DistContractSignRecord record) {
        if (record.getContractType() == ContractType.MARKETING_MANAGER) {
            syncMarketingManagerSummary(record);
            return;
        }
        if (record.getContractType() == ContractType.STORE_COOPERATION) {
            syncStoreSummary(record);
            return;
        }
        if (record.getContractType() == ContractType.CAR_PURCHASE) {
            syncCarOrderSummary(record);
            return;
        }
        if (record.getContractType() == ContractType.AREA_AUTHORIZATION) {
            regionQualificationService.activateByContract(record);
            return;
        }
        if (ContractType.isRegionalOperation(record.getContractType())) {
            if (record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION) {
                regionPromotionService.completeContractSigning(record);
            } else {
                agentActivationService.activateByContract(record);
            }
        }
    }

    /**
     * 经理合同签署后，要把经理身份、生效状态和合同信息同步到用户角色表。
     */
    private void syncMarketingManagerSummary(DistContractSignRecord record) {
        Long userId = record.getUserId();
        if (userId == null) {
            throw new ServiceException("营销主管合同缺少签署用户");
        }

        assertMarketingManagerStillQualified(record);

        DistUserRole role = distUserRoleService.getById(userId);
        if (role == null) {
            role = new DistUserRole();
            role.setUserId(userId);
        }
        role.setIsMarketingMgr(true);
        role.setContractSigned(true);
        role.setMgrContractNo(record.getContractNo());
        role.setMgrContractUrl(record.getContractUrl());
        role.setMgrContractSignedAt(record.getSignedAt());
        role.setMgrStatus(MANAGER_STATUS_EFFECTIVE);
        if (role.getMgrEffectiveAt() == null) {
            role.setMgrEffectiveAt(record.getSignedAt());
        }

        // 角色记录可能还不存在，因此这里要兼容新增和更新两种路径。
        if (distUserRoleService.getById(userId) == null) {
            distUserRoleService.save(role);
        } else {
            distUserRoleService.updateById(role);
        }
        DistUser activatedUser = marketingManagerOnboardingService.activateAfterSigning(record);
        storeEmploymentService.activateManager(activatedUser, record);
    }

    /** 在生成签约链接、供应商回调和业务生效三个入口都重验三位不同车主资格。 */
    private void assertMarketingManagerStillQualified(DistContractSignRecord record) {
        if (record == null || record.getContractType() != ContractType.MARKETING_MANAGER) {
            return;
        }
        if (!hasCurrentMarketingManagerQualification(record)) {
            throw new ServiceException("营销主管资格已失效，请推荐三位不同车主形成有效购车订单后重新申请");
        }
    }

    private boolean hasCurrentMarketingManagerQualification(DistContractSignRecord record) {
        if (record == null || record.getContractType() != ContractType.MARKETING_MANAGER) {
            return true;
        }
        DistUser user = distUserService.getById(record.getUserId());
        if (!isMarketingManagerApplicantRole(user)) {
            return false;
        }
        DistUserRole role = distUserRoleService.getById(record.getUserId());
        int orderCount = distReferralRecordService.countMarketingManagerQualifiedOrders(record.getUserId());
        int target = role != null && MANAGER_STATUS_EFFECTIVE.equals(role.getMgrStatus())
            && role.getMgrTargetCount() != null ? role.getMgrTargetCount() : 3;
        boolean alreadyEffective = role != null && Boolean.TRUE.equals(role.getIsMarketingMgr())
                && MANAGER_STATUS_EFFECTIVE.equals(role.getMgrStatus())
                && Boolean.TRUE.equals(role.getContractSigned());
        return alreadyEffective || orderCount >= target;
    }

    private void assertMarketingManagerApplicantRole(DistUser user) {
        if (!isMarketingManagerApplicantRole(user)) {
            throw new ServiceException("只有车主或业务员可以申请营销主管");
        }
    }

    private boolean isMarketingManagerApplicantRole(DistUser user) {
        return user != null && (user.getRoleType() == DistUserRoleType.OWNER
            || user.getRoleType() == DistUserRoleType.SALESMAN);
    }

    /**
     * 门店合作合同签署后，门店表和门店推荐记录都要同步成已签约。
     */
    private void syncStoreSummary(DistContractSignRecord record) {
        Long storeId = record.getBizId();
        if (storeId == null) {
            throw new ServiceException("门店合同缺少业务 ID");
        }

        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        store.setContractStatus(ContractStatus.SIGNED.getCode());
        store.setContractNo(record.getContractNo());
        store.setContractUrl(record.getContractUrl());
        store.setSignedTime(record.getSignedAt());
        distStoreService.updateById(store);

        // 门店如果是通过推荐链路入驻的，还要把推荐记录里的签约状态一起补齐。
        if (store.getReferralRecordId() != null) {
            DistReferralRecord referralRecord = distReferralRecordService.getById(store.getReferralRecordId());
            if (referralRecord != null) {
                referralRecord.setStoreSigned(1);
                referralRecord.setStoreSignedTime(record.getSignedAt());
                distReferralRecordService.updateById(referralRecord);
            }
        }
    }

    /** 购车综合合同生效后回写订单，付款与部门编排只能读取这一服务端事实。 */
    private void syncCarOrderSummary(DistContractSignRecord record) {
        Long orderId = record.getBizId();
        if (orderId == null) {
            return;
        }
        // 合同回调与取消共用订单行锁，取消成功后回调只能保留合同审计事实，不能重新激活订单。
        CarOrder order = distOrderMapper == null
            ? carOrderService.getById(orderId) : distOrderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw new ServiceException("车辆订单不存在");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            log.warn("购车合同已签署但订单已取消，跳过订单摘要回写，orderId={}, contractId={}",
                orderId, record.getId());
            return;
        }
        if (!canSignPurchaseContract(order)) {
            throw new ServiceException(PaymentType.FREE_CAR.equals(order.getPaymentType())
                ? "免费车订单未绑定有效购车资格，合同不能生效"
                : "购车定金尚未支付，合同不能生效");
        }
        if (order.getContractSignedTime() == null) {
            CarOrderInfo feeInfo = carOrderInfoMapper.selectById(orderId);
            boolean contractQuoteFinal = PurchaseFeeFinalizationService.hasConfirmedContractQuote(feeInfo);
            if (PaymentType.FREE_CAR.equals(order.getPaymentType()) && vehicleReservationService != null) {
                vehicleReservationService.promoteReservedToLocked(orderId, record.getSignedAt());
            }
            order.setContractSignedTime(record.getSignedAt());
            order.setPurchaseStage(order.getPaymentType() == PaymentType.LOAN
                    ? "wait_material" : (contractQuoteFinal ? "wait_final_payment" : "wait_actual_fees"));
            order.setUpdateBy("contract-sign");
            if (!carOrderService.updateById(order)) {
                throw new ServiceException("回写购车合同生效状态失败");
            }
            if (PaymentType.FREE_CAR.equals(order.getPaymentType())) {
                ownerReferralProgramService.consumeForSignedOrder(orderId);
            }
            outboxService.append("car_order", orderId,
                com.ruoyi.server.service.SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION,
                com.ruoyi.server.service.SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION
                    + ":" + orderId + ":" + record.getSignedAt(),
                java.util.Map.of("orderId", orderId, "eventVersion", record.getSignedAt().toString()));
        }
    }

    private int getContractTypeOrder(ContractType contractType) {
        if (contractType == ContractType.CAR_PURCHASE) {
            return 1;
        }
        if (contractType == ContractType.DISTRIBUTOR_AUTHORIZATION) {
            return 2;
        }
        if (contractType == ContractType.MARKETING_MANAGER) {
            return 3;
        }
        if (contractType == ContractType.STORE_COOPERATION) {
            return 4;
        }
        if (contractType == ContractType.AREA_AUTHORIZATION) {
            return 4;
        }
        if (ContractType.isRegionalOperation(contractType)) {
            return 5;
        }
        return 99;
    }

    private String resolveContractTypeText(ContractType contractType) {
        if (contractType == ContractType.CAR_PURCHASE) {
            return "购车合同";
        }
        if (contractType == ContractType.DISTRIBUTOR_AUTHORIZATION) {
            return "分销商授权及转介绍奖励合同";
        }
        if (contractType == ContractType.MARKETING_MANAGER) {
            return "劳务合同";
        }
        if (contractType == ContractType.STORE_COOPERATION) {
            return "城市标准门店合作服务协议";
        }
        if (contractType == ContractType.AREA_AUTHORIZATION) {
            return "区域授权合同";
        }
        if (ContractType.isRegionalOperation(contractType)) {
            return "分公司经营协议";
        }
        return "合同";
    }

    private String resolveContractStatusText(ContractStatus contractStatus) {
        return contractStatus != null ? contractStatus.getName() : "";
    }

    private String resolveActionText(ContractStatus contractStatus) {
        if (contractStatus == ContractStatus.SIGNED) {
            return "查看";
        }
        if (contractStatus == ContractStatus.CANCELLED) {
            return "已取消";
        }
        return "去签署";
    }

    /** App 展示文案由服务端统一给出，前端不依据 providerCode 推断业务路径。 */
    private String providerName(String providerCode) {
        if ("qizong".equals(providerCode)) return "企宗电子签";
        if (LocalSimulationElectronicSignProvider.CODE.equals(providerCode)) return "测试环境模拟签署";
        if (OFFLINE_PROOF_PROVIDER.equals(providerCode)) return "线下签署证明";
        return "未配置电子签渠道";
    }

    private RegionPromotionContractRebuildVO rebuildResult(DistContractSignRecord oldRecord,
                                                            DistContractSignRecord newRecord) {
        return RegionPromotionContractRebuildVO.builder()
            .oldRecordId(oldRecord.getId())
            .newRecordId(newRecord.getId())
            .applicationId(oldRecord.getBizId())
            .contractStatus(newRecord.getContractStatus().getCode())
            .build();
    }

    private String providerFailureReason(ElectronicContractCallbackDTO callback) {
        if (isNotBlank(callback.getFlowCallbackShowStatus())) {
            return "企宗电子签未完成：" + callback.getFlowCallbackShowStatus().trim();
        }
        return switch (providerFlowStatus(callback)) {
            case "reject" -> "用户已拒绝签署，请联系平台处理";
            case "deadline" -> "企宗电子签流程已过期，请联系平台重新发起";
            case "cancel" -> "企宗电子签流程已撤销，请联系平台处理";
            case "invalid" -> "企宗电子签流程已失效，请联系平台处理";
            case "relieved" -> "企宗电子签流程已解除，请联系平台处理";
            default -> "企宗电子签流程未完成，请联系平台处理";
        };
    }

    private String participantTerminalStatus(String providerStatus) {
        return switch (defaultString(providerStatus)) {
            case "reject" -> "rejected";
            case "cancel" -> "cancelled";
            case "deadline" -> "expired";
            case "relieved" -> "cancelled";
            case "invalid", "exception" -> "failed";
            default -> "failed";
        };
    }

    private void markUnsignedParticipantsFailed(Long recordId, String signStatus, String reason) {
        participantMapper.update(null, new LambdaUpdateWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, recordId)
            .ne(DistContractParticipant::getSignStatus, "signed")
            .set(DistContractParticipant::getSignStatus, signStatus)
            .set(DistContractParticipant::getFailureReason, reason)
            .set(DistContractParticipant::getUpdateTime, LocalDateTime.now()));
    }

    private String terminalFailureMessage(DistContractSignRecord record) {
        return switch (defaultString(record.getProviderStatus())) {
            case "reject" -> "合同已拒签，请联系平台处理";
            case "deadline" -> "签署流程已过期，请联系平台重新发起";
            case "invalid" -> "签署流程已失效，请联系平台处理";
            case "relieved" -> "签署流程已解除，请联系平台处理";
            case "admin_rebuild_cancelled" -> "原合同已由后台重建，请返回申请页签署新合同";
            default -> "合同已取消，不能继续签署";
        };
    }

    private ElectronicContractLaunchVO blockedLaunch(DistContractSignRecord record, String message) {
        return blockedLaunch(record, message, null, null);
    }

    /** 历史订单沿用原门禁；新订单必须冻结车主确认的完整签约报价。 */
    private void assertContractQuoteConfirmed(CarOrder order) {
        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        if (info == null) throw new ServiceException("购车订单缺少价格快照");
        if (!Integer.valueOf(2).equals(info.getContractFeeFlowVersion())) return;
        if (!"confirmed".equals(info.getContractFeeStatus())
            || info.getContractFeeConfirmedBy() == null
            || info.getContractCustomerServiceFeeCents() == null || info.getContractGpsFeeCents() == null
            || info.getContractPurchaseTaxCents() == null || info.getContractInsuranceCents() == null
            || info.getContractLicenseFeeCents() == null) {
            throw new ServiceException("请先由购车人确认五项签约报价，再生成或签署合同");
        }
    }

    private ElectronicContractLaunchVO blockedLaunch(DistContractSignRecord record, String message,
                                                       String errorCode, String action) {
        return ElectronicContractLaunchVO.builder()
            .recordId(record.getId()).mode("BLOCKED").providerCode(record.getProviderCode())
            .providerName(providerName(record.getProviderCode())).channelVersion(record.getElectronicSignChannelVersion())
            .remoteStage(remoteStage(record)).message(message).errorCode(errorCode).action(action).actionEnabled(false)
            .providerFlowId(record.getProviderFlowId())
            .contractStatus(getContractStatusCode(record.getContractStatus())).build();
    }

    @Override
    public String createReadOnlyPreviewUrl(Long distUserId, Long recordId) {
        requireCurrentUser(distUserId);
        DistContractSignRecord record = getById(recordId);
        if (record == null) throw new ServiceException("合同记录不存在");
        DistContractParticipant participant = participantMapper.selectOne(
            new LambdaQueryWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, record.getId())
                .eq(DistContractParticipant::getParticipantUserId, distUserId).last("LIMIT 1"));
        if (record.getContractType() == ContractType.CAR_PURCHASE) {
            CarOrder order = carOrderService.getById(record.getBizId());
            if (order == null) throw new ServiceException("关联购车订单不存在");
            boolean orderOwner = Objects.equals(order.getUserId(), distUserId)
                || Objects.equals(order.getCustomerUserId(), distUserId);
            if (!orderOwner && participant == null) throw new ServiceException("无权查看当前购车合同");
        } else if (record.getContractType() == ContractType.MARKETING_MANAGER) {
            // 劳务合同只允许合同业务本人且合同参与方本人预览，不能仅凭 recordId 枚举其他人的合同。
            if (!Objects.equals(record.getBizId(), distUserId) || participant == null) {
                throw new ServiceException("无权查看当前营销主管劳务合同");
            }
        } else {
            throw new ServiceException("当前合同类型暂不支持只读预览");
        }
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            throw new ServiceException("该合同已取消，无法预览");
        }
        // 预览 URL 仅用于本次响应，不缓存、不落库，也不记录 URL，避免短时链接泄露。
        return electronicSignProviderRegistry.require(record.getProviderCode())
            .createReadOnlyPreviewUrl(record, participant);
    }

    private String remoteStage(DistContractSignRecord record) {
        if (record == null) return "unknown";
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return "ready".equals(record.getArchiveStatus()) ? "archived" : "signed";
        }
        if (record.getContractStatus() == ContractStatus.CANCELLED) return "cancelled";
        String status = defaultString(record.getProviderStatus());
        if ("document_creating".equals(status)) return "document_creating";
        if ("document_failed".equals(status)) return "document_failed";
        if (PROVIDER_STATUS_MANUAL_RECONCILIATION.equals(status)) return "manual_reconciliation_required";
        if ("creating".equals(status)) return "creating";
        if (List.of("init", "part", "willexpire", "all", "reject", "cancel",
                "deadline", "relieved", "exception").contains(status)) {
            return status;
        }
        return "waiting_signature";
    }

    private boolean resolveActionEnabled(ContractStatus contractStatus) {
        return contractStatus != ContractStatus.CANCELLED;
    }

    private String getContractTypeCode(ContractType contractType) {
        return contractType != null ? contractType.getValue() : "";
    }

    private String getContractStatusCode(ContractStatus contractStatus) {
        return contractStatus != null ? contractStatus.getCode() : "";
    }

    private String formatDateTime(LocalDateTime value) {
        return value != null ? value.format(DATE_TIME_FORMATTER) : "";
    }

    private String sha256(String value) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new ServiceException("无法生成企宗回调关联摘要");
        }
    }

    private String defaultDisplay(String value) {
        return isNotBlank(value) ? value : "--";
    }
}
