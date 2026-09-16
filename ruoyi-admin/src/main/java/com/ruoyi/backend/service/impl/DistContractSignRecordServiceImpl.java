package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistRegionQualification;
import com.ruoyi.backend.entity.domain.DistRegionPromotionApplication;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.backend.entity.dto.ElectronicContractParticipantCallbackDTO;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.config.ContractSignProperties;
import com.ruoyi.backend.enums.ContractBizType;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.mapper.DistContractParticipantMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistRegionPromotionApplicationMapper;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.DistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.ElectronicSignFlowCreationException;
import com.ruoyi.backend.service.ElectronicSignProvider;
import com.ruoyi.backend.service.ElectronicSignProviderRegistry;
import com.ruoyi.backend.service.MarketingManagerApplicationAuditService;
import com.ruoyi.backend.service.StoreEmploymentService;
import com.ruoyi.backend.service.RegionQualificationService;
import com.ruoyi.backend.service.AgentActivationService;
import com.ruoyi.backend.service.MarketingManagerOnboardingService;
import com.ruoyi.backend.service.OwnerReferralProgramService;
import com.ruoyi.backend.service.RegionPromotionService;
import com.ruoyi.backend.service.VehicleReservationService;
import com.ruoyi.backend.service.ContractFlowConfigResolver;
import com.ruoyi.backend.service.TencentEssTemplateMappingService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.Instant;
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
    private static final String CAR_PURCHASE_CONTRACT_TITLE = "购车及经销综合协议";
    private static final String MARKETING_MANAGER_CONTRACT_TITLE = "营销主管劳务合作协议";
    private static final String MARKETING_MANAGER_TEMPLATE_VERSION = "marketing-manager-labor-v1";
    private static final String OFFLINE_PROOF_PROVIDER = "offline_proof";
    private static final String OFFLINE_PROOF_CONFIRM_SOURCE = "admin_review";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final IDistUserService distUserService;
    private final DistUserRoleService distUserRoleService;
    private final IDistStoreService distStoreService;
    private final DistReferralRecordService distReferralRecordService;
    private final ICarOrderService carOrderService;
    private final BusinessOutboxService outboxService;
    private final DistContractParticipantMapper participantMapper;
    private final ElectronicSignProviderRegistry electronicSignProviderRegistry;
    private final StoreEmploymentService storeEmploymentService;
    private final RegionQualificationService regionQualificationService;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private DistOrderMapper distOrderMapper;
    private final ObjectMapper objectMapper;
    private final TencentEssProperties tencentEssProperties;
    private final ContractSignProperties contractSignProperties;
    private final MarketingManagerApplicationAuditService marketingManagerApplicationAuditService;
    private final DistCompanyMapper distCompanyMapper;
    private final ContractFlowConfigResolver contractFlowConfigResolver;
    /** 生产环境由 Spring 注入；可选 setter 保留既有手工构造单测的兼容性。 */
    private TencentEssTemplateMappingService tencentEssTemplateMappingService;
    private final AgentActivationService agentActivationService;
    /** 可选 setter 注入，保持既有合同服务单测的构造器兼容。生产环境必须注入。 */
    private DistRegionPromotionApplicationMapper regionPromotionApplicationMapper;
    private RegionPromotionService regionPromotionService;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;
    private final OwnerReferralProgramService ownerReferralProgramService;
    private VehicleReservationService vehicleReservationService;

    @org.springframework.beans.factory.annotation.Autowired
    void setDistOrderMapper(DistOrderMapper distOrderMapper) {
        this.distOrderMapper = distOrderMapper;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setTencentEssTemplateMappingService(TencentEssTemplateMappingService mappingService) {
        this.tencentEssTemplateMappingService = mappingService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setVehicleReservationService(VehicleReservationService vehicleReservationService) {
        this.vehicleReservationService = vehicleReservationService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setRegionPromotionLifecycle(DistRegionPromotionApplicationMapper applicationMapper,
                                     RegionPromotionService promotionService) {
        this.regionPromotionApplicationMapper = applicationMapper;
        this.regionPromotionService = promotionService;
    }

    /**
     * 签约中心首页按合同类型和签约状态排序，聚合出待签数量、已签数量和合同卡片列表。
     */
    @Override
    public AppContractSignCenterVO getSignCenter(Long distUserId) {
        DistUser user = requireCurrentUser(distUserId);
        List<DistContractSignRecord> records = listUserRecords(user.getId());
        records.sort(buildRecordComparator());

        int pendingCount = 0;
        int signedCount = 0;
        List<AppContractSignCenterVO.ContractCardVO> contractList = new ArrayList<>();
        for (DistContractSignRecord record : records) {
            if (record.getContractStatus() == ContractStatus.PENDING_SIGN) {
                pendingCount++;
            }
            if (record.getContractStatus() == ContractStatus.SIGNED) {
                signedCount++;
            }
            contractList.add(toCardVo(record));
        }

        return AppContractSignCenterVO.builder()
                .pendingCount(pendingCount)
                .signedCount(signedCount)
                .contractList(contractList)
                .build();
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

    /** 旧客户端手工确认入口已停用，所有新流程必须经过模拟签约或腾讯回调。 */
    @Override
    public AppContractDetailVO confirmSigned(Long distUserId, Long recordId) {
        requireAccessibleRecord(distUserId, recordId);
        throw new ServiceException("App 手工确认签署已停用，只有通过校验的电子签回调才能使合同生效");
    }

    @Override
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
    public AppContractDetailVO preparePurchaseContract(Long distUserId, Long orderId) {
        DistUser owner = requireCurrentUser(distUserId);
        CarOrder order = carOrderService.getById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        if (!Objects.equals(resolveOrderOwnerUserId(order), distUserId)) {
            throw new ServiceException("只能由该订单的购车人本人生成购车合同");
        }
        if (!canSignPurchaseContract(order)) {
            throw new ServiceException("请先支付购车定金，再生成购车合同");
        }
        if (PaymentType.FREE_CAR.equals(order.getPaymentType()) && vehicleReservationService != null) {
            vehicleReservationService.reserveForOrder(orderId, true);
        }
        DistContractSignRecord existing = getOne(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                .eq(DistContractSignRecord::getBizId, orderId)
                .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                .last("LIMIT 1"), false);
        if (existing != null) {
            backfillPendingPurchaseCompanySnapshot(existing, order);
            syncLegacyPurchaseContractPartyA(existing, order);
            ensureParticipants(existing);
            return toDetailVo(existing);
        }

        DistContractSignRecord record = new DistContractSignRecord();
        record.setContractNo("CP" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        record.setContractType(ContractType.CAR_PURCHASE);
        record.setContractTitle(CAR_PURCHASE_CONTRACT_TITLE);
        record.setContractStatus(ContractStatus.PENDING_SIGN);
        record.setUserId(distUserId);
        record.setBizType(ContractBizType.CAR_ORDER);
        record.setBizId(orderId);
        record.setTemplateVersion("pending-template-upload");
        record.setContentSnapshot(buildPurchaseContractSnapshot(order, owner));
        // 购车合同的甲方是下单时选择的提车分公司，而非电子签平台的默认企业主体。
        record.setPartyAName(resolvePurchaseContractPartyAName(order));
        record.setPartyBName(isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        record.setSignerName(record.getPartyBName());
        record.setSignerPhone(owner.getPhone());
        record.setSignerIdCardNo(owner.getIdCardNo());
        // 渠道须在确定合同主体后解析；不能在此处读取部署级默认 Provider。
        record.setProviderStatus("not_started");
        record.setArchiveStatus("waiting_signature");
        record.setSignChannel("app_h5");
        record.setCreateBy("owner:" + distUserId);
        applyPurchaseCompanySnapshot(record, order);
        if (!save(record)) throw new ServiceException("生成购车合同失败");
        List<DistContractParticipant> participants = ensureParticipants(record);
        initializeTencentFlowForNewRecord(record, participants);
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
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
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
            refreshPendingMarketingManagerSnapshot(existing, user, store, selectedCompany,
                completedOrders, target);
            ensureParticipants(existing);
            marketingManagerApplicationAuditService.recordContractCreated(existing);
            return toDetailVo(existing);
        }
        DistContractSignRecord record = baseContract(user, ContractType.MARKETING_MANAGER,
                ContractBizType.DIST_USER_ROLE, distUserId, MARKETING_MANAGER_CONTRACT_TITLE);
        applyCompanySnapshot(record, selectedCompany);
        // 甲方名称必须保留腾讯企业主体名称；门店展示名称写入业务快照，不能覆盖法律主体快照。
        if (!"tencent_ess".equals(record.getProviderCode())) {
            record.setTemplateVersion(MARKETING_MANAGER_TEMPLATE_VERSION);
        }
        record.setContentSnapshot(buildMarketingManagerStoreSnapshot(
            user, store, selectedCompany, completedOrders, target));
        if (!save(record)) throw new ServiceException("生成营销主管劳务合作协议失败");
        marketingManagerOnboardingService.markContractPending(distUserId);
        List<DistContractParticipant> participants = ensureParticipants(record);
        initializeTencentFlowForNewRecord(record, participants);
        marketingManagerApplicationAuditService.recordContractCreated(record);
        return toDetailVo(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
    public AppContractDetailVO prepareRegionOperationContract(Long distUserId) {
        DistUser agent = requireCurrentUser(distUserId);
        boolean provinceAgent = agent.getRoleType() == com.ruoyi.backend.enums.DistUserRoleType.PROVINCE_AGENT;
        boolean cityAgent = agent.getRoleType() == com.ruoyi.backend.enums.DistUserRoleType.CITY_AGENT;
        boolean districtAgent = agent.getRoleType() == com.ruoyi.backend.enums.DistUserRoleType.DISTRICT_AGENT;
        if (!provinceAgent && !cityAgent && !districtAgent) {
            throw new ServiceException("只有省、市或区县代理账号可以生成分公司经营协议");
        }
        agentActivationService.ensurePreparing(distUserId);
        ContractType contractType = provinceAgent ? ContractType.PROVINCE_OPERATION
            : cityAgent ? ContractType.CITY_OPERATION : ContractType.DISTRICT_OPERATION;
        DistContractSignRecord existing = findActiveContract(contractType, distUserId);
        if (existing == null) {
            // 已生成的历史通用经营协议继续沿用原冻结快照，不迁移或重建第三方流程。
            existing = findActiveContract(ContractType.REGION_OPERATION, distUserId);
        }
        if (existing != null) {
            agentActivationService.bindContract(distUserId, existing);
            ensureParticipants(existing);
            return toDetailVo(existing);
        }
        String levelName = provinceAgent ? "省级" : cityAgent ? "市级" : "区县级";
        DistContractSignRecord record = baseContract(agent, contractType,
                ContractBizType.DIST_USER_ROLE, distUserId, levelName + "分公司经营协议");
        DistCompany agentCompany = distCompanyMapper.selectById(agent.getCompanyId());
        applyRegionOperationSnapshot(record, agentCompany);
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("agentUserId", distUserId);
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
        List<DistContractParticipant> participants = ensureParticipants(record);
        initializeTencentFlowForNewRecord(record, participants);
        return toDetailVo(record);
    }

    /**
     * 区域资格申请的协议由原申请门店签署，而非待开通的代理账号登录后签署。
     * 合同业务主键固定为申请 ID，区县、市级、省级只替换主体和模板快照即可复用同一闭环。
     */
    @Override
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
    public AppContractDetailVO prepareRegionPromotionContract(Long storeUserId, Long applicationId) {
        DistUser applicant = requireCurrentUser(storeUserId);
        DistRegionPromotionApplication application = requireRegionPromotionApplicationForStore(applicationId, storeUserId, true);
        if (!RegionPromotionService.APPROVED.equals(application.getStatus())) {
            throw new ServiceException("资格申请尚未审核通过，暂不能签署经营协议");
        }
        if (application.getAgentUserId() == null || application.getTargetCompanyId() == null) {
            throw new ServiceException("资格申请尚未绑定代理账号或分公司主体");
        }
        if (application.getContractRecordId() != null) {
            DistContractSignRecord existing = getById(application.getContractRecordId());
            // 旧版本曾允许区域代理合同回退到本地模拟。新的流程固定走腾讯电子签，
            // 未签的模拟合同在用户下次发起时作废并重新冻结腾讯渠道和模板快照。
            if (existing != null && existing.getContractStatus() == ContractStatus.PENDING_SIGN
                && LocalSimulationElectronicSignProvider.CODE.equals(existing.getProviderCode())) {
                existing.setContractStatus(ContractStatus.CANCELLED);
                existing.setProviderStatus("superseded_by_tencent_ess");
                existing.setUpdateBy("region-promotion-tencent-migration");
                if (!updateById(existing)) throw new ServiceException("作废旧模拟经营协议失败");
                application.setContractRecordId(null);
                application.setContractStatus(ContractStatus.CANCELLED.getCode());
                application.setQualificationStatus(RegionPromotionService.APPROVED_PENDING_SIGN);
                application.setContractFailureReason("已切换腾讯电子签，请重新发起经营协议");
                application.setUpdateBy("region-promotion-tencent-migration");
                regionPromotionApplicationMapper.updateById(application);
                existing = null;
            }
            if (existing != null && existing.getContractStatus() != ContractStatus.CANCELLED) {
                ensureParticipants(existing);
                return toDetailVo(existing);
            }
        }
        DistCompany company = distCompanyMapper.selectById(application.getTargetCompanyId());
        if (company == null) throw new ServiceException("申请绑定的分公司主体不存在");
        String levelName = switch (application.getTargetLevel()) {
            case "province" -> "省级";
            case "city" -> "市级";
            default -> "区县级";
        };
        DistContractSignRecord record = baseContract(applicant, regionPromotionContractType(application.getTargetLevel()),
            ContractBizType.REGION_PROMOTION_APPLICATION, application.getId(), levelName + "分公司经营协议");
        applyRegionOperationSnapshot(record, company);
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("regionPromotionApplicationId", application.getId());
        snapshot.put("agentUserId", application.getAgentUserId());
        snapshot.put("companyId", company.getId());
        snapshot.put("companyName", company.getCompanyName());
        snapshot.put("organizationLevel", application.getTargetLevel());
        snapshot.put("provinceName", defaultString(application.getProvinceName()));
        snapshot.put("cityName", defaultString(application.getCityName()));
        snapshot.put("districtName", defaultString(application.getDistrictName()));
        snapshot.put("upgrade", application.getUpgradeFromAgentUserId() != null);
        record.setContentSnapshot(writeSnapshot(snapshot));
        if (!save(record)) throw new ServiceException("生成区域经营协议失败");
        application.setContractRecordId(record.getId());
        application.setContractStatus(ContractStatus.PENDING_SIGN.getCode());
        application.setQualificationStatus(RegionPromotionService.APPROVED_PENDING_SIGN);
        application.setContractFailureReason(null);
        application.setUpdateBy("store-region-promotion-contract");
        regionPromotionApplicationMapper.updateById(application);
        List<DistContractParticipant> participants = ensureParticipants(record);
        initializeTencentFlowForNewRecord(record, participants);
        return toDetailVo(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
    public ElectronicContractLaunchVO startRegionPromotionSigning(Long storeUserId, Long applicationId) {
        DistRegionPromotionApplication application = requireRegionPromotionApplicationForStore(applicationId, storeUserId, false);
        if (application.getContractRecordId() == null) throw new ServiceException("请先生成经营协议");
        ElectronicContractLaunchVO result = startSigning(storeUserId, application.getContractRecordId());
        if (Boolean.TRUE.equals(result.getActionEnabled()) || "SIMULATION".equals(result.getMode())
            || "TENCENT_H5".equals(result.getMode())) {
            regionPromotionService.markContractSigning(applicationId, application.getContractRecordId());
        }
        return result;
    }

    @Override
    public ElectronicContractLaunchVO getRegionPromotionSigningSession(Long storeUserId, Long applicationId) {
        DistRegionPromotionApplication application = requireRegionPromotionApplicationForStore(applicationId, storeUserId, false);
        if (application.getContractRecordId() == null) throw new ServiceException("暂未生成经营协议");
        return getSigningSession(storeUserId, application.getContractRecordId());
    }

    /**
     * 区域代理申请必须按目标级别选择合同类型，进而命中对应的腾讯模板流程。
     * 历史 REGION_OPERATION 只用于兼容已生成协议，不能再作为新申请的默认类型。
     */
    private ContractType regionPromotionContractType(String targetLevel) {
        return switch (targetLevel) {
            case "province" -> ContractType.PROVINCE_OPERATION;
            case "city" -> ContractType.CITY_OPERATION;
            case "district" -> ContractType.DISTRICT_OPERATION;
            default -> throw new ServiceException("区域代理申请缺少有效的目标级别，无法选择经营协议模板");
        };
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
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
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
            backfillPendingUserCompanySnapshot(existing, user);
            ensureParticipants(existing);
            return toDetailVo(existing);
        }
        DistContractSignRecord record = baseContract(user, ContractType.STORE_COOPERATION,
                ContractBizType.DIST_STORE, storeId, "门店合作协议");
        record.setPartyBName(store.getStoreName());
        record.setContentSnapshot(writeSnapshot(java.util.Map.of(
                "storeId", storeId, "storeName", store.getStoreName(),
                "location", defaultString(store.getLocation()),
                "referrerUserId", store.getReferrerUserId() == null ? 0L : store.getReferrerUserId())));
        if (!save(record)) throw new ServiceException("生成门店合作合同失败");
        store.setContractStatus(ContractStatus.PENDING_SIGN.getCode());
        distStoreService.updateById(store);
        List<DistContractParticipant> participants = ensureParticipants(record);
        initializeTencentFlowForNewRecord(record, participants);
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
                ContractBizType.DIST_STORE, storeId, "门店合作协议");
            record.setPartyBName(store.getStoreName());
            record.setContentSnapshot(writeSnapshot(java.util.Map.of(
                "storeId", storeId, "storeName", store.getStoreName(),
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
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
    public AppContractDetailVO prepareAreaAuthorizationContract(Long distUserId) {
        DistUser agent = requireCurrentUser(distUserId);
        if (agent.getRoleType() != com.ruoyi.backend.enums.DistUserRoleType.PROVINCE_AGENT) {
            throw new ServiceException("只有已达标的省级代理可生成区域授权合同");
        }
        DistRegionQualification qualification =
                regionQualificationService.requireQualifiedProvince(distUserId);
        DistContractSignRecord existing = findActiveContract(
                ContractType.AREA_AUTHORIZATION, qualification.getId());
        if (existing != null) {
            backfillPendingUserCompanySnapshot(existing, agent);
            ensureParticipants(existing);
            return toDetailVo(existing);
        }
        DistContractSignRecord record = baseContract(agent, ContractType.AREA_AUTHORIZATION,
                ContractBizType.DIST_USER_ROLE, qualification.getId(), "省级区域授权协议");
        record.setContentSnapshot(writeSnapshot(java.util.Map.of(
                "qualificationId", qualification.getId(),
                "agentUserId", distUserId,
                "provinceName", qualification.getProvinceName(),
                "effectiveStoreCount", qualification.getEffectiveStoreCount(),
                "thresholdStoreCount", qualification.getThresholdStoreCount(),
                "noAutomaticDowngrade", Boolean.TRUE)));
        if (!save(record)) {
            throw new ServiceException("生成区域授权合同失败");
        }
        regionQualificationService.markPendingContract(qualification.getId());
        List<DistContractParticipant> participants = ensureParticipants(record);
        initializeTencentFlowForNewRecord(record, participants);
        return toDetailVo(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class,
        noRollbackFor = ElectronicSignFlowCreationException.class)
    public ElectronicContractLaunchVO startSigning(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            throw new ServiceException("合同已取消，不能继续签署");
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return ElectronicContractLaunchVO.builder()
                    .recordId(record.getId()).mode("COMPLETED").providerCode(record.getProviderCode())
                    .providerName(providerName(record.getProviderCode())).channelVersion(record.getElectronicSignChannelVersion())
                    .remoteStage(remoteStage(record)).message("合同已签署，归档状态以后台处理结果为准").actionEnabled(false)
                    .providerFlowId(record.getProviderFlowId())
                    .contractStatus(record.getContractStatus().getCode()).build();
        }
        boolean simulatedRegionOperation = isRegionOperationSimulation(record);
        if (record.getContractType() == ContractType.CAR_PURCHASE) {
            CarOrder order = carOrderService.getById(record.getBizId());
            if (order == null || !canSignPurchaseContract(order)) {
                throw new ServiceException("购车定金支付成功后才能签署合同");
            }
            backfillPendingPurchaseCompanySnapshot(record, order);
        } else if (!simulatedRegionOperation && record.getContractType() != ContractType.MARKETING_MANAGER) {
            backfillPendingUserCompanySnapshot(record, distUserService.getById(record.getUserId()));
        }
        /*
         * 模拟经营协议允许腾讯字段为空，必须保留创建时冻结的“集团甲方 + 代理分公司乙方”快照；
         * 否则通用补齐逻辑会因 RecipientId 为空而把甲方错误覆盖为代理公司。
         * TODO(切换真实腾讯电子签): 不要删除正式分支的快照补齐和 assertTencentSigningReady 校验；
         * 上线前应让新合同重新冻结腾讯已校验的双方企业、印章、模板及 RecipientId。
         */
        assertMarketingManagerStillQualified(record);
        List<DistContractParticipant> participants = ensureParticipants(record);
        // 模拟签署和真实电子签必须使用同一参与人校验，避免开发开关成为越权签署入口。
        DistContractParticipant current = participants.stream()
                .filter(item -> Objects.equals(item.getParticipantUserId(), distUserId))
                .findFirst()
                .orElseThrow(() -> new ServiceException("当前用户不是该合同的授权经办人"));
        // 模拟开关是测试环境的全局开关：购车合同和代理经营协议都应复用本地签署闭环。
        // 代理经营协议仅额外需要跳过通用公司快照回填，避免覆盖其创建时冻结的甲乙方信息。
        if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            if (!isSimulationPermitted()) {
                throw new ServiceException("该合同已冻结为本地模拟签署，请在受保护的模拟环境完成或取消合同");
            }
            return simulateSigning(record, participants);
        }
        assertTencentSigningReady(record);
        if (!isNotBlank(record.getProviderFlowId())) {
            record = ensureProviderFlow(record, participants);
        }
        if ("flow_creation_failed".equals(record.getProviderStatus())) {
            throw new ServiceException("腾讯电子签流程已创建但未完成制文或启动，请联系管理员核查，系统不会重复发起");
        }
        if ("document_creating".equals(record.getProviderStatus())) {
            // 文档仍在腾讯侧合成，不能提前生成 H5 链接或调用 StartFlow。
            return ElectronicContractLaunchVO.builder().recordId(record.getId()).mode("PREPARING").providerCode(record.getProviderCode())
                .providerName(providerName(record.getProviderCode())).channelVersion(record.getElectronicSignChannelVersion())
                .remoteStage(remoteStage(record)).message("合同文档正在腾讯电子签合成，请稍后刷新").actionEnabled(false)
                .providerFlowId(record.getProviderFlowId()).contractStatus(record.getContractStatus().getCode()).build();
        }
        if ("document_failed".equals(record.getProviderStatus())) {
            throw new ServiceException("腾讯电子签合同文档合成失败，请由管理员核查后重新发起");
        }
        if (ContractType.isRegionalOperation(record.getContractType())
            && record.getBizType() != ContractBizType.REGION_PROMOTION_APPLICATION) {
            agentActivationService.markSigning(distUserId, record.getId());
        }
        String signUrl = electronicSignProviderRegistry.require(record.getProviderCode()).createSignUrl(record, current);
        return ElectronicContractLaunchVO.builder()
                .recordId(record.getId())
                .mode("TENCENT_H5")
                .providerCode(record.getProviderCode())
                .providerName(providerName(record.getProviderCode()))
                .channelVersion(record.getElectronicSignChannelVersion())
                .remoteStage(remoteStage(record))
                .message("请在腾讯电子签页面完成身份核验与签署")
                .actionEnabled(true)
                .providerFlowId(record.getProviderFlowId())
                .signUrl(signUrl)
                .expireAt(LocalDateTime.now().plusMinutes(30))
                .contractStatus(record.getContractStatus().getCode())
                .build();
    }

    @Override
    public ElectronicContractLaunchVO getSigningSession(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        String mode;
        boolean enabled = false;
        String message;
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            mode = "COMPLETED";
            message = "合同已签署，归档状态以后台处理结果为准";
        } else if (record.getContractStatus() == ContractStatus.CANCELLED) {
            mode = "BLOCKED";
            message = "合同已取消，不能继续签署";
        } else if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
            mode = "SIMULATION";
            enabled = isSimulationPermitted();
            message = enabled ? "当前合同使用测试环境模拟签署" : "该合同冻结为模拟签署，但当前环境不允许模拟";
        } else if ("flow_creation_failed".equals(record.getProviderStatus())) {
            mode = "BLOCKED";
            message = "腾讯电子签合同已创建但未完成制文或启动，请联系管理员核查";
        } else if ("document_creating".equals(record.getProviderStatus())) {
            mode = "PREPARING";
            message = "合同文档正在腾讯电子签合成，请稍后刷新";
        } else if ("document_failed".equals(record.getProviderStatus())) {
            mode = "BLOCKED";
            message = "腾讯电子签合同文档合成失败，请联系管理员处理";
        } else if ("tencent_ess".equals(record.getProviderCode())) {
            mode = "TENCENT_H5";
            enabled = true;
            message = "可进入腾讯电子签完成签署";
        } else {
            mode = "BLOCKED";
            message = "当前合同不可签，请重新生成合同或联系管理员";
        }
        return ElectronicContractLaunchVO.builder().recordId(record.getId()).mode(mode)
            .providerCode(record.getProviderCode()).providerName(providerName(record.getProviderCode()))
            .channelVersion(record.getElectronicSignChannelVersion()).remoteStage(remoteStage(record))
            .message(message).actionEnabled(enabled).contractStatus(getContractStatusCode(record.getContractStatus())).build();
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
            providerFlowId = provider.createAndStartFlow(record, participants);
        } catch (ElectronicSignFlowCreationException exception) {
            String failedFlowId = exception.getProviderFlowId();
            String failureReason = defaultString(exception.getMessage(), "腾讯电子签流程创建失败");
            if (failureReason.length() > 500) {
                failureReason = failureReason.substring(0, 500);
            }
            String failureStatus = isNotBlank(failedFlowId) ? "flow_creation_failed" : "create_failed";
            baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderStatus, "creating")
                .set(isNotBlank(failedFlowId), DistContractSignRecord::getProviderFlowId, failedFlowId)
                .set(DistContractSignRecord::getProviderStatus, failureStatus)
                .set(DistContractSignRecord::getProviderFailureReason, failureReason)
                .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
            record.setProviderFlowId(failedFlowId);
            record.setProviderStatus(failureStatus);
            record.setProviderFailureReason(failureReason);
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
                .set(DistContractSignRecord::getProviderStatus,
                    defaultString(record.getProviderStatus(), "signing"))
                .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
                .set(DistContractSignRecord::getProviderCode, providerCode));
        if (saved != 1) {
            throw new ServiceException("保存电子签流程失败，请使用原业务幂等键重试同步");
        }
        record.setProviderFlowId(providerFlowId);
        record.setProviderStatus(defaultString(record.getProviderStatus(), "signing"));
        record.setProviderStatusChangedAt(LocalDateTime.now());
        return record;
    }

    /**
     * 统一映射创建的新合同在业务记录落库后立即创建并启动腾讯流程。历史合同没有映射来源
     * 快照，仍按原入口继续处理，避免归档配置下线后改变已发起、待签或待回调合同。
     */
    private void initializeTencentFlowForNewRecord(DistContractSignRecord record,
                                                    List<DistContractParticipant> participants) {
        if (record == null || !"tencent_ess".equals(record.getProviderCode())
            || !defaultString(record.getElectronicSignChannelSnapshot()).contains("contract_template_mapping")) {
            return;
        }
        assertTencentSigningReady(record);
        if (!isNotBlank(record.getProviderFlowId())) {
            ensureProviderFlow(record, participants);
        }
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
         * 本地模拟签署与腾讯回调保持同一口径：当前事务只落签署事实并写入归档命令。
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
    @Transactional(rollbackFor = Exception.class)
    public void applyProviderCallback(ElectronicContractCallbackDTO callback) {
        if (!isSupportedCallbackEvent(callback)) {
            log.warn("忽略未支持的腾讯电子签回调消息类型，msgId={}, eventType={}",
                callback.getMessageId(), callback.getEventType());
            return;
        }
        if (!isNotBlank(callback.getFlowId()) && !isNotBlank(callback.getDocumentId())) {
            throw new ServiceException("腾讯电子签回调缺少流程或文档编号");
        }
        LambdaQueryWrapper<DistContractSignRecord> callbackRecordQuery = new LambdaQueryWrapper<>();
        if (isNotBlank(callback.getFlowId()) && isNotBlank(callback.getDocumentId())) {
            callbackRecordQuery.and(wrapper -> wrapper.eq(DistContractSignRecord::getProviderFlowId, callback.getFlowId())
                .or().eq(DistContractSignRecord::getProviderDocumentId, callback.getDocumentId()));
        } else if (isNotBlank(callback.getDocumentId())) {
            callbackRecordQuery.eq(DistContractSignRecord::getProviderDocumentId, callback.getDocumentId());
        } else {
            callbackRecordQuery.eq(DistContractSignRecord::getProviderFlowId, callback.getFlowId());
        }
        DistContractSignRecord record = getOne(callbackRecordQuery.last("LIMIT 1"), false);
        if (record == null) throw new ServiceException("电子签流程尚未登记");
        if (!"tencent_ess".equals(record.getProviderCode())) {
            throw new ServiceException("腾讯电子签回调与合同冻结 Provider 不匹配");
        }
        if (isDocumentFillCallback(callback)) {
            handleDocumentFillCallback(record, callback);
            return;
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) return;
        // 本地补偿已撤销的合同，不能因为供应商延迟回调而重新生效。
        if (record.getContractStatus() == ContractStatus.CANCELLED) return;
        if (record.getContractType() == ContractType.MARKETING_MANAGER
                && !hasCurrentMarketingManagerQualification(record)) {
            // 签约供应商的流程可能已经完成，但三位不同车主资格在此期间因退款失效了。
            // 仅取消本地待签记录，保留供应商回调审计；不能将其落成正式员工关系。
            cancelPendingMarketingManagerContract(record.getUserId());
            return;
        }
        record.setProviderStatus(providerFlowStatus(callback));
        if (!isProviderFlowCompleted(callback)) {
            updateParticipantProgress(record, callback);
            if (isProviderFlowTerminalFailure(callback)) {
                baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                    .eq(DistContractSignRecord::getId, record.getId())
                    .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                    .set(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
                    .set(DistContractSignRecord::getProviderStatus, record.getProviderStatus())
                    .set(DistContractSignRecord::getProviderFailureReason, providerFailureReason(callback))
                    .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                    .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now())
                    .set(DistContractSignRecord::getArchiveStatus, "not_required"));
                return;
            }
            /*
             * 非完成回调只能刷新供应商过程状态，禁止整行回写旧快照。
             * 如果签署完成或业务补偿取消与本回调并发，pending_sign 条件会使迟到回调自然失效。
             */
            baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                    .eq(DistContractSignRecord::getId, record.getId())
                    .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                    .set(DistContractSignRecord::getProviderStatus, record.getProviderStatus())
                    .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                    .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
            return;
        }

        LocalDateTime signedAt = callback.getOccurredAt() == null
                ? LocalDateTime.now()
                : LocalDateTime.ofInstant(Instant.ofEpochSecond(callback.getOccurredAt()),
                java.time.ZoneId.systemDefault());
        // 回调只固化供应商完成事实，不在腾讯回调线程内请求归档文件 URL。
        // 归档消费者会在 CONTRACT_ARCHIVE_REQUESTED 阶段主动查询 URL 并下载，避免超过腾讯 5 秒响应窗口。
        String archiveUrl = callback.getSignedFileUrl();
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
                .set(DistContractSignRecord::getConfirmSource, "tencent_ess_callback")
                .set(DistContractSignRecord::getSignChannel, "app_h5")
                .set(DistContractSignRecord::getProviderStatus, "completed")
                .set(DistContractSignRecord::getProviderFailureReason, null)
                .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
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
        record.setConfirmSource("tencent_ess_callback");
        record.setSignChannel("app_h5");
        record.setProviderStatus("completed");
        record.setProviderCallbackMessageId(callback.getMessageId());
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
                && record.getContractType() == ContractType.MARKETING_MANAGER
                && record.getContractStatus() == ContractStatus.PENDING_SIGN
                && !isNotBlank(record.getProviderFlowId())
                && existing.stream().noneMatch(item -> "organization".equals(item.getParticipantType()))) {
            // 旧实现把门店负责人和主管都建成个人参与方，尚未发起第三方流程时可安全重建。
            participantMapper.delete(new LambdaQueryWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId()));
            existing = List.of();
        }
        if (existing != null && !existing.isEmpty()) {
            syncPendingParticipantRecipientIds(record, existing);
            return existing;
        }

        if (record.getFlowConfigId() != null) {
            List<DistContractParticipant> configured = createConfiguredParticipants(record);
            if (!configured.isEmpty()) {
                return configured;
            }
        }

        List<DistContractParticipant> created = new ArrayList<>();
        if (ContractType.isRegionalOperation(record.getContractType())) {
            if (isRegionPromotionApplication(record)) {
                // 区域资格申请的乙方是当前申请人。待开通分公司仅作为业务归属主体，
                // 不应被构造成企业签署方，也不能把个人 RecipientId 当作企业角色发送给腾讯。
                created.add(insertOrganizationParticipant(record, record.getPartyACompanyId(),
                        "party_a_company", null, record.getPartyAName(), record.getOrganizationRecipientId(), 1));
                DistUser applicant = distUserService.getById(record.getUserId());
                created.add(insertPersonParticipant(record, "region_partner", applicant, 2));
                return created;
            }
            // 腾讯 Provider 对两个企业参与方均使用 ApproverType=3 静默签章；个人参与方仍走个人签署。
            created.add(insertOrganizationParticipant(record, record.getPartyACompanyId(),
                    "party_a_company", null, record.getPartyAName(), record.getOrganizationRecipientId(), 1));
            created.add(insertOrganizationParticipant(record, record.getPartyBCompanyId(),
                    "party_b_company", record.getUserId(), record.getPartyBName(), record.getPersonRecipientId(), 2));
            return created;
        }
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
     * 后台只能控制 RecipientId、角色、签署类型和顺序，避免通过配置伪造签署人身份。
     */
    private List<DistContractParticipant> createConfiguredParticipants(DistContractSignRecord record) {
        List<com.ruoyi.backend.entity.domain.DistContractFlowParticipant> rules =
            contractFlowConfigResolver.participants(record.getFlowConfigId());
        if (rules.isEmpty()) return List.of();
        List<DistContractParticipant> result = new ArrayList<>();
        for (com.ruoyi.backend.entity.domain.DistContractFlowParticipant rule : rules) {
            String role = rule.getParticipantRole();
            if ("organization".equals(rule.getParticipantType())) {
                Long companyId = "party_b_company".equals(role) ? record.getPartyBCompanyId() : record.getCompanyId();
                String name = "party_b_company".equals(role) ? record.getPartyBName() : record.getPartyAName();
                result.add(insertOrganizationParticipant(record, companyId, role,
                    "party_b_company".equals(role) ? record.getUserId() : null,
                    name, rule.getRecipientId(), rule.getSignOrder() == null ? 1 : rule.getSignOrder()));
            } else if ("person".equals(rule.getParticipantType())) {
                DistUser user = distUserService.getById(record.getUserId());
                result.add(insertPersonParticipant(record, role, user,
                    rule.getSignOrder() == null ? 1 : rule.getSignOrder(), rule.getRecipientId()));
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
        company.setProviderParticipantId(record.getOrganizationRecipientId());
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
                                                                  String recipientId,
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
        participant.setProviderParticipantId(recipientId);
        participant.setSignOrder(signOrder);
        participant.setSignStatus("pending");
        participant.setCreateTime(LocalDateTime.now());
        participantMapper.insert(participant);
        return participant;
    }

    /** 联系方式和证件号在发起合同流前冻结，后续个人资料修改不应改变已发起签署人。 */
    private DistContractParticipant insertPersonParticipant(DistContractSignRecord record, String role,
                                                            DistUser user, int signOrder) {
        return insertPersonParticipant(record, role, user, signOrder, record.getPersonRecipientId());
    }

    private DistContractParticipant insertPersonParticipant(DistContractSignRecord record, String role,
                                                            DistUser user, int signOrder, String recipientId) {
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
        participant.setProviderParticipantId(recipientId);
        participant.setSignOrder(signOrder);
        participant.setSignStatus("pending");
        participant.setCreateTime(LocalDateTime.now());
        participantMapper.insert(participant);
        return participant;
    }

    /**
     * 历史待签合同在尚未创建腾讯流程时，可以补齐模板 RecipientId。流程一旦创建，参与方
     * 已成为供应商侧法律事实，不再随模板配置变化而改写。
     */
    private void syncPendingParticipantRecipientIds(DistContractSignRecord record,
                                                    List<DistContractParticipant> participants) {
        if (record.getContractStatus() != ContractStatus.PENDING_SIGN
                || isNotBlank(record.getProviderFlowId())) {
            return;
        }
        for (DistContractParticipant participant : participants) {
            String expected;
            if (ContractType.isRegionalOperation(record.getContractType())
                    && "party_b_company".equals(participant.getParticipantRole())) {
                expected = record.getPersonRecipientId();
            } else {
                expected = "organization".equals(participant.getParticipantType())
                        ? record.getOrganizationRecipientId() : record.getPersonRecipientId();
            }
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
        for (ElectronicContractParticipantCallbackDTO participant : participants) {
            if (!isNotBlank(participant.getParticipantRole())
                    && !isNotBlank(participant.getParticipantId())) continue;
            var update = new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DistContractParticipant>()
                    .eq(DistContractParticipant::getContractRecordId, record.getId());
            if (isNotBlank(participant.getParticipantRole())) {
                update.eq(DistContractParticipant::getParticipantRole, participant.getParticipantRole());
            } else {
                update.eq(DistContractParticipant::getProviderParticipantId, participant.getParticipantId());
            }
            String callbackStatus = firstNonBlank(
                    participant.getCallbackStatus() == null ? null : String.valueOf(participant.getCallbackStatus()),
                    participant.getCallbackShowStatus(), "processing");
            String status = participantStatus(callbackStatus);
            LocalDateTime signedAt = participant.getOccurredAt() == null ? LocalDateTime.now()
                    : LocalDateTime.ofInstant(Instant.ofEpochSecond(participant.getOccurredAt()),
                    java.time.ZoneId.systemDefault());
            // 完成态统一存为 signed，并以数据库条件阻止迟到的处理中回调把签署结果倒退。
            update.ne(DistContractParticipant::getSignStatus, "signed")
                    .set(DistContractParticipant::getSignStatus, status)
                    .set(DistContractParticipant::getUpdateTime, LocalDateTime.now());
            if ("signed".equals(status)) {
                update.set(DistContractParticipant::getSignedAt, signedAt);
            }
            participantMapper.update(null, update);
        }
    }

    private boolean isProviderFlowCompleted(ElectronicContractCallbackDTO callback) {
        String status = normalizeProviderStatus(callback.getFlowStatus());
        // 腾讯 V2：2=PART（签署中），4=ALL（全部完成）。事件类型本身不能替代流程状态。
        if (callback.getFlowCallbackStatus() != null) {
            return Integer.valueOf(4).equals(callback.getFlowCallbackStatus());
        }
        return "4".equals(status)
                || "all".equals(status)
                || "completed".equals(status)
                || "complete".equals(status)
                || ("flow_completed".equals(normalizeProviderStatus(callback.getEventType()))
                    && callback.getFlowCallbackStatus() == null
                    && List.of("completed", "complete", "signed").contains(status));
    }

    /**
     * 供应商可能返回 unsigned、not_signed、complete_failed 等包含关键字的失败态，
     * 因此参与方和合同完成状态都只能使用明确白名单，不能使用 contains 模糊判断。
     */
    private boolean isParticipantSignedStatus(String status) {
        return List.of("3", "accept", "accepted", "sign", "signed", "complete", "completed", "finish", "finished")
                .contains(normalizeProviderStatus(status));
    }

    private String participantStatus(String status) {
        String normalized = normalizeProviderStatus(status);
        if (isParticipantSignedStatus(normalized)) return "signed";
        return switch (normalized) {
            case "2", "pending" -> "pending";
            case "4", "reject", "rejected" -> "rejected";
            case "5", "deadline", "expired" -> "expired";
            case "6", "cancel", "cancelled" -> "cancelled";
            case "8", "fillpending", "fill_pending" -> "fill_pending";
            default -> normalized.isBlank() ? "processing" : normalized;
        };
    }

    private String providerFlowStatus(ElectronicContractCallbackDTO callback) {
        String status = normalizeProviderStatus(callback.getFlowStatus());
        return switch (status) {
            case "1", "init" -> "init";
            case "2", "part" -> "part";
            case "3", "reject", "rejected" -> "reject";
            case "4", "all", "complete", "completed" -> "all";
            case "5", "deadline", "expired" -> "deadline";
            case "6", "cancel", "cancelled" -> "cancel";
            case "16", "invalid" -> "invalid";
            case "21", "relieved" -> "relieved";
            default -> firstNonBlank(callback.getFlowStatus(), callback.getEventType(), "unknown");
        };
    }

    private boolean isProviderFlowTerminalFailure(ElectronicContractCallbackDTO callback) {
        return List.of("reject", "deadline", "cancel", "invalid", "relieved")
            .contains(providerFlowStatus(callback));
    }

    private boolean isSupportedCallbackEvent(ElectronicContractCallbackDTO callback) {
        String event = normalizeProviderStatus(callback.getEventType());
        return "flowstatuschange".equals(event)
            || "flow_status_change".equals(event)
            || "flow_completed".equals(event)
            || "flow_complete".equals(event)
            || "documentfill".equals(event)
            || "document_fill".equals(event);
    }

    /** DocumentFill SUCCESS 仅代表文档已可用；此时才启动此前已创建但尚未发起的流程。 */
    private void handleDocumentFillCallback(DistContractSignRecord record, ElectronicContractCallbackDTO callback) {
        String documentStatus = normalizeProviderStatus(callback.getFlowStatus());
        if (!"success".equals(documentStatus)) {
            baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, record.getId())
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderStatus, "document_creating")
                .set(DistContractSignRecord::getProviderStatus, "document_failed")
                .set(DistContractSignRecord::getProviderFailureReason, providerFailureReason(callback))
                .set(DistContractSignRecord::getProviderCallbackMessageId, callback.getMessageId())
                .set(DistContractSignRecord::getProviderStatusChangedAt, LocalDateTime.now()));
            return;
        }
        if (!"document_creating".equals(record.getProviderStatus())) {
            return;
        }
        electronicSignProviderRegistry.require("tencent_ess").startFlow(record);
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

    private String providerFailureReason(ElectronicContractCallbackDTO callback) {
        String reason = firstNonBlank(callback.getFlowCallbackShowStatus(), callback.getParticipantStatus(),
            callback.getFlowStatus(), callback.getEventType(), "腾讯电子签流程失败");
        return truncate(reason, 500);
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
        participantMapper.update(null, new LambdaUpdateWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, record.getId())
                .ne(DistContractParticipant::getSignStatus, "signed")
                .set(DistContractParticipant::getSignStatus, "signed")
                .set(DistContractParticipant::getSignedAt, record.getSignedAt())
                .set(DistContractParticipant::getUpdateTime, record.getSignedAt()));
        if (!isTestElectronicSign(record)) {
            syncBusinessSummary(record);
            outboxService.append(
                "contract", record.getId(), "CONTRACT_SIGNED", "CONTRACT_SIGNED:" + record.getId(),
                java.util.Map.of("contractRecordId", record.getId(),
                        "contractType", record.getContractType().getValue(),
                        "bizId", String.valueOf(record.getBizId()),
                        "signedAt", record.getSignedAt().toString())
            );
        }
        if (!requestArchive) {
            return;
        }
        // 同一合同固定幂等键，重复回调或本地重复点击只会产生一条异步归档命令。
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
                .partyBName(defaultString(record.getPartyBName()))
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
                .partyBName(defaultString(record.getPartyBName()))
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

    private DistRegionPromotionApplication requireRegionPromotionApplicationForStore(Long applicationId, Long storeUserId,
                                                                                       boolean forUpdate) {
        if (applicationId == null) throw new ServiceException("资格申请不能为空");
        LambdaQueryWrapper<DistRegionPromotionApplication> query = new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getId, applicationId);
        if (forUpdate) query.last("FOR UPDATE");
        DistRegionPromotionApplication application = regionPromotionApplicationMapper.selectOne(query);
        if (application == null) throw new ServiceException("资格申请不存在");
        if (!Objects.equals(application.getApplicantUserId(), storeUserId)) {
            throw new ServiceException("无权操作该资格申请的经营协议");
        }
        return application;
    }

    private DistContractSignRecord baseContract(DistUser signer, ContractType type,
                                                ContractBizType bizType, Long bizId,
                                                String title) {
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
        applyUserCompanySnapshot(record, signer);
        record.setPartyBName(isNotBlank(signer.getRealName()) ? signer.getRealName() : signer.getUsername());
        record.setSignerName(record.getPartyBName());
        record.setSignerPhone(signer.getPhone());
        record.setSignerIdCardNo(signer.getIdCardNo());
        // 渠道须在确定合同主体后解析；不能在此处读取部署级默认 Provider。
        record.setProviderStatus("not_started");
        record.setArchiveStatus("waiting_signature");
        record.setSignChannel("app_h5");
        record.setCreateBy("app:" + signer.getId());
        return record;
    }

    /** 订单或账号的企业主体和模板在合同创建时冻结，后续换绑不会影响既有签署证据。 */
    private void applyPurchaseCompanySnapshot(DistContractSignRecord record, CarOrder order) {
        if (order == null || order.getStoreId() == null) {
            throw new ServiceException("购车订单缺少提车门店，无法确定签约主体");
        }
        DistCompany company = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, order.getStoreId())
                .last("LIMIT 1"), false);
        applyCompanySnapshot(record, company);
    }

    private void backfillPendingPurchaseCompanySnapshot(DistContractSignRecord record, CarOrder order) {
        if (!canBackfillCompanySnapshot(record) || !isCompanySnapshotIncomplete(record)) {
            return;
        }
        applyPurchaseCompanySnapshot(record, order);
        persistCompanySnapshotBackfill(record, "purchase-contract-company-backfill");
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
        return record.getCompanyId() == null
                || !isNotBlank(record.getCompanyTenantId())
                || !isNotBlank(record.getSealId())
                || !isNotBlank(record.getTemplateCode())
                || !isNotBlank(record.getOrganizationRecipientId())
                || !isNotBlank(record.getPersonRecipientId())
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
        DistCompany company = signer == null || signer.getCompanyId() == null
                ? null : distCompanyMapper.selectById(signer.getCompanyId());
        if (company == null && signer != null && signer.getStoreId() != null) {
            company = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                    .eq(DistCompany::getCompanyType, "store")
                    .eq(DistCompany::getStoreId, signer.getStoreId())
                    .last("LIMIT 1"), false);
        }
        applyCompanySnapshot(record, company);
    }

    private void applyCompanySnapshot(DistContractSignRecord record, DistCompany company) {
        if (company == null || !isNotBlank(company.getCompanyName())) {
            throw new ServiceException("账号或订单尚未绑定有效的分公司主体");
        }
        record.setCompanyId(company.getId());
        record.setCompanyTenantId(company.getTencentOrganizationId());
        record.setSealId(company.getTencentSealId());
        record.setPartyAName(company.getCompanyName());
        // 仅新建合同在此解析渠道并冻结；历史合同的 providerCode 不会因后台启停而变化。
        freezeElectronicSignChannel(record, company.getId());
        if ("tencent_ess".equals(record.getProviderCode()) && !isNotBlank(record.getTemplateCode())) {
            throw new ServiceException("当前合同类型缺少已启用的腾讯电子签模板映射");
        }
        // 新合同的模板和 RecipientId 已由腾讯模板映射在 freezeElectronicSignChannel 中冻结。
        // 不再解析项目内流程配置；仅历史合同保留其原有 flow_config 快照用于续签。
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
        record.setTemplateVersion(MARKETING_MANAGER_TEMPLATE_VERSION);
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
        if (agentCompany == null || !isNotBlank(agentCompany.getCompanyName())) {
            throw new ServiceException("代理账号尚未绑定有效的分公司主体");
        }
        DistCompany group = agentCompany;
        int guard = 10;
        while (group.getParentId() != null && guard-- > 0) {
            group = distCompanyMapper.selectById(group.getParentId());
            if (group == null) break;
        }
        if (group == null || !"group".equals(group.getCompanyType())) {
            // 省、市、区县主体可以先挂集团根主体，直接上级代理稍后再建立。
            // 协议甲方仍固定为集团主公司，不因为代理账号的区域父链暂缺而阻断登录后的协议发起。
            group = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                    .eq(DistCompany::getCompanyType, "group")
                    .eq(DistCompany::getStatus, "0")
                    .isNull(DistCompany::getParentId)
                    .orderByAsc(DistCompany::getId)
                    .last("LIMIT 1"), false);
            if (group == null) {
                throw new ServiceException("请先配置集团主公司签约主体");
            }
        }
        // 区域协议按乙方代理公司选择渠道，而非甲方集团主体。
        freezeElectronicSignChannel(record, agentCompany.getId());
        boolean realTencent = "tencent_ess".equals(record.getProviderCode());
        if (realTencent && (!isNotBlank(record.getTemplateCode())
            || !isNotBlank(record.getOrganizationRecipientId()) || !isNotBlank(record.getPersonRecipientId()))) {
            throw new ServiceException("当前代理级别缺少已启用的腾讯电子签模板映射");
        }

        record.setCompanyId(group.getId());
        record.setCompanyTenantId(group.getTencentOrganizationId());
        record.setSealId(group.getTencentSealId());
        record.setPartyACompanyId(group.getId());
        record.setPartyACompanyTenantId(group.getTencentOrganizationId());
        record.setPartyASealId(group.getTencentSealId());
        record.setPartyBCompanyId(agentCompany.getId());
        record.setPartyBCompanyTenantId(agentCompany.getTencentOrganizationId());
        record.setPartyBSealId(agentCompany.getTencentSealId());
        record.setPartyAName(group.getCompanyName());
        record.setPartyBName(agentCompany.getCompanyName());
        if (!realTencent) {
            record.setTemplateVersion("pending-template-upload");
        }
        // 区域经营协议的匹配主体是乙方代理公司，而合同甲方快照是集团主体，
        // 因此这里显式使用代理公司参与规则解析，避免错误回退到集团全局配置。
        if (!realTencent) {
            return;
        }
        // 区域代理申请同样只使用当前冻结的腾讯模板映射；签署参与方和顺序由腾讯模板定义。
    }

    /**
     * 本地模拟允许在腾讯尚未开通时验证业务回写；正式签署则必须使用后台已审核并启用的完整主体配置。
     * 合同创建后冻结企业身份、印章和模板，后台换绑不会静默改变待签合同的法律主体。
     */
    private void assertTencentSigningReady(DistContractSignRecord record) {
        if (record.getCompanyId() == null) {
            throw new ServiceException("合同未冻结分公司主体，请重新生成合同");
        }
        DistCompany company = distCompanyMapper.selectById(record.getCompanyId());
        assertCompanyTencentReady(company, "合同甲方");
        if (!isNotBlank(record.getCompanyTenantId())
                || !record.getCompanyTenantId().equals(company.getTencentOrganizationId())) {
            throw new ServiceException("合同冻结的腾讯企业身份已与当前主体配置不一致，请取消后重新生成合同");
        }
        if (!isNotBlank(record.getSealId()) || !isNotBlank(record.getTemplateCode())
                || !isNotBlank(record.getTemplateVersion())
                || "pending-template-upload".equals(record.getTemplateVersion())
                || !isNotBlank(record.getOrganizationRecipientId())
                || !isNotBlank(record.getPersonRecipientId())) {
            throw new ServiceException("合同冻结的腾讯印章、模板或参与方 ID 不完整，请维护配置后重新生成合同");
        }
        if (ContractType.isRegionalOperation(record.getContractType()) && !isRegionPromotionApplication(record)) {
            DistCompany counterparty = record.getPartyBCompanyId() == null ? null
                    : distCompanyMapper.selectById(record.getPartyBCompanyId());
            assertCompanyTencentReady(counterparty, "代理分公司");
            if (!isNotBlank(record.getPartyBCompanyTenantId())) {
                throw new ServiceException("代理分公司缺少合同冻结的腾讯企业 ID，请重新生成合同");
            }
            if (!isNotBlank(record.getPartyBSealId())) {
                throw new ServiceException("代理分公司缺少合同冻结的印章 ID，请重新生成合同");
            }
        }
    }

    private void assertCompanyTencentReady(DistCompany company, String subjectLabel) {
        if (company == null || !"0".equals(company.getStatus())) {
            throw new ServiceException(subjectLabel + "不存在或已停用");
        }
        List<String> missing = new ArrayList<>();
        if (!isNotBlank(company.getTencentOrganizationId())) missing.add("企业 ID");
        if (!isNotBlank(company.getTencentOperatorUserId())) missing.add("经办人 ID");
        if (!isNotBlank(company.getTencentSealId())) missing.add("印章 ID");
        if (!isNotBlank(company.getTencentSignerName())) missing.add("企业签署人");
        if (!isNotBlank(company.getTencentSignerMobile())) missing.add("签署人手机号");
        if (!missing.isEmpty()) {
            throw new ServiceException(subjectLabel + "腾讯电子签资料缺少：" + String.join("、", missing));
        }
        if (!"ready".equals(company.getTencentStatus())) {
            throw new ServiceException(subjectLabel + "腾讯电子签认证状态未就绪");
        }
    }

    /**
     * 合同甲方必须与发起腾讯电子签时选定的企业主体保持一致。部署未配置企业名称时，
     * 使用中文兜底文案，避免把内部英文占位符展示给用户或写入新的合同参与方记录。
     */
    private String resolvePlatformPartyAName(ContractType contractType) {
        return DEFAULT_PLATFORM_PARTY_A_NAME;
    }

    /**
     * 已创建的待签合同可能仍保存英文占位甲方。展示时按该合同的企业主体解析分公司名称，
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

    /**
     * 购车合同以订单的提车门店作为甲方。订单创建时已校验并冻结 storeId，
     * 不能等待实车分配后再决定合同主体，否则会让签约主体随库存调拨而变化。
     */
    private String resolvePurchaseContractPartyAName(CarOrder order) {
        if (order == null || order.getStoreId() == null) {
            throw new ServiceException("购车订单缺少提车分公司，无法生成合同");
        }
        DistCompany company = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, order.getStoreId())
                .last("LIMIT 1"), false);
        if (company == null || !isNotBlank(company.getCompanyName())) {
            throw new ServiceException("所选提车门店尚未维护对应分公司主体，无法生成合同");
        }
        return company.getCompanyName();
    }

    /**
     * 兼容修复已创建但仍使用旧平台占位甲方的待签购车合同，并同步组织参与方快照。
     * 已签或已取消合同不改写，避免变更既有签署证据。
     */
    private void syncLegacyPurchaseContractPartyA(DistContractSignRecord record, CarOrder order) {
        if (record.getContractStatus() != ContractStatus.PENDING_SIGN
                || !LEGACY_PLATFORM_PARTY_A_NAME.equals(record.getPartyAName())) {
            return;
        }
        String partyAName = resolvePurchaseContractPartyAName(order);
        record.setPartyAName(partyAName);
        updateById(record);
        participantMapper.update(null, new LambdaUpdateWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, record.getId())
                .eq(DistContractParticipant::getParticipantType, "organization")
                .eq(DistContractParticipant::getParticipantRole, "company")
                .set(DistContractParticipant::getParticipantName, partyAName)
                .set(DistContractParticipant::getUpdateTime, LocalDateTime.now()));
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

    /** 区域资格申请的法律乙方是原申请门店负责人，模板不要求待开通分公司签企业章。 */
    private boolean isRegionPromotionApplication(DistContractSignRecord record) {
        return record != null && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION;
    }

    /**
     * 生产运行只按合同类型和代理级别选择腾讯模板映射；手工构造的遗留单测未装配 Spring 时，
     * 保留原环境配置兜底，仅用于测试兼容，实际容器不会进入该分支。
     */
    private void freezeElectronicSignChannel(DistContractSignRecord record, Long matchedCompanyId) {
        if (tencentEssTemplateMappingService != null) {
            tencentEssTemplateMappingService.freezeForNewRecord(record, matchedCompanyId);
            return;
        }
        if (!isNotBlank(record.getProviderCode())) {
            record.setProviderCode(resolveSignProviderCode());
        }
    }

    private String resolveSignProviderCode() {
        String providerCode = defaultString(contractSignProperties.getDefaultProvider()).trim();
        if (!LocalSimulationElectronicSignProvider.CODE.equals(providerCode) && !"tencent_ess".equals(providerCode)) {
            throw new ServiceException("合同默认电子签提供方配置非法：" + providerCode);
        }
        if (!electronicSignProviderRegistry.supports(providerCode)) {
            throw new ServiceException("合同默认电子签提供方未注册：" + providerCode);
        }
        if (LocalSimulationElectronicSignProvider.CODE.equals(providerCode)
                && contractSignProperties.isProductionProfile()) {
            throw new ServiceException("生产环境禁止创建本地模拟合同，请切换腾讯电子签提供方");
        }
        return providerCode;
    }

    /** 模拟合同只能在明确授权的非生产环境完成，防止单个配置误带导致测试合同流入生产。 */
    private boolean isSimulationPermitted() {
        return tencentEssProperties.isSimulationEnabled()
                && tencentEssProperties.isSimulationAllowed()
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
        java.util.Map<String, Object> fields = new java.util.LinkedHashMap<>();
        fields.put("orderId", order.getId());
        fields.put("orderNo", order.getOrderNo());
        fields.put("storeId", order.getStoreId());
        fields.put("partyAName", resolvePurchaseContractPartyAName(order));
        fields.put("buyerUserId", owner.getId());
        fields.put("buyerName", isNotBlank(owner.getRealName()) ? owner.getRealName() : owner.getUsername());
        fields.put("purchaseMode", order.getPaymentType() == null ? "" : order.getPaymentType().getValue());
        fields.put("fullPaymentSelected", order.getPaymentType() == PaymentType.FULL
            || order.getPaymentType() == PaymentType.FREE_CAR);
        fields.put("loanSelected", order.getPaymentType() == PaymentType.LOAN);
        fields.put("freeCarSelected", order.getPaymentType() == PaymentType.FREE_CAR);
        fields.put("totalAmountCents", order.getTotalAmount());
        fields.put("depositAmountCents", order.getDepositAmountCents());
        boolean freeCarOrder = order.getPaymentType() == PaymentType.FREE_CAR;
        fields.put("distributionQualificationSelected", !freeCarOrder);
        fields.put("distributionQualificationTrigger", freeCarOrder ? "not_applicable_free_car" : "deposit_paid");
        fields.put("distributorStatusAfterDeposit", freeCarOrder ? "NOT_APPLICABLE" : "EFFECTIVE");
        if (info != null) {
            fields.put("vehiclePriceCents", info.getCarPriceCents());
            fields.put("baseVehiclePriceCents", info.getBaseVehiclePriceCents());
            fields.put("packageAdjustmentCents", info.getPackageAdjustmentCents());
            fields.put("freeCarSubsidyCapCents", info.getFreeCarSubsidyCapCents());
            fields.put("freeCarSubsidyAppliedCents", info.getFreeCarSubsidyAppliedCents());
            fields.put("freeCarVehicleSelfPayCents", info.getFreeCarVehicleSelfPayCents());
            fields.put("purchaseTaxCents", info.getQuotedPurchaseTaxCents());
            fields.put("insuranceCents", info.getQuotedInsuranceCents());
            fields.put("insurancePlanSnapshot", defaultString(info.getInsurancePlanSnapshotJson()));
            fields.put("licenseServiceFeeCents", info.getQuotedLicenseFeeCents());
            fields.put("downPaymentCents", info.getDownPaymentCents());
            fields.put("vehicleDownPaymentCents", info.getVehicleDownPaymentCents());
            fields.put("upfrontPaymentCents", info.getUpfrontPaymentCents());
            fields.put("financedPrincipalCents", info.getLoanAmountCents());
            fields.put("loanYears", info.getLoanYears());
            fields.put("quoteRuleVersion", info.getQuoteRuleVersion());
        }
        return writeSnapshot(fields);
    }

    /** 历史代下单记录可能没有 customerUserId，此时回退到订单创建用户作为购车人。 */
    private Long resolveOrderOwnerUserId(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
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
            if (PaymentType.FREE_CAR.equals(order.getPaymentType()) && vehicleReservationService != null) {
                vehicleReservationService.promoteReservedToLocked(orderId, record.getSignedAt());
            }
            order.setContractSignedTime(record.getSignedAt());
            order.setPurchaseStage(order.getPaymentType() == PaymentType.LOAN
                    ? "wait_material" : "wait_actual_fees");
            order.setUpdateBy("contract-sign");
            if (!carOrderService.updateById(order)) {
                throw new ServiceException("回写购车合同生效状态失败");
            }
            if (PaymentType.FREE_CAR.equals(order.getPaymentType())) {
                ownerReferralProgramService.consumeForSignedOrder(orderId);
            }
            outboxService.append("car_order", orderId,
                com.ruoyi.backend.service.SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION,
                com.ruoyi.backend.service.SalesmanBusinessNotificationService.EVENT_ORDER_CONTRACT_SIGNED_NOTIFICATION
                    + ":" + orderId + ":" + record.getSignedAt(),
                java.util.Map.of("orderId", orderId, "eventVersion", record.getSignedAt().toString()));
        }
    }

    private int getContractTypeOrder(ContractType contractType) {
        if (contractType == ContractType.CAR_PURCHASE) {
            return 1;
        }
        if (contractType == ContractType.MARKETING_MANAGER) {
            return 2;
        }
        if (contractType == ContractType.STORE_COOPERATION) {
            return 3;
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
        if (contractType == ContractType.MARKETING_MANAGER) {
            return "营销主管劳务合作协议";
        }
        if (contractType == ContractType.STORE_COOPERATION) {
            return "门店合作协议";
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
        if ("tencent_ess".equals(providerCode)) return "腾讯电子签";
        if (LocalSimulationElectronicSignProvider.CODE.equals(providerCode)) return "测试环境模拟签署";
        if (OFFLINE_PROOF_PROVIDER.equals(providerCode)) return "线下签署证明";
        return "未配置电子签渠道";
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
        if ("creating".equals(status)) return "creating";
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

    private String defaultDisplay(String value) {
        return isNotBlank(value) ? value : "--";
    }
}
