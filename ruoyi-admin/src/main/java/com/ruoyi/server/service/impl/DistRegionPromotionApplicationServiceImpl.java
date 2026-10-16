package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.server.service.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistAgentActivation;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistRegionPromotionApplication;
import com.ruoyi.server.entity.domain.DistRegionPromotionApplicationLog;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.RegionPromotionApplicationSaveDTO;
import com.ruoyi.server.entity.dto.RegionPromotionApprovalDTO;
import com.ruoyi.server.entity.dto.RegionPromotionConfigDTO;
import com.ruoyi.server.entity.dto.StoreAgentUpgradeApplicationQueryDTO;
import com.ruoyi.server.entity.dto.AppAgentPasswordSetupDTO;
import com.ruoyi.server.entity.dto.AppAgentPasswordSetupSmsDTO;
import com.ruoyi.server.entity.dto.RegionPromotionPasswordSetupDTO;
import com.ruoyi.server.entity.dto.StoreAgentUpgradeAgentAccountDTO;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.mapper.DistRegionPromotionApplicationLogMapper;
import com.ruoyi.server.mapper.DistRegionPromotionApplicationMapper;
import com.ruoyi.server.entity.vo.StoreAgentUpgradeApplicationVO;
import com.ruoyi.server.entity.vo.RegionPromotionApprovalResultVO;
import com.ruoyi.server.entity.vo.StoreAgentUpgradeAgentAccountVO;
import com.ruoyi.server.mapper.DistAgentActivationMapper;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Date;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 门店兑换区域公司资格的唯一业务入口。
 *
 * <p>资格属于来源门店而不是当前登录账号，申请时预占推荐门店，审批时消费推荐门店。
 * 这样同一门店账号更换负责人或绑定关系刷新时，不会改变已经形成的推荐事实。</p>
 */
@Service
@RequiredArgsConstructor
public class DistRegionPromotionApplicationServiceImpl extends ServiceImpl<DistRegionPromotionApplicationMapper,
    DistRegionPromotionApplication> implements IDistRegionPromotionApplicationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DistRegionPromotionApplicationServiceImpl.class);

    /** 区域代理账号创建成功后分配唯一推广码，且与推广页历史补码共用同一原子逻辑。 */
    @org.springframework.beans.factory.annotation.Autowired
    private PromotionCodeService promotionCodeService;

    /** 防止后台误配置超大门槛导致申请查询和预占操作形成资源消耗。 */
    private static final int MAX_THRESHOLD = 100_000;

    public static final String DISTRICT = "district";
    public static final String CITY = "city";
    public static final String PROVINCE = "province";
    public static final String PENDING = "pending";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";
    public static final String CANCELLED = "cancelled";
    public static final String INVALIDATED = "invalidated";
    public static final String APPROVED_PENDING_SIGN = "approved_pending_sign";
    public static final String SIGNING = "signing";
    public static final String SIGN_FAILED = "sign_failed";
    public static final String SIGNED_PENDING_PASSWORD = "signed_pending_password";
    public static final String EFFECTIVE = "effective";

    private static final String DISTRICT_KEY = "dist.region.promotion.district-threshold";
    private static final String CITY_KEY = "dist.region.promotion.city-threshold";
    private static final String PROVINCE_KEY = "dist.region.promotion.province-threshold";
    private static final String SETUP_TOKEN_PREFIX = "app:agent:password:setup:";
    private static final String SETUP_SMS_SCENE = "store_agent_upgrade_password_setup";
    /**
     * 合同签署完成既可能由 App 发起，也可能由电子签回调触发。两种场景都没有后台
     * LoginUser，审计字段不能依赖 SecurityUtils，而应明确标记为服务端签约动作。
     */
    private static final String CONTRACT_SIGNED_AUDIT_OPERATOR = "contract-signed";

    private final DistRegionPromotionApplicationMapper applicationMapper;
    private final DistRegionPromotionApplicationLogMapper logMapper;
    private final IDistReferralRecordService referralRecordService;
    private final IDistStoreService storeService;
    private final IDistUserService userService;
    private final IDistCompanyService companyService;
    private final RegionalAgentOrganizationService regionalAgentOrganizationService;
    private final DistAgentActivationMapper activationMapper;
    private final ISysConfigService sysConfigService;
    private final RedisCache redisCache;
    private final AliyunSmsService aliyunSmsService;
    private final DistMessageNotifyService messageNotifyService;

    public RegionPromotionConfigDTO getConfig() {
        RegionPromotionConfigDTO config = new RegionPromotionConfigDTO();
        config.setDistrictThreshold(readPositive(DISTRICT_KEY, 6));
        config.setCityThreshold(readPositive(CITY_KEY, 9));
        config.setProvinceThreshold(readPositive(PROVINCE_KEY, 12));
        validateConfig(config);
        return config;
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveConfig(RegionPromotionConfigDTO config) {
        validateConfig(config);
        upsertConfig(DISTRICT_KEY, "区域公司资格-区县门槛", config.getDistrictThreshold());
        upsertConfig(CITY_KEY, "区域公司资格-市级门槛", config.getCityThreshold());
        upsertConfig(PROVINCE_KEY, "区域公司资格-省级门槛", config.getProvinceThreshold());
    }

    /** 返回门店端所需的原始进度，不拼接展示文案。 */
    public Map<String, Object> overview(Long userId) {
        DistStore sourceStore = requireSourceStore(userId);
        RegionPromotionConfigDTO config = getConfig();
        // 资格统计只能使用未被预占、未被消费且行政区域完整的记录；展示列表则必须保留全部荐店事实，
        // 否则“已创建但待签约/待补区域”的门店会在 App 端凭空消失。
        List<DistReferralRecord> eligibleRecords = validUnconsumedRecords(sourceStore.getId());
        List<DistReferralRecord> allRecords = listPromotionRecords(sourceStore.getId());
        Set<Long> eligibleRecordIds = eligibleRecords.stream().map(DistReferralRecord::getId)
            .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Long sourceCompanyId = sourceStore.getUserId() == null ? null
            : java.util.Optional.ofNullable(userService.getById(sourceStore.getUserId()))
                .map(DistUser::getCompanyId).orElse(null);
        Map<String, Map<String, Object>> occupiedDetails = activeAgentAreaDetails(null, null, sourceCompanyId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceStoreId", sourceStore.getId());
        result.put("ruleVersion", ruleVersion(config));
        List<Map<String, Object>> levels = new ArrayList<>();
        // 资格区域始终是申请门店自身所在地。直推门店仅作为达标数量，不能改变申请主体的区域归属。
        levels.add(levelProgress(DISTRICT, config.getDistrictThreshold(), eligibleRecords,
            sourceStore.getId(), sourceStore, occupiedDetails));
        levels.add(levelProgress(CITY, config.getCityThreshold(), eligibleRecords,
            sourceStore.getId(), sourceStore, occupiedDetails));
        levels.add(levelProgress(PROVINCE, config.getProvinceThreshold(), eligibleRecords,
            sourceStore.getId(), sourceStore, occupiedDetails));
        result.put("levels", levels);
        result.put("promotionRecords", allRecords.stream()
            .map(record -> toPromotionRecordOverview(record, eligibleRecordIds.contains(record.getId())))
            .toList());
        result.put("applications", listByStore(sourceStore.getId()).stream()
            .map(this::toStoreApplicationOverview).toList());
        result.put("currentAgentIdentities", currentAgentIdentities(sourceStore.getId()));
        return result;
    }

    /** 当前门店已经生效的代理身份；身份来源始终以已通过申请关联的账号为准。 */
    private List<Map<String, Object>> currentAgentIdentities(Long storeId) {
        Map<Long, Map<String, Object>> identities = new LinkedHashMap<>();
        for (DistRegionPromotionApplication application : listByStore(storeId)) {
            if (!APPROVED.equals(application.getStatus()) || application.getAgentUserId() == null) continue;
            DistUser agent = userService.getById(application.getAgentUserId());
            if (agent == null || !isActiveAgent(agent)) continue;
            DistCompany company = application.getTargetCompanyId() == null ? null : findCompany(application.getTargetCompanyId());
            Map<String, Object> identity = new LinkedHashMap<>();
            identity.put("agentUserId", agent.getId());
            identity.put("agentName", displayName(agent));
            identity.put("agentPhone", agent.getPhone());
            identity.put("level", application.getTargetLevel());
            identity.put("levelName", levelName(application.getTargetLevel()));
            identity.put("provinceName", application.getProvinceName());
            identity.put("cityName", application.getCityName());
            identity.put("districtName", application.getDistrictName());
            identity.put("companyId", application.getTargetCompanyId());
            identity.put("companyName", company == null ? null : company.getCompanyName());
            identity.put("activationStatus", activationStatus(agent.getId()));
            identity.put("passwordSetupStatus", StringUtils.hasText(agent.getPassword()) ? "completed" : "pending");
            identity.put("upgradedFromLevel", application.getUpgradeFromLevel());
            identity.put("isCurrent", true);
            Map<String, Object> previous = identities.get(agent.getId());
            if (previous == null || levelRank(application.getTargetLevel()) >= levelRank(String.valueOf(previous.get("level")))) {
                identities.put(agent.getId(), identity);
            }
        }
        return identities.values().stream()
            .sorted(Comparator.comparingInt(item -> -levelRank(String.valueOf(item.get("level")))))
            .toList();
    }

    private boolean isActiveAgent(DistUser user) {
        return user != null && !Boolean.TRUE.equals(user.getStatus()) && "active".equalsIgnoreCase(user.getJobStatus())
            && List.of(DistUserRoleType.DISTRICT_AGENT, DistUserRoleType.CITY_AGENT, DistUserRoleType.PROVINCE_AGENT)
                .contains(user.getRoleType());
    }

    private String activationStatus(Long agentUserId) {
        DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, agentUserId).last("LIMIT 1"));
        return activation == null ? null : activation.getActivationStatus();
    }

    private Map<String, Object> toStoreApplicationOverview(DistRegionPromotionApplication application) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", application.getId());
        result.put("targetLevel", application.getTargetLevel());
        result.put("provinceName", application.getProvinceName());
        result.put("cityName", application.getCityName());
        result.put("districtName", application.getDistrictName());
        result.put("thresholdStoreCount", application.getThresholdStoreCount());
        result.put("reservedStoreCount", application.getReservedStoreCount());
        result.put("status", application.getStatus());
        result.put("qualificationStatus", qualificationStatus(application));
        result.put("contractStatus", application.getContractStatus());
        result.put("contractRecordId", application.getContractRecordId());
        result.put("contractSignedAt", application.getContractSignedAt());
        result.put("passwordSetupAt", application.getPasswordSetupAt());
        result.put("accountActivatedAt", application.getAccountActivatedAt());
        result.put("contractFailureReason", application.getContractFailureReason());
        result.put("passwordSetupRequired", SIGNED_PENDING_PASSWORD.equals(qualificationStatus(application)));
        result.put("canSignContract", APPROVED_PENDING_SIGN.equals(qualificationStatus(application))
            || SIGNING.equals(qualificationStatus(application)));
        result.put("requiresAdminRecovery", SIGN_FAILED.equals(qualificationStatus(application)));
        result.put("canSetPassword", SIGNED_PENDING_PASSWORD.equals(qualificationStatus(application))
            && application.getUpgradeFromAgentUserId() == null);
        Map<String, Object> ruleSnapshot = ruleSnapshot(application.getRuleVersion(), application.getTargetLevel(),
            application.getThresholdStoreCount());
        Map<String, Object> progress = applicationProgress(application);
        result.put("ruleSnapshot", ruleSnapshot);
        result.put("progress", progress);
        result.put("currentEligibleStoreCount", progress.get("currentEligibleCount"));
        result.put("consumedStoreCount", progress.get("consumedCount"));
        result.put("releasedStoreCount", progress.get("releasedCount"));
        result.put("progressText", progress.get("displayText"));
        result.put("submittedAt", application.getSubmittedAt());
        result.put("approvedAt", application.getApprovedAt());
        result.put("rejectedAt", application.getRejectedAt());
        result.put("cancelledAt", application.getCancelledAt());
        result.put("decisionReason", application.getDecisionReason());
        DistCompany company = application.getTargetCompanyId() == null ? null
            : findCompany(application.getTargetCompanyId());
        DistUser agent = application.getAgentUserId() == null ? null
            : userService.getById(application.getAgentUserId());
        result.put("targetCompanyId", application.getTargetCompanyId());
        result.put("targetCompanyName", company == null ? null : company.getCompanyName());
        result.put("agentUserId", application.getAgentUserId());
        result.put("agentName", displayName(agent));
        result.put("agentPhone", agent == null ? null : agent.getPhone());
        result.put("upgradeFromAgentUserId", application.getUpgradeFromAgentUserId());
        result.put("upgradeFromLevel", application.getUpgradeFromLevel());
        result.put("upgradeFromApplicationId", application.getUpgradeFromApplicationId());
        result.put("upgradedAt", application.getUpgradedAt());
        return result;
    }

    private String qualificationStatus(DistRegionPromotionApplication application) {
        if (StringUtils.hasText(application.getQualificationStatus())) return application.getQualificationStatus();
        return APPROVED.equals(application.getStatus()) ? APPROVED_PENDING_SIGN : application.getStatus();
    }

    private DistCompany findCompany(Long companyId) {
        try {
            return companyId == null ? null : companyService.getRequired(companyId);
        } catch (ServiceException ignored) {
            return null;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public DistRegionPromotionApplication submit(Long userId, RegionPromotionApplicationSaveDTO dto) {
        DistStore sourceStore = requireSignedSourceStore(userId);
        String level = normalizeLevel(dto.getTargetLevel());
        lockStoreApplications(sourceStore.getId());
        validateSourceStoreArea(level, sourceStore);
        // 客户端保留区域字段是为了兼容现有请求；区域归属以申请门店为唯一事实来源，
        // 不能由被推荐门店地址或客户端传参决定。
        ensureNoActiveAgent(level, sourceStore.getProvinceName(), sourceStore.getCityName(), sourceStore.getDistrictName(), null);
        validateStoreLevelProgression(sourceStore.getId(), level);
        RegionPromotionConfigDTO config = getConfig();
        if (hasSuccessfulLevel(sourceStore.getId(), level)
            || hasPendingLevel(sourceStore.getId(), level)) {
            throw new ServiceException("该门店当前级别已有申请或已兑换成功");
        }
        int threshold = threshold(level, config);
        List<DistReferralRecord> candidates = validUnconsumedRecords(sourceStore.getId()).stream()
            .limit(threshold)
            .toList();
        if (candidates.size() < threshold) {
            throw new ServiceException("有效直推门店数量未达到申请门槛");
        }
        DistRegionPromotionApplication application = new DistRegionPromotionApplication();
        application.setSourceStoreId(sourceStore.getId());
        application.setApplicantUserId(userId);
        application.setTargetLevel(level);
        application.setProvinceName(trim(sourceStore.getProvinceName()));
        application.setCityName(trim(sourceStore.getCityName()));
        application.setDistrictName(trim(sourceStore.getDistrictName()));
        application.setThresholdStoreCount(threshold);
        application.setRuleVersion(ruleVersion(config));
        application.setReservedStoreCount(threshold);
        application.setStatus(PENDING);
        application.setActiveKey(sourceStore.getId() + ":" + level);
        application.setSubmittedAt(LocalDateTime.now());
        UpgradeSource upgradeSource = findUpgradeSource(sourceStore.getId(), level);
        if (upgradeSource != null) {
            application.setUpgradeFromAgentUserId(upgradeSource.agent().getId());
            application.setUpgradeFromLevel(upgradeSource.level());
            application.setUpgradeFromApplicationId(upgradeSource.application().getId());
        }
        // App 请求使用 AppLoginUser，不存在后台 LoginUser；审计字段应记录已校验的门店账号。
        application.setCreateBy(operatorName("store", userId));
        try {
            applicationMapper.insert(application);
        } catch (DuplicateKeyException duplicate) {
            DistRegionPromotionApplication active = findActiveApplication(sourceStore.getId(), level);
            if (active != null) {
                throw new ServiceException("该门店当前级别已有申请或已兑换成功");
            }
            if (repairInactiveActiveKey(application.getActiveKey())) {
                try {
                    // 历史撤回记录可能残留唯一键；清理后在同一事务内重试，用户无需等待人工修复。
                    applicationMapper.insert(application);
                } catch (DuplicateKeyException retryDuplicate) {
                    LOGGER.error("清理非活跃区域资格申请后仍无法提交: storeId={}, level={}, activeKey={}",
                        sourceStore.getId(), level, application.getActiveKey(), retryDuplicate);
                    throw new ServiceException("申请状态同步异常，请刷新后重试");
                }
            } else {
                LOGGER.error("区域资格申请唯一键冲突但未找到可修复的非活跃申请，可能存在历史脏数据: storeId={}, level={}, activeKey={}",
                    sourceStore.getId(), level, application.getActiveKey(), duplicate);
                throw new ServiceException("申请状态同步异常，请刷新后重试");
            }
        }
        for (DistReferralRecord record : candidates) {
            boolean reserved = referralRecordService.update(new LambdaUpdateWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getId, record.getId())
                .isNull(DistReferralRecord::getPromotionReservedApplicationId)
                .isNull(DistReferralRecord::getPromotionConsumedApplicationId)
                .set(DistReferralRecord::getPromotionReservedApplicationId, application.getId()));
            if (!reserved) {
                throw new ServiceException("推荐门店正在被其他申请占用，请刷新后重试");
            }
        }
        appendLog(application, null, PENDING, "store", userId, "门店提交资格申请");
        if (messageNotifyService != null) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("storeName", sourceStore.getStoreName());
            params.put("storeId", String.valueOf(sourceStore.getId()));
            params.put("applicationId", String.valueOf(application.getId()));
            params.put("targetLevel", level);
            messageNotifyService.publishBackendSceneNotification("store_agent_upgrade_submitted",
                "region-promotion:" + application.getId(), params);
        }
        return application;
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long userId, Long applicationId) {
        cancel(userId, applicationId, "门店撤回资格申请");
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long userId, Long applicationId, String reason) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!Objects.equals(application.getApplicantUserId(), userId)) {
            throw new ServiceException("无权操作该资格申请");
        }
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许撤销");
        }
        releaseReserved(application);
        transition(application, CANCELLED, userId, "store", reason);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancelByAdmin(Long applicationId, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("撤回理由不能为空");
        }
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(applicationId);
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许撤回");
        }
        releaseReserved(application);
        transition(application, CANCELLED, currentOperatorId(), "admin", reason);
    }

    @Transactional(rollbackFor = Exception.class)
    public RegionPromotionApprovalResultVO approve(Long applicationId, RegionPromotionApprovalDTO dto) {
        // 先按区域统一加锁，再锁当前申请，避免两个管理员分别持有不同申请行后反向等待。
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(applicationId);
        if (APPROVED.equals(application.getStatus())) {
            if (!Objects.equals(application.getTargetCompanyId(), dto.getCompanyId())
                || !Objects.equals(application.getAgentUserId(), dto.getAgentUserId())) {
                throw new ServiceException("申请已审核通过，绑定信息不可修改");
            }
            return buildApprovalResult(application, userService.getById(application.getAgentUserId()),
                companyService.getRequired(application.getTargetCompanyId()));
        }
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许审批");
        }
        if (dto.getApplicationVersion() != null && application.getUpdateTime() != null
            && dto.getApplicationVersion() != application.getUpdateTime().getTime()) {
            throw new ServiceException("审核数据已变化，请刷新审核选项后重试");
        }
        DistCompany company = companyService.getRequired(dto.getCompanyId());
        validateCompanyBinding(application, company);
        // 工商证照和电子签配置属于后续签约前置资料，不再阻断代理资格审批；
        // 主体仍必须启用且层级、行政区域与申请完全匹配。
        ensureNoActiveAgent(application.getTargetLevel(), application.getProvinceName(),
            application.getCityName(), application.getDistrictName(), application.getAgentUserId());
        UpgradeSource upgradeSource = application.getUpgradeFromAgentUserId() == null ? null
            : findUpgradeSourceByAgent(application.getSourceStoreId(), application.getUpgradeFromAgentUserId());
        if (application.getUpgradeFromAgentUserId() != null && upgradeSource == null) {
            throw new ServiceException("升级来源代理账号与原申请记录不一致或已失效，请联系管理员人工核对");
        }
        DistUser agent = upgradeSource == null ? userService.getById(dto.getAgentUserId()) : upgradeSource.agent();
        if (upgradeSource != null) {
            if (dto.getAgentUserId() != null && !Objects.equals(dto.getAgentUserId(), agent.getId())) {
                throw new ServiceException("升级申请必须沿用当前门店原代理账号");
            }
        } else {
            validateAgentBinding(application, company, agent);
        }
        if (application.getAgentUserId() != null && !Objects.equals(application.getAgentUserId(), agent.getId())) {
            throw new ServiceException("当前申请已预绑定其他代理账号，请刷新后重试");
        }
        List<DistReferralRecord> reserved = referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, applicationId));
        if (reserved.size() != application.getThresholdStoreCount()
            || reserved.stream().anyMatch(record -> !isValidRecord(record, application))) {
            releaseReserved(application);
            transition(application, INVALIDATED, currentOperatorId(), "admin", "审批前推荐门店事实已失效");
            return null;
        }
        for (DistReferralRecord record : reserved) {
            boolean consumed = referralRecordService.update(new LambdaUpdateWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getId, record.getId())
                .eq(DistReferralRecord::getPromotionReservedApplicationId, applicationId)
                .set(DistReferralRecord::getPromotionReservedApplicationId, null)
                .set(DistReferralRecord::getPromotionConsumedApplicationId, applicationId));
            if (!consumed) {
                throw new ServiceException("推荐门店消费失败，请重试审批");
            }
        }
        DistUser parent = agent.getParentId() == null ? null : userService.getById(agent.getParentId());
        application.setReservedStoreCount(0);
        application.setTargetCompanyId(company.getId());
        application.setAgentUserId(agent.getId());
        application.setApprovedAt(LocalDateTime.now());
        application.setDecisionReason(trim(dto.getReason()));
        application.setQualificationStatus(APPROVED_PENDING_SIGN);
        application.setContractStatus(ContractStatus.PENDING_SIGN.getCode());
        application.setContractRecordId(null);
        application.setContractSignedAt(null);
        application.setPasswordSetupAt(null);
        application.setAccountActivatedAt(null);
        application.setContractFailureReason(null);
        application.setUpdateBy(SecurityUtils.getUsername());
        application.setStatus(APPROVED);
        applicationMapper.updateById(application);
        appendLog(application, PENDING, APPROVED, "admin", currentOperatorId(), dto.getReason());
        appendLog(application, APPROVED, APPROVED, "system", agent.getId(), "审核通过，等待原申请门店签署经营协议");
        RegionPromotionApprovalResultVO result = buildApprovalResult(application, agent, company);
        result.setPasswordSetupStatus(upgradeSource == null ? "pending" : "not_required");
        return result;
    }

    private RegionPromotionApprovalResultVO buildApprovalResult(DistRegionPromotionApplication application,
                                                                  DistUser agent, DistCompany company) {
        RegionPromotionApprovalResultVO result = new RegionPromotionApprovalResultVO();
        RegionalAgentOrganizationService.ParentResolution resolution = resolveParent(company, application);
        DistUser parent = resolution.getParent();
        result.setApplicationId(application.getId());
        result.setAgentUserId(agent.getId());
        result.setAgentUsername(agent.getUsername());
        result.setAgentName(agent.getRealName());
        result.setAgentPhone(agent.getPhone());
        result.setCompanyId(company.getId());
        result.setCompanyName(company.getCompanyName());
        result.setParentUserId(parent == null ? null : parent.getId());
        result.setParentUserName(parent == null ? null : displayName(parent));
        result.setParentSource(resolution.getSource());
        result.setParentFallback(resolution.isFallback());
        result.setRebindPending(result.getParentFallback());
        result.setExpectedParent(resolution.getExpectedParent());
        result.setActualParent(resolution.getActualParent());
        result.setParentResolutionState(resolution.getResolutionState());
        result.setOrganizationChain(resolution.getOrganizationChain());
        result.setActivationStatus(AgentActivationService.PENDING_SIGN);
        result.setApplicationVersion(application.getUpdateTime() == null ? null : application.getUpdateTime().getTime());
        return result;
    }

    private UpgradeSource findUpgradeSourceByAgent(Long storeId, Long agentUserId) {
        return listByStore(storeId).stream()
            .filter(item -> APPROVED.equals(item.getStatus()) && Objects.equals(item.getAgentUserId(), agentUserId))
            .map(item -> new UpgradeSource(item, item.getTargetLevel(), userService.getById(item.getAgentUserId())))
            .filter(item -> isActiveAgent(item.agent()))
            .filter(item -> isConsistentUpgradeSource(storeId, item.application(), item.agent()))
            .findFirst().orElse(null);
    }

    /**
     * 升级只能沿用原门店原等级申请绑定的账号。不能因为账号后来被人工改绑，
     * 就把其它门店或其它区域的账号迁移到本次升级申请。
     */
    private boolean isConsistentUpgradeSource(Long storeId,
                                               DistRegionPromotionApplication sourceApplication,
                                               DistUser agent) {
        if (sourceApplication == null || agent == null || !Objects.equals(sourceApplication.getSourceStoreId(), storeId)
            || !Objects.equals(agent.getRoleType(), roleType(sourceApplication.getTargetLevel()))
            || !Objects.equals(agent.getCompanyId(), sourceApplication.getTargetCompanyId())) {
            return false;
        }
        return Objects.equals(trim(sourceApplication.getProvinceName()), trim(agent.getProvinceName()))
            && (!CITY.equals(sourceApplication.getTargetLevel()) && !DISTRICT.equals(sourceApplication.getTargetLevel())
                || Objects.equals(trim(sourceApplication.getCityName()), trim(agent.getCityName())))
            && (!DISTRICT.equals(sourceApplication.getTargetLevel())
                || Objects.equals(trim(sourceApplication.getDistrictName()), trim(agent.getDistrictName())));
    }

    /** 沿用原账号完成角色、主体和组织关系迁移，账号凭证和激活记录保持不变。 */
    private void upgradeAgentAccount(DistRegionPromotionApplication application, DistCompany company, DistUser agent) {
        DistUserRoleType targetRole = roleType(application.getTargetLevel());
        RegionalAgentOrganizationService.ParentResolution resolution = resolveParent(company, application);
        agent.setRoleType(targetRole);
        agent.setLevel(level(targetRole));
        agent.setCompanyId(company.getId());
        agent.setProvinceName(application.getProvinceName());
        agent.setCityName(application.getCityName());
        agent.setDistrictName(application.getDistrictName());
        agent.setParentId(resolution.requireActualParent().getId());
        // 升级资格在合同签成的同一事务内切换，既有账号继续沿用原密码和有效登录状态。
        agent.setStatus(false);
        agent.setJobStatus("active");
        if (!userService.updateById(agent)) throw new ServiceException("升级代理账号失败");
        DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
        if (activation != null) {
            activation.setCompanyId(company.getId());
            activation.setAgentLevel(application.getTargetLevel());
            activationMapper.updateById(activation);
        }
    }

    private void invalidatePreviousApplication(DistRegionPromotionApplication previous,
                                                DistRegionPromotionApplication upgraded) {
        previous.setStatus(INVALIDATED);
        previous.setActiveKey(null);
        previous.setReservedStoreCount(0);
        previous.setDecisionReason("已升级为" + levelName(upgraded.getTargetLevel()) + "代理");
        previous.setUpgradedAt(LocalDateTime.now());
        previous.setUpdateBy(SecurityUtils.getUsername());
        applicationMapper.updateById(previous);
        appendLog(previous, APPROVED, INVALIDATED, "system", upgraded.getAgentUserId(),
            "原" + levelName(previous.getTargetLevel()) + "代理区域已释放并升级");
    }

    /**
     * 预创建申请对应的新代理账号。账号创建和申请状态更新分离，管理员仍需回到审核弹窗确认绑定。
     * 同一申请重复点击时通过申请行锁和 agent_user_id 幂等返回，不重复创建账号。
     */
    @Transactional(rollbackFor = Exception.class)
    public StoreAgentUpgradeAgentAccountVO createAgentAccount(Long applicationId, StoreAgentUpgradeAgentAccountDTO dto) {
        // 账号预创建与审批使用同一把区域锁，保证并发操作最终只有一个同级代理可以落地。
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(applicationId);
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许新增代理账号");
        }
        DistCompany company = companyService.getRequired(dto.getCompanyId());
        validateCompanyBinding(application, company);
        if (application.getUpgradeFromAgentUserId() != null) {
            DistUser existing = userService.getById(application.getUpgradeFromAgentUserId());
            if (existing == null || !isActiveAgent(existing)) {
                throw new ServiceException("升级来源代理账号不存在或已失效，请联系管理员核对");
            }
            return toAgentAccountVO(application, company, existing);
        }
        // 即使本申请已有预创建账号，也要排除自身后复核其它同级代理，防止并发绑定后直接幂等返回。
        ensureNoActiveAgent(application.getTargetLevel(), application.getProvinceName(),
            application.getCityName(), application.getDistrictName(), application.getAgentUserId());
        if (application.getAgentUserId() != null) {
            DistUser existing = userService.getById(application.getAgentUserId());
            if (existing != null) {
                validateAgentBinding(application, company, existing);
                return toAgentAccountVO(application, company, existing);
            }
        }
        DistUser applicant = userService.getById(application.getApplicantUserId());
        if (applicant == null || !StringUtils.hasText(applicant.getPhone())) {
            throw new ServiceException("申请人手机号不能为空，无法创建代理账号");
        }
        if (!StringUtils.hasText(applicant.getUsername())) {
            throw new ServiceException("申请门店账号名为空，请先完善门店账号信息后再创建代理账号");
        }
        // 申请行之外再按手机号和代理级别兜底查询一次，兼容历史上账号已落库但申请未回写的脏数据。
        DistUserRoleType roleType = roleType(application.getTargetLevel());
        DistUser pendingAgent = userService.getOne(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getPhone, applicant.getPhone())
            .eq(DistUser::getRoleType, roleType)
            .eq(DistUser::getJobStatus, "pending_contract")
            .orderByDesc(DistUser::getId).last("LIMIT 1"));
        if (pendingAgent != null) {
            DistCompany pendingCompany = pendingAgent.getCompanyId() == null ? null : companyService.getRequired(pendingAgent.getCompanyId());
            validateAgentBinding(application, pendingCompany, pendingAgent);
            application.setTargetCompanyId(pendingCompany.getId());
            application.setAgentUserId(pendingAgent.getId());
            application.setUpdateBy(SecurityUtils.getUsername());
            applicationMapper.updateById(application);
            return toAgentAccountVO(application, pendingCompany, pendingAgent);
        }
        RegionalAgentOrganizationService.ParentResolution parentResolution = resolveParent(company, application);
        DistUser parent = parentResolution.requireActualParent();
        DistUser agent = new DistUser();
        // 首次申请代理账号沿用申请门店的账号名；以后如需区分，可在组织成员档案中修改。
        // 账号登录仍以手机号和密码定位，不在创建时通过随机后缀改写用户可识别的账号名。
        agent.setUsername(applicant.getUsername().trim());
        agent.setRealName(StringUtils.hasText(applicant.getRealName()) ? applicant.getRealName() : applicant.getUsername());
        agent.setPhone(applicant.getPhone());
        agent.setRoleType(roleType);
        agent.setLevel(level(roleType));
        agent.setParentId(parent == null ? null : parent.getId());
        agent.setCompanyId(company.getId());
        agent.setStoreId(null);
        agent.setProvinceName(application.getProvinceName());
        agent.setCityName(application.getCityName());
        agent.setDistrictName(application.getDistrictName());
        // 首次代理在签约和门店设置密码前绝不能登录；密码字段不接受后台预设以避免绕过签约闭环。
        agent.setStatus(true);
        agent.setJobStatus("pending_contract");
        agent.setIsStoreEmployee(false);
        agent.setCreateBy(SecurityUtils.getUsername());
        // 该专用入口有意允许代理账号与来源门店复用手机号；普通 /dist-user 新增仍保持手机号唯一校验。
        if (!userService.save(agent) || agent.getId() == null) {
            throw new ServiceException("创建代理账号失败");
        }
        promotionCodeService.assignAgentCodeIfMissing(agent.getId());
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        agent = userService.getById(agent.getId());
        application.setTargetCompanyId(company.getId());
        application.setAgentUserId(agent.getId());
        application.setUpdateBy(SecurityUtils.getUsername());
        applicationMapper.updateById(application);
        appendLog(application, PENDING, PENDING, "admin", currentOperatorId(), "已创建代理账号，等待审核绑定");
        return toAgentAccountVO(application, company, agent);
    }

    private StoreAgentUpgradeAgentAccountVO toAgentAccountVO(DistRegionPromotionApplication application,
                                                              DistCompany company, DistUser agent) {
        StoreAgentUpgradeAgentAccountVO result = new StoreAgentUpgradeAgentAccountVO();
        RegionalAgentOrganizationService.ParentResolution resolution = resolveParent(company, application);
        result.setApplicationId(application.getId());
        result.setUserId(agent.getId());
        result.setUsername(agent.getUsername());
        result.setRealName(agent.getRealName());
        result.setPhone(agent.getPhone());
        result.setRoleType(agent.getRoleType() == null ? null : agent.getRoleType().getCode());
        result.setLevel(agent.getLevel() == null ? null : agent.getLevel().getCode());
        result.setCompanyId(company.getId());
        result.setCompanyName(company.getCompanyName());
        result.setParentId(agent.getParentId());
        result.setParentName(agent.getParentId() == null ? null : displayName(userService.getById(agent.getParentId())));
        DistUser parent = agent.getParentId() == null ? null : userService.getById(agent.getParentId());
        result.setParentSource(resolution.getSource());
        result.setParentFallback(resolution.isFallback());
        result.setRebindPending(result.getParentFallback());
        result.setExpectedParent(resolution.getExpectedParent());
        result.setActualParent(resolution.getActualParent());
        result.setParentResolutionState(resolution.getResolutionState());
        result.setOrganizationChain(resolution.getOrganizationChain());
        result.setActivationStatus(Boolean.TRUE.equals(agent.getStatus()) ? "pending_contract" : "available");
        result.setAgentSource(application.getUpgradeFromAgentUserId() != null ? "upgrade_reuse" : "pre_created");
        return result;
    }

    /** 审批只登记资格来源，不改变代理合同开通状态；后续签约仍由原开通状态机负责。 */
    private void recordQualificationSource(DistUser agent, DistCompany company,
                                           DistRegionPromotionApplication application) {
        DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
        if (activation == null) {
            activation = new DistAgentActivation();
            activation.setUserId(agent.getId());
            activation.setCompanyId(company.getId());
            activation.setAgentLevel(company.getCompanyType());
            activation.setActivationStatus(AgentActivationService.PREPARING);
            activation.setVersion(0);
            activation.setCreateBy(CONTRACT_SIGNED_AUDIT_OPERATOR);
        }
        activation.setCompanyId(company.getId());
        activation.setAgentLevel(company.getCompanyType());
        // 人工开通已有明确来源时保留原审计事实；待开通或无来源记录才绑定本次兑换申请。
        if (!StringUtils.hasText(activation.getQualificationSourceType())) {
            activation.setQualificationSourceType("referral_redemption");
            activation.setQualificationSourceId(application.getId());
        }
        activation.setUpdateBy(CONTRACT_SIGNED_AUDIT_OPERATOR);
        if (activation.getId() == null) {
            activationMapper.insert(activation);
        } else {
            activationMapper.updateById(activation);
        }
    }

    /** 企宗电子签已确认签署后的唯一生效入口；合同回调重复到达时保持幂等。 */
    @Transactional(rollbackFor = Exception.class)
    public void completeContractSigning(DistContractSignRecord contract) {
        if (contract == null || contract.getBizId() == null || contract.getId() == null
            || contract.getContractStatus() != ContractStatus.SIGNED) return;
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(contract.getBizId());
        if (!APPROVED.equals(application.getStatus()) || !Objects.equals(application.getContractRecordId(), contract.getId())) {
            return;
        }
        if (EFFECTIVE.equals(application.getQualificationStatus()) || SIGNED_PENDING_PASSWORD.equals(application.getQualificationStatus())) {
            return;
        }
        DistUser agent = userService.getById(application.getAgentUserId());
        DistCompany company = application.getTargetCompanyId() == null ? null : companyService.getRequired(application.getTargetCompanyId());
        if (agent == null || company == null) throw new ServiceException("区域资格申请缺少代理账号或分公司主体");
        boolean upgrade = application.getUpgradeFromAgentUserId() != null;
        if (upgrade) {
            upgradeAgentAccount(application, company, agent);
            DistRegionPromotionApplication previous = application.getUpgradeFromApplicationId() == null ? null
                : requireApplicationForUpdate(application.getUpgradeFromApplicationId());
            if (previous != null && APPROVED.equals(previous.getStatus())) invalidatePreviousApplication(previous, application);
        }
        recordQualificationSource(agent, company, application);
        DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
        if (activation != null) {
            activation.setContractRecordId(contract.getId());
            activation.setCompanyId(company.getId());
            activation.setAgentLevel(application.getTargetLevel());
            activation.setQualificationSourceType("referral_redemption");
            activation.setQualificationSourceId(application.getId());
            activation.setActivationStatus(upgrade ? AgentActivationService.EFFECTIVE : AgentActivationService.PENDING_PASSWORD);
            activation.setActivatedAt(upgrade ? LocalDateTime.now() : null);
            activationMapper.updateById(activation);
        }
        if (!upgrade) {
            agent.setStatus(true);
            agent.setJobStatus("pending_password");
            agent.setUpdateBy("contract-signed");
            if (!userService.updateById(agent)) throw new ServiceException("更新代理待开通状态失败");
        }
        application.setContractStatus(ContractStatus.SIGNED.getCode());
        application.setContractSignedAt(contract.getSignedAt() == null ? LocalDateTime.now() : contract.getSignedAt());
        application.setContractFailureReason(null);
        application.setQualificationStatus(upgrade ? EFFECTIVE : SIGNED_PENDING_PASSWORD);
        if (upgrade) application.setAccountActivatedAt(LocalDateTime.now());
        application.setUpdateBy("contract-signed");
        applicationMapper.updateById(application);
        // 账号层级、激活记录和申请资格全部落定后，再刷新直属上级、组织闭包及门店归属，
        // 使组织树读取到完整一致的签署后状态。
        if (upgrade) {
            regionalAgentOrganizationService.refreshRegionalAgentParents();
        }
        appendLog(application, APPROVED, APPROVED, "system", agent.getId(), upgrade
            ? "升级经营协议已签署，代理资格已切换生效" : "经营协议已签署，等待原申请门店设置代理登录密码");
    }

    /** 合同生成后绑定申请并进入待签；重复准备不得回退签署中、失败或已完成状态。 */
    @Transactional(rollbackFor = Exception.class)
    public void markContractPrepared(Long applicationId, Long contractRecordId) {
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(applicationId);
        if (!APPROVED.equals(application.getStatus())) {
            throw new ServiceException("资格申请尚未审核通过，暂不能生成经营协议");
        }
        if (contractRecordId == null) {
            throw new ServiceException("区域经营协议生成失败");
        }
        if (Objects.equals(application.getContractRecordId(), contractRecordId)
            && List.of(APPROVED_PENDING_SIGN, SIGNING, SIGN_FAILED, SIGNED_PENDING_PASSWORD, EFFECTIVE)
                .contains(qualificationStatus(application))) {
            return;
        }
        application.setContractRecordId(contractRecordId);
        application.setContractStatus(ContractStatus.PENDING_SIGN.getCode());
        application.setQualificationStatus(APPROVED_PENDING_SIGN);
        application.setContractFailureReason(null);
        application.setUpdateBy("contract-prepared");
        if (applicationMapper.updateById(application) != 1) {
            throw new ServiceException("关联区域经营协议失败");
        }
        appendLog(application, APPROVED, APPROVED, "system", null, "已生成区域经营协议，等待签署");
    }

    /**
     * 重建尚未发起企宗流程的合同前，显式解除申请与旧合同的绑定。
     * 调用方的合同作废、解绑和新合同生成共用同一事务，任一步失败都会整体回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public void clearUnstartedContractBinding(Long applicationId, Long contractRecordId) {
        if (contractRecordId == null) {
            return;
        }
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(applicationId);
        if (!Objects.equals(application.getContractRecordId(), contractRecordId)) {
            return;
        }
        int updated = applicationMapper.update(null, new LambdaUpdateWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getId, applicationId)
            .eq(DistRegionPromotionApplication::getContractRecordId, contractRecordId)
            .set(DistRegionPromotionApplication::getContractRecordId, null)
            .set(DistRegionPromotionApplication::getContractStatus, null)
            .set(DistRegionPromotionApplication::getContractFailureReason, null)
            .set(DistRegionPromotionApplication::getUpdateBy, "contract-auto-rebuild"));
        if (updated != 1) {
            throw new ServiceException("解除旧区域经营协议绑定失败");
        }
        application.setContractRecordId(null);
        application.setContractStatus(null);
        appendLog(application, APPROVED, APPROVED, "system", null,
            "旧经营协议冻结快照不完整，已自动解除绑定并重新生成");
    }

    /** 签署地址成功创建后更新申请维度的展示状态，不影响已有升级账号的旧权限。 */
    @Transactional(rollbackFor = Exception.class)
    public void markContractSigning(Long applicationId, Long contractRecordId) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (APPROVED.equals(application.getStatus()) && Objects.equals(application.getContractRecordId(), contractRecordId)
            && APPROVED_PENDING_SIGN.equals(qualificationStatus(application))) {
            application.setQualificationStatus(SIGNING);
            application.setContractStatus("signing");
            application.setUpdateBy("contract-signing");
            applicationMapper.updateById(application);
        }
    }

    /**
     * 企宗明确返回拒签、过期、撤销等终态时，将资格申请同步为人工恢复状态。
     * 该更新只允许命中当前绑定的待签合同，避免迟到失败回调覆盖已经完成的新合同。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markContractSignFailed(Long applicationId, Long contractRecordId,
                                       String contractStatus, String reason) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!APPROVED.equals(application.getStatus())
            || !Objects.equals(application.getContractRecordId(), contractRecordId)
            || !List.of(APPROVED_PENDING_SIGN, SIGNING, SIGN_FAILED).contains(qualificationStatus(application))) {
            return;
        }
        String failureReason = StringUtils.hasText(reason) ? reason.trim() : "企宗电子签流程未完成，请联系平台处理";
        int updated = applicationMapper.update(null, new LambdaUpdateWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getId, applicationId)
            .eq(DistRegionPromotionApplication::getContractRecordId, contractRecordId)
            .in(DistRegionPromotionApplication::getQualificationStatus,
                List.of(APPROVED_PENDING_SIGN, SIGNING, SIGN_FAILED))
            .set(DistRegionPromotionApplication::getQualificationStatus, SIGN_FAILED)
            .set(DistRegionPromotionApplication::getContractStatus, contractStatus)
            .set(DistRegionPromotionApplication::getContractFailureReason, failureReason)
            .set(DistRegionPromotionApplication::getUpdateBy, "contract-sign-failed")
            .set(DistRegionPromotionApplication::getUpdateTime, new Date()));
        if (updated == 1 && !SIGN_FAILED.equals(qualificationStatus(application))) {
            appendLog(application, APPROVED, APPROVED, "system", null, failureReason);
        }
    }

    /**
     * 后台确认企宗旧流程已撤销后解除合同绑定。申请资格和已兑换门店事实保持不变，
     * 随后的合同服务会在同一事务中生成新合同，因此不会向用户暴露无合同的中间状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public void resetContractForAdminRebuild(Long applicationId, Long contractRecordId,
                                             Long operatorId, String reason) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!APPROVED.equals(application.getStatus())) {
            throw new ServiceException("只有审核通过的区域资格申请可以重建经营协议");
        }
        if (!Objects.equals(application.getContractRecordId(), contractRecordId)) {
            throw new ServiceException("区域资格申请已绑定其他合同，请刷新后重试");
        }
        int updated = applicationMapper.update(null, new LambdaUpdateWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getId, applicationId)
            .eq(DistRegionPromotionApplication::getContractRecordId, contractRecordId)
            .set(DistRegionPromotionApplication::getContractRecordId, null)
            .set(DistRegionPromotionApplication::getContractStatus, null)
            .set(DistRegionPromotionApplication::getQualificationStatus, APPROVED_PENDING_SIGN)
            .set(DistRegionPromotionApplication::getContractFailureReason, null)
            .set(DistRegionPromotionApplication::getUpdateBy, "contract-admin-rebuild")
            .set(DistRegionPromotionApplication::getUpdateTime, new Date()));
        if (updated != 1) {
            throw new ServiceException("解除旧区域经营协议绑定失败");
        }
        application.setContractRecordId(null);
        application.setContractStatus(null);
        application.setQualificationStatus(APPROVED_PENDING_SIGN);
        application.setContractFailureReason(null);
        appendLog(application, APPROVED, APPROVED, "admin", operatorId,
            "后台重建区域经营协议：" + reason.trim());
    }

    /** 仅原申请门店可在协议签成后设置首次代理密码并正式启用账号。 */
    @Transactional(rollbackFor = Exception.class)
    public void setupPasswordByStore(Long storeUserId, Long applicationId, RegionPromotionPasswordSetupDTO dto) {
        if (dto == null || !Objects.equals(dto.getPassword(), dto.getConfirmPassword())) {
            throw new ServiceException("两次输入的密码不一致");
        }
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!Objects.equals(application.getApplicantUserId(), storeUserId)) throw new ServiceException("无权设置该代理账号密码");
        if (application.getUpgradeFromAgentUserId() != null) throw new ServiceException("升级代理沿用原登录密码，无需重复设置");
        if (!SIGNED_PENDING_PASSWORD.equals(qualificationStatus(application))) {
            throw new ServiceException("经营协议尚未签署完成，暂不能设置代理账号密码");
        }
        DistUser agent = application.getAgentUserId() == null ? null : userService.getById(application.getAgentUserId());
        if (agent == null) throw new ServiceException("代理账号不存在");
        userService.setInitialAppPassword(agent.getId(), dto.getPassword());
        agent.setStatus(false);
        agent.setJobStatus("active");
        agent.setUpdateBy("store-region-promotion-password-setup");
        if (!userService.updateById(agent)) throw new ServiceException("启用代理账号失败");
        DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
        if (activation != null) {
            activation.setActivationStatus(AgentActivationService.EFFECTIVE);
            activation.setActivatedAt(LocalDateTime.now());
            activation.setUpdateBy("store-region-promotion-password-setup");
            activationMapper.updateById(activation);
        }
        application.setPasswordSetupAt(LocalDateTime.now());
        application.setAccountActivatedAt(LocalDateTime.now());
        application.setQualificationStatus(EFFECTIVE);
        application.setUpdateBy("store-region-promotion-password-setup");
        applicationMapper.updateById(application);
        appendLog(application, APPROVED, APPROVED, "store", storeUserId, "原申请门店已设置代理登录密码，代理账号正式启用");
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long applicationId, String reason) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许驳回");
        }
        releaseReserved(application);
        application.setDecisionReason(trim(reason));
        transition(application, REJECTED, currentOperatorId(), "admin", reason);
    }

    public DistRegionPromotionApplication requireApplication(Long id) {
        DistRegionPromotionApplication application = getById(id);
        if (application == null) {
            throw new ServiceException("资格申请不存在");
        }
        return application;
    }

    /** 审批、撤销和驳回必须在事务内锁定申请，避免并发操作互相消费或释放名额。 */
    private DistRegionPromotionApplication requireApplicationForUpdate(Long id) {
        DistRegionPromotionApplication application = applicationMapper.selectOne(
            new LambdaQueryWrapper<DistRegionPromotionApplication>()
                .eq(DistRegionPromotionApplication::getId, id)
                .last("FOR UPDATE"));
        if (application == null) {
            throw new ServiceException("资格申请不存在");
        }
        return application;
    }

    /**
     * 审核和预创建账号的统一加锁入口。
     *
     * <p>不能先锁当前申请再锁区域内其它申请，否则并发审核不同申请时会出现锁顺序相反的死锁。
     * 先读取不可变的区域字段并按区域锁定申请集合，再锁当前申请，所有事务都遵循同一顺序。</p>
     */
    private DistRegionPromotionApplication requireRegionalApplicationForUpdate(Long id) {
        DistRegionPromotionApplication snapshot = requireApplication(id);
        lockStoreApplications(snapshot.getSourceStoreId());
        lockAreaApplications(snapshot.getTargetLevel(), snapshot.getProvinceName(),
            snapshot.getCityName(), snapshot.getDistrictName());
        return requireApplicationForUpdate(id);
    }

    /** 锁定同一门店的有效申请，串行化低级代理到高级代理的账号迁移。 */
    private void lockStoreApplications(Long storeId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive() || storeId == null) return;
        applicationMapper.selectList(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getSourceStoreId, storeId)
            .in(DistRegionPromotionApplication::getStatus, List.of(PENDING, APPROVED))
            .orderByAsc(DistRegionPromotionApplication::getId)
            .last("FOR UPDATE"));
    }

    public List<DistRegionPromotionApplication> listApplications(String status, String targetLevel) {
        return applicationMapper.selectList(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(StringUtils.hasText(status), DistRegionPromotionApplication::getStatus, status)
            .eq(StringUtils.hasText(targetLevel), DistRegionPromotionApplication::getTargetLevel, targetLevel)
            .orderByDesc(DistRegionPromotionApplication::getId));
    }

    /** 后台区域推广台账先在数据库分页，再转换当前页记录，避免全量读取后才分页。 */
    public IPage<StoreAgentUpgradeApplicationVO> listApplicationOverviews(String status, String targetLevel,
                                                                           Integer pageNum, Integer pageSize) {
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        Page<DistRegionPromotionApplication> applicationPage = applicationMapper.selectPage(
            new Page<>(current, size),
            new LambdaQueryWrapper<DistRegionPromotionApplication>()
                .eq(StringUtils.hasText(status), DistRegionPromotionApplication::getStatus, status)
                .eq(StringUtils.hasText(targetLevel), DistRegionPromotionApplication::getTargetLevel, targetLevel)
                .orderByDesc(DistRegionPromotionApplication::getId));
        return applicationPage.convert(this::toStoreAgentUpgradeVO);
    }

    /**
     * 门店升级代理后台台账统一读取区域公司资格申请，避免两张申请表造成前后台数据分裂。
     * 申请量较小且需要补充门店、申请人和主体名称，先按业务事实过滤后分页，保持现有接口兼容。
     */
    public IPage<StoreAgentUpgradeApplicationVO> listStoreAgentUpgradeApplications(StoreAgentUpgradeApplicationQueryDTO query) {
        StoreAgentUpgradeApplicationQueryDTO effective = query == null ? new StoreAgentUpgradeApplicationQueryDTO() : query;
        List<StoreAgentUpgradeApplicationVO> rows = listApplications(effective.getStatus(), effective.getTargetLevel()).stream()
            .map(this::toStoreAgentUpgradeVO)
            .filter(row -> matchesStoreAgentQuery(row, effective))
            .toList();
        long pageNum = effective.getPageNum() == null || effective.getPageNum() < 1 ? 1 : effective.getPageNum();
        long pageSize = effective.getPageSize() == null ? 20 : Math.max(1, Math.min(100, effective.getPageSize()));
        int from = (int) Math.min((pageNum - 1) * pageSize, rows.size());
        int to = (int) Math.min(from + pageSize, rows.size());
        Page<StoreAgentUpgradeApplicationVO> result = new Page<>(pageNum, pageSize, rows.size());
        result.setRecords(rows.subList(from, to));
        return result;
    }

    /** 返回后台详情及处理日志，详情和列表使用同一申请主键。 */
    public Map<String, Object> storeAgentUpgradeDetail(Long applicationId) {
        DistRegionPromotionApplication application = requireApplication(applicationId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("application", toStoreAgentUpgradeVO(application));
        result.put("logs", logMapper.selectList(new LambdaQueryWrapper<DistRegionPromotionApplicationLog>()
            .eq(DistRegionPromotionApplicationLog::getApplicationId, applicationId)
            .orderByDesc(DistRegionPromotionApplicationLog::getId)));
        return result;
    }

    private StoreAgentUpgradeApplicationVO toStoreAgentUpgradeVO(DistRegionPromotionApplication application) {
        StoreAgentUpgradeApplicationVO row = new StoreAgentUpgradeApplicationVO();
        row.setId(application.getId());
        row.setSourceType("region_promotion");
        row.setSourceStoreId(application.getSourceStoreId());
        row.setApplicantUserId(application.getApplicantUserId());
        row.setTargetLevel(application.getTargetLevel());
        row.setProvinceName(application.getProvinceName());
        row.setCityName(application.getCityName());
        row.setDistrictName(application.getDistrictName());
        row.setThresholdStoreCount(application.getThresholdStoreCount());
        row.setReservedStoreCount(application.getReservedStoreCount());
        row.setRuleVersion(application.getRuleVersion());
        row.setStatus(application.getStatus());
        Map<String, Object> ruleSnapshot = ruleSnapshot(application.getRuleVersion(), application.getTargetLevel(),
            application.getThresholdStoreCount());
        Map<String, Object> progress = applicationProgress(application);
        row.setRuleSnapshot(ruleSnapshot);
        row.setProgress(progress);
        row.setCurrentEligibleStoreCount(numberValue(progress.get("currentEligibleCount")));
        row.setConsumedStoreCount(numberValue(progress.get("consumedCount")));
        row.setReleasedStoreCount(numberValue(progress.get("releasedCount")));
        row.setProgressText(String.valueOf(progress.get("displayText")));
        row.setTargetCompanyId(application.getTargetCompanyId());
        row.setExpectedCompanyType(application.getTargetLevel());
        row.setAgentUserId(application.getAgentUserId());
        row.setUpgradeFromAgentUserId(application.getUpgradeFromAgentUserId());
        row.setUpgradeFromLevel(application.getUpgradeFromLevel());
        row.setUpgradeFromApplicationId(application.getUpgradeFromApplicationId());
        row.setUpgradedAt(application.getUpgradedAt());
        row.setSubmittedAt(application.getSubmittedAt());
        row.setApprovedAt(application.getApprovedAt());
        row.setRejectedAt(application.getRejectedAt());
        row.setCancelledAt(application.getCancelledAt());
        row.setDecisionReason(application.getDecisionReason());
        DistStore store = application.getSourceStoreId() == null ? null : storeService.getById(application.getSourceStoreId());
        DistUser applicant = application.getApplicantUserId() == null ? null : userService.getById(application.getApplicantUserId());
        DistUser agent = application.getAgentUserId() == null ? null : userService.getById(application.getAgentUserId());
        row.setStoreName(store == null ? null : store.getStoreName());
        row.setApplicantName(applicant == null ? null : (StringUtils.hasText(applicant.getRealName()) ? applicant.getRealName() : applicant.getUsername()));
        row.setApplicantUsername(applicant == null ? null : applicant.getUsername());
        row.setApplicantPhone(applicant == null ? null : applicant.getPhone());
        row.setAgentName(agent == null ? null : (StringUtils.hasText(agent.getRealName()) ? agent.getRealName() : agent.getUsername()));
        row.setAgentPhone(agent == null ? null : agent.getPhone());
        row.setAgentUsername(agent == null ? null : agent.getUsername());
        if (agent != null) {
            row.setParentUserId(agent.getParentId());
            DistUser parent = agent.getParentId() == null ? null : userService.getById(agent.getParentId());
            row.setParentUserName(displayName(parent));
            DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
                .eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
            row.setActivationStatus(activation == null ? null : activation.getActivationStatus());
            row.setPasswordSetupStatus(StringUtils.hasText(agent.getPassword()) ? "completed" : "pending");
        }
        DistCompany boundCompany = findCompany(application.getTargetCompanyId());
        if (boundCompany != null) {
            row.setTargetCompanyName(boundCompany.getCompanyName());
            row.setTargetCompanyType(boundCompany.getCompanyType());
        }
        if (isValidBinding(application, boundCompany)) {
            row.setBindingStatus("valid");
            row.setBindingMessage("主体级别与申请区域一致");
        } else {
            boolean signing = SIGNING.equals(application.getQualificationStatus())
                || SIGNED_PENDING_PASSWORD.equals(application.getQualificationStatus())
                || EFFECTIVE.equals(application.getQualificationStatus())
                || ContractStatus.SIGNED.getCode().equals(application.getContractStatus());
            row.setBindingStatus(signing ? "manual_review" : "pending_auto_repair");
            row.setBindingMessage(signing ? "电子签流程可能已发起，需核查后人工处理"
                : "绑定主体不存在、停用或级别/区域不符；签约前将按唯一有效主体尝试修复");
        }
        return row;
    }

    private boolean matchesStoreAgentQuery(StoreAgentUpgradeApplicationVO row, StoreAgentUpgradeApplicationQueryDTO query) {
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            boolean matched = contains(row.getStoreName(), keyword) || contains(row.getApplicantName(), keyword)
                || contains(row.getApplicantPhone(), keyword) || contains(String.valueOf(row.getSourceStoreId()), keyword);
            if (!matched) return false;
        }
        return (!StringUtils.hasText(query.getProvinceName()) || query.getProvinceName().trim().equals(row.getProvinceName()))
            && (!StringUtils.hasText(query.getCityName()) || query.getCityName().trim().equals(row.getCityName()))
            && (!StringUtils.hasText(query.getDistrictName()) || query.getDistrictName().trim().equals(row.getDistrictName()));
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    /**
     * 将内部规则编号转换为页面可读的三级门槛。历史数据仍只有 rule_version，
     * 因此解析失败时保留原始编号并明确标记为历史规则，不能凭空补写数量。
     */
    private Map<String, Object> ruleSnapshot(String version, String targetLevel, Integer targetThreshold) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ruleVersion", version);
        Integer district = null;
        Integer city = null;
        Integer province = null;
        if (StringUtils.hasText(version)) {
            String[] parts = version.split("-");
            if (parts.length == 5 && "REGION".equalsIgnoreCase(parts[0])
                && "PROMOTION".equalsIgnoreCase(parts[1])) {
                district = positiveInteger(parts[2]);
                city = positiveInteger(parts[3]);
                province = positiveInteger(parts[4]);
            }
        }
        result.put("districtThreshold", district);
        result.put("cityThreshold", city);
        result.put("provinceThreshold", province);
        result.put("targetLevel", targetLevel);
        result.put("targetThreshold", targetThreshold);
        if (district == null || city == null || province == null) {
            result.put("displayText", "历史规则版本：" + (StringUtils.hasText(version) ? version : "未记录"));
            result.put("targetText", levelName(targetLevel) + "资格，门槛以申请记录为准（" + safeCount(targetThreshold) + " 家）");
        } else {
            result.put("displayText", "区县 " + district + " 家 · 市级 " + city + " 家 · 省级 " + province + " 家");
            result.put("targetText", levelName(targetLevel) + "资格，需要 " + safeCount(targetThreshold) + " 家");
        }
        return result;
    }

    /** 计算申请当前所处状态的数量，避免把“当前预占数”误当成历史达标数。 */
    private Map<String, Object> applicationProgress(DistRegionPromotionApplication application) {
        int required = safeCount(application.getThresholdStoreCount());
        int reserved = Math.max(0, safeCount(application.getReservedStoreCount()));
        int consumed = (int) Math.min(Integer.MAX_VALUE, referralRecordService.count(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getPromotionConsumedApplicationId, application.getId())));
        int currentEligible = countCurrentEligibleRecords(application);
        boolean releasedStatus = List.of(REJECTED, CANCELLED, INVALIDATED).contains(application.getStatus());
        int released = releasedStatus ? Math.max(0, required - reserved - consumed) : 0;
        String displayText;
        if (PENDING.equals(application.getStatus())) {
            displayText = "已锁定 " + reserved + " / " + required + " 家";
        } else if (APPROVED.equals(application.getStatus())) {
            displayText = "已兑换 " + consumed + " / " + required + " 家";
        } else if (releasedStatus) {
            displayText = "已释放 " + released + " / " + required + " 家";
        } else {
            displayText = "当前可用 " + currentEligible + " 家，需 " + required + " 家";
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requiredCount", required);
        result.put("currentEligibleCount", currentEligible);
        result.put("reservedCount", reserved);
        result.put("consumedCount", consumed);
        result.put("releasedCount", released);
        result.put("displayText", displayText);
        return result;
    }

    private int countCurrentEligibleRecords(DistRegionPromotionApplication application) {
        if (application == null || application.getSourceStoreId() == null) return 0;
        return validUnconsumedRecords(application.getSourceStoreId()).size();
    }

    private Integer positiveInteger(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private int safeCount(Integer value) {
        return value == null ? 0 : Math.max(0, value);
    }

    private int numberValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    /** 返回审批抽屉所需的同区域公司和自动绑定上级预览。 */
    public Map<String, Object> bindingOptions(Long applicationId) {
        DistRegionPromotionApplication application = requireApplication(applicationId);
        List<Map<String, Object>> companies = new java.util.ArrayList<>();
        Set<String> occupiedAreas = activeAgentAreaKeys(application.getTargetLevel(), application.getAgentUserId());
        List<com.ruoyi.server.entity.vo.DistCompanyOptionVO> activeOptions = companyService.listOptions(application.getTargetLevel());
        if (activeOptions == null) activeOptions = List.of();
        List<DistCompany> snapshots;
        try {
            snapshots = companyService.listBindingCandidates(application.getTargetLevel());
        } catch (RuntimeException ignored) {
            // 兼容旧实现和测试替身；可用主体仍以 listOptions 为准。
            snapshots = List.of();
        }
        if (snapshots == null) snapshots = List.of();
        final List<DistCompany> candidateSnapshots = snapshots;
        activeOptions.stream()
            .filter(item -> Objects.equals(trim(item.getProvinceName()), trim(application.getProvinceName()))
                && ((!CITY.equals(application.getTargetLevel()) && !DISTRICT.equals(application.getTargetLevel()))
                    || Objects.equals(trim(item.getCityName()), trim(application.getCityName())))
                && (!DISTRICT.equals(application.getTargetLevel()) || Objects.equals(trim(item.getDistrictName()), trim(application.getDistrictName()))))
             .filter(item -> application.getTargetCompanyId() != null
                 && Objects.equals(application.getTargetCompanyId(), item.getId())
                 || !occupiedAreas.contains(areaKey(application.getTargetLevel(), item.getProvinceName(),
                 item.getCityName(), item.getDistrictName())))
            .forEach(item -> {
                Map<String, Object> option = optionMap(item.getId(), item.getLabel(), item.getCompanyName(), null);
                try {
                    DistCompany company = companyService.getRequired(item.getId());
                    option.put("status", company.getStatus());
                    option.put("qizongStatus", company.getQizongStatus());
                    option.put("configurationReady", isCompanyReadyForApproval(company));
                    option.put("provinceName", company.getProvinceName());
                    option.put("cityName", company.getCityName());
                    option.put("districtName", company.getDistrictName());
                    RegionalAgentOrganizationService.ParentResolution resolution = resolveParent(company, application);
                    DistUser parent = resolution.getParent();
                    option.put("expectedParent", resolution.getExpectedParent());
                    option.put("actualParent", resolution.getActualParent());
                    option.put("parentResolutionState", resolution.getResolutionState());
                    option.put("organizationChain", resolution.getOrganizationChain());
                    option.put("parentSource", resolution.getSource());
                    option.put("parentFallback", resolution.isFallback());
                    option.put("rebindPending", resolution.isFallback());
                    if (parent != null) {
                        option.put("parentUserId", parent.getId());
                        option.put("parentUserName", displayName(parent));
                        option.put("parentRoleName", parent.getRoleType().getMessage());
                    } else if (RegionalAgentOrganizationService.DATA_CONFLICT.equals(resolution.getResolutionState())) {
                        option.put("parentError", "直属上级区域存在重复主体或代理账号，请先完成数据核对");
                    } else {
                        option.put("parentError", "请先配置可用的集团主公司账号");
                    }
                } catch (ServiceException exception) {
                    option.put("parentError", exception.getMessage());
                }
                companies.add(option);
            });
        DistUserRoleType roleType = roleType(application.getTargetLevel());
        // 已创建但尚未签约的首次代理账号处于 status=true/pending_contract，不能按“已启用账号”查询，
        // 但它必须在审批下拉中可选。查询时纳入待签约账号，后续仍由 validateAgentBinding 做主体、层级和区域校验。
        DistUser applicant = userService.getById(application.getApplicantUserId());
        List<DistUser> candidateAgents = new java.util.ArrayList<>(userService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getRoleType, roleType)
            .and(query -> query.eq(DistUser::getStatus, false)
                .or(or -> or.eq(DistUser::getStatus, true)
                    .eq(DistUser::getJobStatus, "pending_contract")
                    .eq(applicant != null && StringUtils.hasText(applicant.getPhone()), DistUser::getPhone,
                        applicant == null ? null : applicant.getPhone())))));
        if (application.getAgentUserId() != null) {
            // 申请预创建账号在签约前处于禁用状态，普通“有效账号”查询不会返回它。
            // 审批绑定校验允许当前申请已绑定的待签约账号，因此选项也必须回显同一账号。
            DistUser boundAgent = userService.getById(application.getAgentUserId());
            if (boundAgent != null && candidateAgents.stream()
                .noneMatch(item -> Objects.equals(item.getId(), boundAgent.getId()))) {
                candidateAgents.add(boundAgent);
            }
        }
        List<Map<String, Object>> agents = candidateAgents.stream()
            .filter(agent -> {
                if (!Objects.equals(trim(application.getProvinceName()), trim(agent.getProvinceName()))) return false;
                if (CITY.equals(application.getTargetLevel()) || DISTRICT.equals(application.getTargetLevel())) {
                    return Objects.equals(trim(application.getCityName()), trim(agent.getCityName()));
                }
                return true;
            })
            .filter(agent -> !DISTRICT.equals(application.getTargetLevel())
                || Objects.equals(trim(application.getDistrictName()), trim(agent.getDistrictName())))
            .filter(agent -> {
                try {
                    DistCompany company = companyService.getRequired(agent.getCompanyId());
                    validateCompanyBinding(application, company);
                    validateAgentBinding(application, company, agent);
                     return Objects.equals(application.getAgentUserId(), agent.getId())
                         || !occupiedAreas.contains(areaKey(application.getTargetLevel(), company.getProvinceName(),
                         company.getCityName(), company.getDistrictName()));
                } catch (ServiceException ignored) {
                    return false;
                }
            })
            .map(agent -> {
                Map<String, Object> option = optionMap(agent.getId(), displayName(agent), null, agent.getCompanyId());
                option.put("phone", agent.getPhone());
                option.put("status", agent.getStatus());
                option.put("jobStatus", agent.getJobStatus());
                option.put("provinceName", agent.getProvinceName());
                option.put("cityName", agent.getCityName());
                option.put("districtName", agent.getDistrictName());
                option.put("parentUserId", agent.getParentId());
                option.put("parentUserName", agent.getParentId() == null ? null : displayName(userService.getById(agent.getParentId())));
                return option;
            }).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("companies", companies);
        result.put("agents", agents);
        result.put("applicationStatus", application.getStatus());
        result.put("applicationVersion", application.getUpdateTime() == null ? null : application.getUpdateTime().getTime());
        result.put("canApprove", PENDING.equals(application.getStatus()) && application.getAgentUserId() != null);
        result.put("canCreateAgent", PENDING.equals(application.getStatus()) && application.getAgentUserId() == null);
        if (application.getAgentUserId() == null) {
            // 兼容“账号已创建后申请绑定被清空”的历史数据：按申请人手机号找回唯一待签约账号，
            // 由前端自动回显，审批时再通过同一套绑定校验完成关联。
            Map<String, Object> preCreated = agents.stream()
                .filter(item -> "pending_contract".equalsIgnoreCase(String.valueOf(item.get("jobStatus"))))
                .findFirst().orElse(null);
            result.put("preCreatedAgent", preCreated);
        }
        if (application.getAgentUserId() != null) {
            DistUser bound = userService.getById(application.getAgentUserId());
            if (bound != null) {
                DistCompany boundCompany = bound.getCompanyId() == null ? null : companyService.getRequired(bound.getCompanyId());
                Map<String, Object> boundAgent = optionMap(bound.getId(), displayName(bound), null, bound.getCompanyId());
                boundAgent.put("phone", bound.getPhone());
                boundAgent.put("status", bound.getStatus());
                boundAgent.put("jobStatus", bound.getJobStatus());
                boundAgent.put("agentSource", application.getUpgradeFromAgentUserId() != null ? "upgrade_reuse" : "pre_created");
                result.put("boundAgent", boundAgent);
                result.put("preCreatedAgent", "pending_contract".equalsIgnoreCase(bound.getJobStatus()) ? boundAgent : null);
                result.put("agentSource", application.getUpgradeFromAgentUserId() != null ? "upgrade_reuse" : "pre_created");
                if (boundCompany != null) result.put("boundCompanyId", boundCompany.getId());
            }
        }
        if (application.getUpgradeFromAgentUserId() != null) {
            DistUser upgradeAgent = userService.getById(application.getUpgradeFromAgentUserId());
            if (upgradeAgent != null) {
                Map<String, Object> existing = optionMap(upgradeAgent.getId(), displayName(upgradeAgent), null,
                    upgradeAgent.getCompanyId());
                existing.put("phone", upgradeAgent.getPhone());
                existing.put("upgrade", true);
                existing.put("upgradeFromLevel", application.getUpgradeFromLevel());
                result.put("upgradeAgent", existing);
            }
        }
        Map<String, Object> parentPreview = null;
        if (companies.size() == 1) {
            Map<String, Object> selected = companies.get(0);
            if (selected.get("parentUserId") != null) {
                parentPreview = new LinkedHashMap<>();
                parentPreview.put("userId", selected.get("parentUserId"));
                parentPreview.put("userName", selected.get("parentUserName"));
                parentPreview.put("roleName", selected.get("parentRoleName"));
                parentPreview.put("source", selected.get("parentSource"));
                parentPreview.put("fallback", selected.get("parentFallback"));
                parentPreview.put("expectedParent", selected.get("expectedParent"));
                parentPreview.put("actualParent", selected.get("actualParent"));
                parentPreview.put("parentResolutionState", selected.get("parentResolutionState"));
                parentPreview.put("organizationChain", selected.get("organizationChain"));
            }
        }
        result.put("parentPreview", parentPreview);
        Map<String, Object> requirement = new LinkedHashMap<>();
        requirement.put("targetLevel", application.getTargetLevel());
        requirement.put("provinceName", application.getProvinceName());
        requirement.put("cityName", application.getCityName());
        requirement.put("districtName", application.getDistrictName());
        requirement.put("required", true);
        result.put("companyRequirement", requirement);
        Map<String, Object> groupStatus;
        try {
            groupStatus = regionalAgentOrganizationService.groupAdminStatus();
        } catch (RuntimeException ignored) {
            groupStatus = null;
        }
        if (groupStatus == null) {
            groupStatus = new LinkedHashMap<>();
            groupStatus.put("code", "check_error");
            groupStatus.put("message", "组织配置检查失败，请刷新审核选项后重试");
        }
        result.put("groupAdminStatus", groupStatus.get("code"));
        result.put("groupAdmin", groupStatus);
        String requestedArea = areaKey(application.getTargetLevel(), application.getProvinceName(),
            application.getCityName(), application.getDistrictName());
        boolean occupied = occupiedAreas.contains(requestedArea);
        boolean inactiveMatch = candidateSnapshots.stream().anyMatch(item -> sameCompanyArea(item, application)
            && !"0".equals(item.getStatus()));
        boolean incompleteArea = candidateSnapshots.stream().anyMatch(item -> sameCompanyLevelRegion(item, application)
            && !hasValidCompanyArea(item, application.getTargetLevel()));
        // 只有目标省市范围内存在同级主体时才属于“区域不匹配”；其它省份的主体不能掩盖目标主体缺失。
        boolean sameRegionCandidate = candidateSnapshots.stream().anyMatch(item -> sameCompanyLevelRegion(item, application));
        String companyBlockReason = null;
        if (companies.isEmpty()) {
            if (occupied) companyBlockReason = "occupied_area";
            else if (inactiveMatch) companyBlockReason = "inactive_company";
            else if (incompleteArea) companyBlockReason = "incomplete_area";
            else if (sameRegionCandidate) companyBlockReason = "area_mismatch";
            else companyBlockReason = "missing_company";
            result.put("message", companyBlockMessage(companyBlockReason, application));
        } else if (companies.size() > 1) {
            result.put("message", "当前区域存在多个可用分公司主体，请选择实际承接业务的主体");
        }
        result.put("companyBlockReason", companyBlockReason);
        result.put("canCreateDraftCompany", companies.isEmpty() && !occupied && PENDING.equals(application.getStatus()));
        result.put("retryable", companies.isEmpty() && !occupied);
        result.put("upgradeAgentRequired", application.getUpgradeFromAgentUserId() != null);
        if (application.getUpgradeFromAgentUserId() != null && result.get("upgradeAgent") == null) {
            result.put("upgradeAgentError", "升级来源代理账号不存在或已停用，请联系管理员人工核对");
        }
        return result;
    }

    private boolean sameCompanyArea(DistCompany company, DistRegionPromotionApplication application) {
        return company != null && sameCompanyLevelRegion(company, application)
            && Objects.equals(trim(application.getProvinceName()), trim(company.getProvinceName()))
            && (!CITY.equals(application.getTargetLevel()) && !DISTRICT.equals(application.getTargetLevel())
                || Objects.equals(trim(application.getCityName()), trim(company.getCityName())))
            && (!DISTRICT.equals(application.getTargetLevel())
                || Objects.equals(trim(application.getDistrictName()), trim(company.getDistrictName())));
    }

    private boolean sameCompanyLevelRegion(DistCompany company, DistRegionPromotionApplication application) {
        return company != null && Objects.equals(application.getTargetLevel(), company.getCompanyType())
            && Objects.equals(trim(application.getProvinceName()), trim(company.getProvinceName()));
    }

    private boolean hasValidCompanyArea(DistCompany company, String level) {
        return company != null && StringUtils.hasText(company.getProvinceName())
            && (!CITY.equals(level) && !DISTRICT.equals(level) || StringUtils.hasText(company.getCityName()))
            && (!DISTRICT.equals(level) || StringUtils.hasText(company.getDistrictName()));
    }

    private String companyBlockMessage(String reason, DistRegionPromotionApplication application) {
        String region = trim(application.getProvinceName()) + levelName(application.getTargetLevel()) + "分公司主体";
        return switch (reason) {
            case "occupied_area" -> "该申请区域已有其它有效代理占用，不能重复审核";
            case "inactive_company" -> "匹配的" + region + "已停用，请启用后刷新审核选项";
            case "incomplete_area" -> "主体已创建，但省市区资料不完整，请先维护主体资料";
            case "area_mismatch" -> "已有同级主体，但行政区域与申请不匹配，请维护正确区域主体";
            default -> "尚未创建" + region + "，可直接创建主体草稿";
        };
    }

    private boolean isCompanyReadyForApproval(DistCompany company) {
        return company != null && "0".equals(company.getStatus())
            && StringUtils.hasText(company.getBusinessLicenseObjectKey())
            && "ready".equalsIgnoreCase(company.getQizongStatus());
    }

    private Map<String, Object> optionMap(Object id, Object label, Object companyName, Object companyId) {
        Map<String, Object> option = new LinkedHashMap<>();
        option.put("id", id);
        option.put("label", label == null ? "" : label);
        if (companyName != null) {
            option.put("companyName", companyName);
        }
        if (companyId != null) {
            option.put("companyId", companyId);
        }
        return option;
    }

    private DistStore requireSourceStore(Long userId) {
        DistUser user = userService.getById(userId);
        if (user == null || user.getRoleType() != DistUserRoleType.STORE || user.getStoreId() == null) {
            throw new ServiceException("仅已绑定门店的门店账号可以申请区域公司资格");
        }
        DistStore store = storeService.getById(user.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return store;
    }

    /** 资格申请动作才要求来源门店已签约；总览查询允许新建门店先查看推广事实。 */
    private DistStore requireSignedSourceStore(Long userId) {
        DistStore store = requireSourceStore(userId);
        if (!"signed".equalsIgnoreCase(store.getContractStatus())) {
            throw new ServiceException("门店签署合作协议后才可以申请区域公司资格");
        }
        return store;
    }

    private List<DistReferralRecord> validUnconsumedRecords(Long sourceStoreId) {
        List<DistReferralRecord> records = referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerStoreId, sourceStoreId)
            .eq(DistReferralRecord::getReferralType, "store")
            .ne(DistReferralRecord::getRefereeStoreId, sourceStoreId)
            .eq(DistReferralRecord::getStoreSigned, 1)
            // 历史记录允许状态为空；只有明确取消或冲正时才不得计入资格。
            .and(query -> query.isNull(DistReferralRecord::getStatus)
                .or().notIn(DistReferralRecord::getStatus, List.of("cancelled", "reversed")))
            .and(query -> query.isNull(DistReferralRecord::getSettleStatus)
                .or().notIn(DistReferralRecord::getSettleStatus, List.of("cancelled", "reversed")))
            .isNull(DistReferralRecord::getPromotionReservedApplicationId)
            .isNull(DistReferralRecord::getPromotionConsumedApplicationId)
            .orderByAsc(DistReferralRecord::getStoreSignedTime)
            .orderByAsc(DistReferralRecord::getId));
        Set<Long> seenStoreIds = new HashSet<>();
        return records.stream().filter(record -> {
            DistStore store = record.getRefereeStoreId() == null ? null : storeService.getById(record.getRefereeStoreId());
            return store != null && "0".equals(store.getStatus())
                && "signed".equalsIgnoreCase(store.getContractStatus())
                // 区县、市、省三个层级均以完整的省市区事实为准，不能以门店名称或地址文本推断。
                && hasCompleteArea(store);
        }).filter(record -> record.getRefereeStoreId() != null
            && seenStoreIds.add(record.getRefereeStoreId())).toList();
    }

    /** 返回来源门店的全部荐店记录，签约时间为空的记录稳定排在列表末尾。 */
    private List<DistReferralRecord> listPromotionRecords(Long sourceStoreId) {
        List<DistReferralRecord> records = referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerStoreId, sourceStoreId)
            .eq(DistReferralRecord::getReferralType, "store")
            .ne(DistReferralRecord::getRefereeStoreId, sourceStoreId));
        return records.stream()
            .sorted(Comparator.comparing(DistReferralRecord::getStoreSignedTime,
                Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(DistReferralRecord::getId, Comparator.nullsLast(Comparator.reverseOrder())))
            .toList();
    }

    /**
     * 将推荐记录投影为 App 可直接渲染的原始业务事实。状态码不拼接展示文案，客户端可按自身语言环境格式化。
     */
    private Map<String, Object> toPromotionRecordOverview(DistReferralRecord record, boolean validForQualification) {
        DistStore store = record.getRefereeStoreId() == null ? null : storeService.getById(record.getRefereeStoreId());
        DistUser promoter = record.getReferrerId() == null ? null : userService.getById(record.getReferrerId());
        String eligibilityState;
        String ineligibleReason = null;
        if (isInvalidPromotionRecord(record, store)) {
            eligibilityState = "invalid";
            ineligibleReason = invalidReason(record, store);
        } else if (!isStoreSigned(record, store)) {
            eligibilityState = "pending";
            ineligibleReason = "contract_unsigned";
        } else if (!hasCompleteArea(store)) {
            eligibilityState = "region_missing";
            ineligibleReason = "region_incomplete";
        } else if (record.getPromotionConsumedApplicationId() != null) {
            eligibilityState = "invalid";
            ineligibleReason = "qualification_consumed";
        } else if (record.getPromotionReservedApplicationId() != null) {
            eligibilityState = "eligible";
            ineligibleReason = "qualification_reserved";
        } else {
            eligibilityState = "eligible";
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("referralRecordId", record.getId());
        result.put("storeId", record.getRefereeStoreId());
        result.put("storeName", store == null ? record.getStoreName() : store.getStoreName());
        result.put("promoterUserId", record.getReferrerId());
        result.put("promoterName", promoter == null ? null : Objects.toString(promoter.getRealName(), promoter.getUsername()));
        result.put("contractStatus", store == null ? null : store.getContractStatus());
        result.put("signedTime", record.getStoreSignedTime() == null
            ? (store == null ? null : store.getSignedTime()) : record.getStoreSignedTime());
        result.put("provinceName", store == null ? null : store.getProvinceName());
        result.put("cityName", store == null ? null : store.getCityName());
        result.put("districtName", store == null ? null : store.getDistrictName());
        result.put("eligibilityState", eligibilityState);
        // 兑换状态与资格状态分开返回，避免把“已兑换”和“推荐已失效”混成一个用户难以理解的文案。
        result.put("redemptionStatus", record.getPromotionConsumedApplicationId() != null
            ? "redeemed" : "not_redeemed");
        result.put("countedForQualification", validForQualification);
        result.put("ineligibleReason", ineligibleReason);
        result.put("promotionReservedApplicationId", record.getPromotionReservedApplicationId());
        result.put("promotionConsumedApplicationId", record.getPromotionConsumedApplicationId());
        return result;
    }

    private boolean isInvalidPromotionRecord(DistReferralRecord record, DistStore store) {
        return "cancelled".equalsIgnoreCase(record.getStatus()) || "reversed".equalsIgnoreCase(record.getStatus())
            || "cancelled".equalsIgnoreCase(record.getSettleStatus())
            || "reversed".equalsIgnoreCase(record.getSettleStatus())
            || store == null || !"0".equals(store.getStatus());
    }

    private String invalidReason(DistReferralRecord record, DistStore store) {
        if ("cancelled".equalsIgnoreCase(record.getStatus())) return "referral_cancelled";
        if ("reversed".equalsIgnoreCase(record.getStatus())) return "referral_reversed";
        if ("cancelled".equalsIgnoreCase(record.getSettleStatus())) return "reward_cancelled";
        if ("reversed".equalsIgnoreCase(record.getSettleStatus())) return "reward_reversed";
        if (store == null) return "store_not_found";
        return "store_inactive";
    }

    private boolean isStoreSigned(DistReferralRecord record, DistStore store) {
        return Integer.valueOf(1).equals(record.getStoreSigned())
            && store != null && "signed".equalsIgnoreCase(store.getContractStatus());
    }

    private Map<String, Object> levelProgress(String level, int threshold, List<DistReferralRecord> records,
                                              Long sourceStoreId, DistStore sourceStore,
                                              Map<String, Map<String, Object>> occupiedDetails) {
        Set<String> occupiedAreas = occupiedDetails.keySet();
        String sourceArea = hasValidArea(sourceStore, level) ? areaKey(sourceStore, level) : null;
        // 直推门店只贡献数量；所有数量均归属到申请门店自己的行政区域。
        Map<String, Integer> counts = sourceArea == null ? new LinkedHashMap<>()
            : Map.of(sourceArea, records.size());
        Map<String, Object> result = new LinkedHashMap<>();
        int maxAreaCount = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        int totalEligibleCount = counts.values().stream().mapToInt(Integer::intValue).sum();
        boolean canApply = counts.entrySet().stream()
            .anyMatch(entry -> entry.getValue() >= threshold && !occupiedAreas.contains(entry.getKey()))
            && !hasSuccessfulLevel(sourceStoreId, level) && !hasPendingLevel(sourceStoreId, level);
        boolean blockedByAgent = !canApply && counts.entrySet().stream()
            .anyMatch(entry -> entry.getValue() >= threshold && occupiedAreas.contains(entry.getKey()));
        result.put("level", level);
        result.put("threshold", threshold);
        // 申请门店只有一个可申请区域，currentCount 与 totalEligibleCount 均为有效直推总数。
        result.put("currentCount", maxAreaCount);
        result.put("totalEligibleCount", totalEligibleCount);
        result.put("remainingCount", Math.max(0, threshold - maxAreaCount));
        // 级别汇总与 areas 明细统一使用 eligible 表示当前级别是否存在可申请区域。
        result.put("eligible", canApply);
        result.put("canApply", canApply);
        result.put("ineligibleReason", blockedByAgent ? "agent_exists" : null);
        result.put("ineligibleMessage", blockedByAgent ? "该区域已有同级代理" : null);
        Set<String> areaKeys = new java.util.LinkedHashSet<>(counts.keySet());
        result.put("areas", areaKeys.stream().map(areaKey -> {
            Map<String, Object> area = new LinkedHashMap<>();
            int availableCount = counts.getOrDefault(areaKey, 0);
            area.put("area", areaKey);
            area.put("availableStoreCount", availableCount);
            area.put("currentCount", availableCount);
            area.put("remainingCount", Math.max(0, threshold - availableCount));
            boolean agentExists = occupiedAreas.contains(areaKey);
            boolean eligible = availableCount >= threshold && !agentExists;
            area.put("eligible", eligible);
            Map<String, Object> company = occupiedDetails.get(areaKey);
            boolean ownCompany = company != null && Boolean.TRUE.equals(company.get("sameCompany"));
            area.put("company", company);
            area.put("ineligibleReason", agentExists ? (ownCompany ? "own_company" : "agent_exists") : null);
            area.put("ineligibleMessage", agentExists ? (ownCompany ? "本公司已在该区域设立分公司" : "该区域已有分公司，无法重复申请") : null);
            area.put("canApply", eligible
                && !hasSuccessfulLevel(sourceStoreId, level) && !hasPendingLevel(sourceStoreId, level));
            return area;
        }).toList());
        return result;
    }

    private String areaKey(DistStore store, String level) {
        return areaKey(level, store.getProvinceName(), store.getCityName(), store.getDistrictName());
    }

    private String areaKey(String level, String provinceName, String cityName, String districtName) {
        if (DISTRICT.equals(level)) return trim(provinceName) + "/" + trim(cityName) + "/" + trim(districtName);
        if (CITY.equals(level)) return trim(provinceName) + "/" + trim(cityName);
        return trim(provinceName);
    }

    private boolean hasValidArea(DistStore store, String level) {
        return StringUtils.hasText(store.getProvinceName())
            && (PROVINCE.equals(level) || StringUtils.hasText(store.getCityName()))
            && (!DISTRICT.equals(level) || StringUtils.hasText(store.getDistrictName()));
    }

    private boolean hasCompleteArea(DistStore store) {
        return store != null && StringUtils.hasText(store.getProvinceName())
            && StringUtils.hasText(store.getCityName()) && StringUtils.hasText(store.getDistrictName());
    }

    /**
     * 返回已被有效代理账号占用的行政区域。公司主体是区域事实来源，用户表中的区域字段只作展示快照。
     * 待签约代理同样占用区域，避免同一区域重复创建代理账号。
     */
    private Set<String> activeAgentAreaKeys(String level, Long excludedAgentUserId) {
        return activeAgentAreaDetails(level, excludedAgentUserId, null).keySet();
    }

    /** 返回区域占用主体快照，供门店端区分其它公司占用与本公司已绑定。 */
    private Map<String, Map<String, Object>> activeAgentAreaDetails(String requestedLevel,
                                                                      Long excludedAgentUserId,
                                                                      Long sourceCompanyId) {
        Map<String, Map<String, Object>> occupied = new LinkedHashMap<>();
        for (DistUser agent : userService.list(new LambdaQueryWrapper<DistUser>()
                .in(DistUser::getRoleType, List.of(DistUserRoleType.PROVINCE_AGENT,
                    DistUserRoleType.CITY_AGENT, DistUserRoleType.DISTRICT_AGENT))
                .eq(DistUser::getStatus, false)
                .eq(DistUser::getJobStatus, "active"))) {
            if (agent == null || (excludedAgentUserId != null && Objects.equals(agent.getId(), excludedAgentUserId))
                || agent.getCompanyId() == null || Boolean.TRUE.equals(agent.getStatus())
                || !"active".equalsIgnoreCase(agent.getJobStatus())) continue;
            DistCompany company;
            try {
                company = companyService.getRequired(agent.getCompanyId());
            } catch (ServiceException ignored) {
                continue;
            }
            if (company == null || !"0".equals(company.getStatus())) continue;
            String level = company.getCompanyType();
            if (!List.of(DISTRICT, CITY, PROVINCE).contains(level) || !hasValidCompanyArea(company, level)) continue;
            if (requestedLevel != null && !requestedLevel.equals(level)) continue;
            String area = areaKey(level, company.getProvinceName(), company.getCityName(), company.getDistrictName());
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("companyId", company.getId());
            detail.put("companyName", company.getCompanyName());
            detail.put("companyType", level);
            detail.put("provinceName", company.getProvinceName());
            detail.put("cityName", company.getCityName());
            detail.put("districtName", company.getDistrictName());
            detail.put("agentUserId", agent.getId());
            detail.put("agentName", displayName(agent));
            detail.put("agentPhone", agent.getPhone());
            detail.put("sameCompany", sourceCompanyId != null && sourceCompanyId.equals(company.getId()));
            occupied.putIfAbsent(area, detail);
        }
        return occupied;
    }

    private void ensureNoActiveAgent(String level, String provinceName, String cityName,
                                     String districtName, Long excludedAgentUserId) {
        lockAreaApplications(level, provinceName, cityName, districtName);
        String area = areaKey(level, provinceName, cityName, districtName);
        if (activeAgentAreaKeys(level, excludedAgentUserId).contains(area)) {
            throw new ServiceException("该" + levelName(level) + "区域已有有效代理，不能重复申请" + levelName(level) + "代理");
        }
    }

    /** 在提交、建号和审批事务中锁定同区域同级的活跃申请，降低并发重复操作窗口。 */
    private void lockAreaApplications(String level, String provinceName, String cityName, String districtName) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) return;
        LambdaQueryWrapper<DistRegionPromotionApplication> query = new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getTargetLevel, level)
            .eq(DistRegionPromotionApplication::getProvinceName, trim(provinceName))
            .in(DistRegionPromotionApplication::getStatus, List.of(PENDING, APPROVED))
            .orderByAsc(DistRegionPromotionApplication::getId)
            .last("FOR UPDATE");
        if (CITY.equals(level) || DISTRICT.equals(level)) {
            query.eq(DistRegionPromotionApplication::getCityName, trim(cityName));
        }
        if (DISTRICT.equals(level)) {
            query.eq(DistRegionPromotionApplication::getDistrictName, trim(districtName));
        }
        applicationMapper.selectList(query);
    }

    private String levelName(String level) {
        return switch (level) {
            case PROVINCE -> "省级";
            case CITY -> "市级";
            default -> "区县";
        };
    }

    private int levelRank(String level) {
        return switch (level) {
            case DISTRICT -> 1;
            case CITY -> 2;
            case PROVINCE -> 3;
            default -> 0;
        };
    }

    private void validateStoreLevelProgression(Long storeId, String targetLevel) {
        UpgradeSource source = findHighestCurrentAgent(storeId);
        if (source != null && levelRank(targetLevel) <= levelRank(source.level())) {
            throw new ServiceException("当前门店已拥有" + levelName(source.level()) + "代理，不能再次申请低级或同级代理");
        }
    }

    private UpgradeSource findHighestCurrentAgent(Long storeId) {
        List<UpgradeSource> sources = listByStore(storeId).stream()
            .filter(item -> APPROVED.equals(item.getStatus()) && item.getAgentUserId() != null)
            .map(item -> new UpgradeSource(item, item.getTargetLevel(), userService.getById(item.getAgentUserId())))
            .filter(item -> isActiveAgent(item.agent()))
            .toList();
        if (sources.stream().map(UpgradeSource::agent).map(DistUser::getId).distinct().count() > 1) {
            throw new ServiceException("当前门店存在多个有效代理身份，请联系管理员核对后再申请升级");
        }
        return sources.stream().max(Comparator.comparingInt(item -> levelRank(item.level()))).orElse(null);
    }

    private UpgradeSource findUpgradeSource(Long storeId, String targetLevel) {
        UpgradeSource source = findHighestCurrentAgent(storeId);
        return source != null && levelRank(targetLevel) > levelRank(source.level()) ? source : null;
    }

    private record UpgradeSource(DistRegionPromotionApplication application, String level, DistUser agent) { }

    private void validateCompanyBinding(DistRegionPromotionApplication application, DistCompany company) {
        if (company == null || !"0".equals(company.getStatus())
            || !isRegionalLevel(application.getTargetLevel())
            || !Objects.equals(application.getTargetLevel(), company.getCompanyType())
            || !Objects.equals(trim(application.getProvinceName()), trim(company.getProvinceName()))
            || (CITY.equals(application.getTargetLevel()) || DISTRICT.equals(application.getTargetLevel()))
                && !Objects.equals(trim(application.getCityName()), trim(company.getCityName()))
            || DISTRICT.equals(application.getTargetLevel())
                && !Objects.equals(trim(application.getDistrictName()), trim(company.getDistrictName()))) {
            throw new ServiceException(company == null ? "申请未绑定有效分公司主体"
                : "申请绑定主体类型或行政区域与申请不匹配");
        }
    }

    private boolean isRegionalLevel(String level) {
        return PROVINCE.equals(level) || CITY.equals(level) || DISTRICT.equals(level);
    }

    /**
     * 签约前锁定申请并修复历史主体错绑。只有唯一启用的同级同区域主体才允许自动替换，
     * 防止把具有法律意义的合同主体在无法确定时猜测迁移。
     */
    @Transactional(rollbackFor = Exception.class)
    public DistRegionPromotionApplication repairAndValidateContractBinding(Long applicationId,
                                                                            java.util.function.BooleanSupplier hasExternalEvidence) {
        DistRegionPromotionApplication application = requireRegionalApplicationForUpdate(applicationId);
        if (!APPROVED.equals(application.getStatus())) {
            throw new ServiceException("资格申请尚未审核通过，暂不能签署经营协议");
        }
        if (!isRegionalLevel(application.getTargetLevel())) {
            throw new ServiceException("资格申请目标级别无效，请联系管理员核查");
        }
        DistCompany current = findCompany(application.getTargetCompanyId());
        if (isValidBinding(application, current)) {
            validatePendingAgentBinding(application, current);
            return application;
        }
        if (hasExternalEvidence.getAsBoolean()) {
            throw new ServiceException("电子签流程已发起，主体不能自动调整，请联系管理员核查。");
        }
        List<DistCompany> candidates = companyService.listBindingCandidates(application.getTargetLevel()).stream()
            .filter(item -> isValidBinding(application, item)).toList();
        if (candidates.isEmpty()) {
            throw new ServiceException("未找到该区域唯一可用的" + levelName(application.getTargetLevel()) + "分公司主体，请联系管理员维护。");
        }
        if (candidates.size() > 1) {
            throw new ServiceException("该区域存在多个" + levelName(application.getTargetLevel()) + "分公司主体，请联系管理员确认签约主体。");
        }
        DistCompany replacement = candidates.get(0);
        Long oldId = application.getTargetCompanyId();
        application.setTargetCompanyId(replacement.getId());
        application.setUpdateBy("region-promotion-binding-repair");
        if (applicationMapper.updateById(application) != 1) throw new ServiceException("修复申请主体失败");
        appendLog(application, APPROVED, APPROVED, "system", null,
            "签约前自动修复主体绑定：旧主体=" + (oldId == null ? "空" : oldId)
                + "，新主体=" + replacement.getId() + "，条件=" + application.getTargetLevel() + "/"
                + areaKey(application.getTargetLevel(), application.getProvinceName(), application.getCityName(), application.getDistrictName()));

        // 首次申请的待开通账号属于本申请，主体修复时同步其归属；升级账号留给签约完成流程迁移。
        if (application.getUpgradeFromAgentUserId() == null && application.getAgentUserId() != null) {
            DistUser agent = userService.getById(application.getAgentUserId());
            if (agent != null && Boolean.TRUE.equals(agent.getStatus()) && "pending_contract".equalsIgnoreCase(agent.getJobStatus())) {
                RegionalAgentOrganizationService.ParentResolution parent = resolveParent(replacement, application);
                agent.setCompanyId(replacement.getId());
                agent.setRoleType(roleType(application.getTargetLevel()));
                agent.setLevel(level(agent.getRoleType()));
                agent.setProvinceName(application.getProvinceName());
                agent.setCityName(application.getCityName());
                agent.setDistrictName(application.getDistrictName());
                agent.setParentId(parent.requireActualParent().getId());
                if (!userService.updateById(agent)) throw new ServiceException("同步代理账号主体失败");
                DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
                    .eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
                if (activation != null) {
                    activation.setCompanyId(replacement.getId());
                    activation.setAgentLevel(application.getTargetLevel());
                    if (activationMapper.updateById(activation) != 1) throw new ServiceException("同步代理激活记录主体失败");
                }
                regionalAgentOrganizationService.refreshRegionalAgentParents();
            }
        }
        validateCompanyBinding(application, replacement);
        validatePendingAgentBinding(application, replacement);
        return application;
    }

    private boolean isValidBinding(DistRegionPromotionApplication application, DistCompany company) {
        if (company == null || !"0".equals(company.getStatus()) || !isRegionalLevel(application.getTargetLevel())
            || !Objects.equals(application.getTargetLevel(), company.getCompanyType())
            || !Objects.equals(trim(application.getProvinceName()), trim(company.getProvinceName()))) return false;
        if ((CITY.equals(application.getTargetLevel()) || DISTRICT.equals(application.getTargetLevel()))
            && !Objects.equals(trim(application.getCityName()), trim(company.getCityName()))) return false;
        return !DISTRICT.equals(application.getTargetLevel())
            || Objects.equals(trim(application.getDistrictName()), trim(company.getDistrictName()));
    }

    private void validatePendingAgentBinding(DistRegionPromotionApplication application, DistCompany company) {
        if (application.getAgentUserId() == null) throw new ServiceException("资格申请尚未绑定代理账号");
        DistUser agent = userService.getById(application.getAgentUserId());
        if (application.getUpgradeFromAgentUserId() != null) {
            if (agent == null || !Objects.equals(agent.getId(), application.getUpgradeFromAgentUserId())
                || findUpgradeSourceByAgent(application.getSourceStoreId(), agent.getId()) == null) {
                throw new ServiceException("升级来源代理账号与原申请记录不一致，请联系管理员核对");
            }
            return;
        }
        validateAgentBinding(application, company, agent);
    }

    private void validateAgentBinding(DistRegionPromotionApplication application, DistCompany company, DistUser agent) {
        String expectedRole = roleType(application.getTargetLevel()).getCode();
        DistUser applicant = application.getApplicantUserId() == null ? null : userService.getById(application.getApplicantUserId());
        // 申请人负责发起并签署协议，代理账号可以由平台预创建，手机号不必相同。
        // 待签约账号仍必须继续满足下面的主体、级别、区域和上级组织校验。
        boolean pendingFirstActivation = agent != null && Boolean.TRUE.equals(agent.getStatus())
            && "pending_contract".equalsIgnoreCase(agent.getJobStatus());
        if (agent == null || agent.getRoleType() == null || !expectedRole.equals(agent.getRoleType().getCode())
            || !Objects.equals(company.getId(), agent.getCompanyId())
            || (!pendingFirstActivation && (Boolean.TRUE.equals(agent.getStatus())
                || !"active".equalsIgnoreCase(agent.getJobStatus())))) {
            throw new ServiceException("代理账号必须是已绑定该分公司的同级有效账号");
        }
        if (!Objects.equals(trim(application.getProvinceName()), trim(agent.getProvinceName()))
            || (CITY.equals(application.getTargetLevel()) || DISTRICT.equals(application.getTargetLevel()))
                && !Objects.equals(trim(application.getCityName()), trim(agent.getCityName()))
            || DISTRICT.equals(application.getTargetLevel())
                && !Objects.equals(trim(application.getDistrictName()), trim(agent.getDistrictName()))) {
            throw new ServiceException("代理账号行政区域与申请不一致");
        }
        DistUser parent = agent.getParentId() == null ? null : userService.getById(agent.getParentId());
        DistUser expectedParent = resolveParent(company, application).requireActualParent();
        if (expectedParent == null ? parent != null : parent == null || !Objects.equals(parent.getId(), expectedParent.getId())) {
            throw new ServiceException("代理账号上级组织与分公司主体不匹配");
        }
    }

    private RegionalAgentOrganizationService.ParentResolution resolveParent(DistCompany company,
                                                                              DistRegionPromotionApplication application) {
        return regionalAgentOrganizationService.resolveParent(company, application.getTargetLevel(),
            application.getProvinceName(), application.getCityName(), application.getDistrictName(),
            application.getAgentUserId());
    }

    private DistUserRoleType roleType(String level) {
        return switch (level) {
            case PROVINCE -> DistUserRoleType.PROVINCE_AGENT;
            case CITY -> DistUserRoleType.CITY_AGENT;
            default -> DistUserRoleType.DISTRICT_AGENT;
        };
    }

    private DistUserLevel level(DistUserRoleType roleType) {
        return switch (roleType) {
            case PROVINCE_AGENT -> com.ruoyi.server.enums.DistUserLevel.PROVINCE_AGENT;
            case CITY_AGENT -> com.ruoyi.server.enums.DistUserLevel.CITY_AGENT;
            default -> com.ruoyi.server.enums.DistUserLevel.DISTRICT_AGENT;
        };
    }

    private String displayName(DistUser user) {
        return user == null ? null : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
    }

    /** 审批提交后生成一次性密码设置凭证；短信失败不回滚已完成的审批。 */
    private void scheduleSetupSms(DistRegionPromotionApplication application, DistUser agent) {
        Runnable task = () -> {
            String token = UUID.randomUUID().toString().replace("-", "");
            String code = newSetupCode();
            List<String> payload = List.of("region", String.valueOf(application.getId()),
                String.valueOf(agent.getId()), agent.getPhone(), code);
            redisCache.setCacheObject(SETUP_TOKEN_PREFIX + token, payload, 24, TimeUnit.HOURS);
            redisCache.setCacheObject(SETUP_TOKEN_PREFIX + code, payload, 24, TimeUnit.HOURS);
            try {
                aliyunSmsService.sendSceneSms(SETUP_SMS_SCENE, agent.getPhone(),
                    Map.of("code", code, "agentName", displayName(agent) == null ? "代理" : displayName(agent)),
                    "region-promotion-agent-password:" + application.getId());
                appendLog(application, APPROVED, APPROVED, "system", agent.getId(), "代理首次设置密码短信已发送");
            } catch (Exception ex) {
                LOGGER.warn("区域资格代理首次密码短信发送失败: applicationId={}, agentUserId={}",
                    application.getId(), agent.getId(), ex);
                appendLog(application, APPROVED, APPROVED, "system", agent.getId(), "代理首次设置密码短信发送失败：" + ex.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                @Override public void afterCommit() { task.run(); }
            });
        } else {
            task.run();
        }
    }

    /** 兼容 AppAuthController 的历史入口，识别本服务生成的密码设置凭证。 */
    public boolean isRegionSetupToken(String token) {
        if (!StringUtils.hasText(token)) return false;
        Object payload = redisCache.getCacheObject(SETUP_TOKEN_PREFIX + token);
        return payload instanceof List<?> list && !list.isEmpty() && "region".equals(String.valueOf(list.get(0)));
    }

    public void sendSetupSms(AppAgentPasswordSetupSmsDTO dto) {
        List<?> payload = resolveSetupPayload(dto == null ? null : dto.getSetupToken(), null);
        String token = dto.getSetupToken();
        String code = newSetupCode();
        Long applicationId = Long.valueOf(String.valueOf(payload.get(1)));
        Long agentUserId = Long.valueOf(String.valueOf(payload.get(2)));
        DistUser agent = userService.getById(agentUserId);
        if (agent == null || !StringUtils.hasText(agent.getPhone())) throw new ServiceException("代理账号不存在");
        List<String> refreshed = List.of("region", String.valueOf(applicationId), String.valueOf(agentUserId), agent.getPhone(), code);
        redisCache.setCacheObject(SETUP_TOKEN_PREFIX + token, refreshed, 24, TimeUnit.HOURS);
        redisCache.setCacheObject(SETUP_TOKEN_PREFIX + code, refreshed, 24, TimeUnit.HOURS);
        aliyunSmsService.sendSceneSms(SETUP_SMS_SCENE, agent.getPhone(),
            Map.of("code", code, "agentName", displayName(agent) == null ? "代理" : displayName(agent)),
            "region-promotion-agent-password:" + applicationId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void setupPassword(AppAgentPasswordSetupDTO dto) {
        if (dto == null || !Objects.equals(dto.getPassword(), dto.getConfirmPassword())) {
            throw new ServiceException("两次输入的密码不一致");
        }
        List<?> payload = resolveSetupPayload(dto.getSetupToken(), dto.getSmsCode());
        Long applicationId = Long.valueOf(String.valueOf(payload.get(1)));
        Long agentUserId = Long.valueOf(String.valueOf(payload.get(2)));
        DistRegionPromotionApplication application = requireApplication(applicationId);
        if (!APPROVED.equals(application.getStatus()) || !Objects.equals(application.getAgentUserId(), agentUserId)) {
            throw new ServiceException("设置密码凭证无效");
        }
        userService.setInitialAppPassword(agentUserId, dto.getPassword());
        redisCache.deleteObject(SETUP_TOKEN_PREFIX + dto.getSetupToken());
        redisCache.deleteObject(SETUP_TOKEN_PREFIX + dto.getSmsCode());
        appendLog(application, APPROVED, APPROVED, "agent", agentUserId, "代理账号完成首次设置密码");
    }

    private List<?> resolveSetupPayload(String token, String smsCode) {
        String lookup = StringUtils.hasText(token) ? token : smsCode;
        if (!StringUtils.hasText(lookup)) throw new ServiceException("设置密码凭证不能为空");
        Object value = redisCache.getCacheObject(SETUP_TOKEN_PREFIX + lookup);
        if (!(value instanceof List<?> payload) || payload.size() < 5 || !"region".equals(String.valueOf(payload.get(0)))) {
            throw new ServiceException("设置密码凭证已过期");
        }
        if (StringUtils.hasText(smsCode) && !smsCode.equals(String.valueOf(payload.get(4)))) {
            throw new ServiceException("短信验证码不正确");
        }
        return payload;
    }

    private String newSetupCode() {
        return String.format("%06d", Math.abs(UUID.randomUUID().hashCode()) % 1000000);
    }

    private boolean isValidRecord(DistReferralRecord record, DistRegionPromotionApplication application) {
        DistStore store = record.getRefereeStoreId() == null ? null : storeService.getById(record.getRefereeStoreId());
        // 直推门店只贡献资格数量，资格区域始终取申请门店自己的行政区域。
        // 提交申请时允许跨区域直推，审批时也必须沿用同一口径，不能把被推荐门店地址
        // 与申请区域比较，否则合法的跨省推荐会在审批阶段被错误置为失效。
        return !isInvalidPromotionRecord(record, store)
            && isStoreSigned(record, store)
            && hasCompleteArea(store);
    }

    private boolean hasSuccessfulLevel(Long storeId, String level) {
        return applicationMapper.selectCount(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getSourceStoreId, storeId)
            .eq(DistRegionPromotionApplication::getTargetLevel, level)
            .eq(DistRegionPromotionApplication::getStatus, APPROVED)) > 0;
    }

    private boolean hasPendingLevel(Long storeId, String level) {
        return applicationMapper.selectCount(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getSourceStoreId, storeId)
            .eq(DistRegionPromotionApplication::getTargetLevel, level)
            .eq(DistRegionPromotionApplication::getStatus, PENDING)) > 0;
    }

    private List<DistRegionPromotionApplication> listByStore(Long storeId) {
        return applicationMapper.selectList(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getSourceStoreId, storeId)
            .orderByDesc(DistRegionPromotionApplication::getId));
    }

    private void releaseReserved(DistRegionPromotionApplication application) {
        LambdaQueryWrapper<DistReferralRecord> reservedQuery = new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, application.getId());
        long reservedCount = referralRecordService.count(reservedQuery);
        Integer expectedCount = application.getReservedStoreCount();
        if (expectedCount != null && expectedCount.longValue() != reservedCount) {
            throw new ServiceException("资格申请预占记录不一致，请联系管理员处理");
        }
        if (reservedCount > 0 && !referralRecordService.update(new LambdaUpdateWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, application.getId())
            .set(DistReferralRecord::getPromotionReservedApplicationId, null))) {
            throw new ServiceException("资格申请名额释放失败，请重试");
        }
        long remainingCount = referralRecordService.count(reservedQuery);
        if (remainingCount != 0) {
            throw new ServiceException("资格申请名额释放不完整，请刷新后重试");
        }
        application.setReservedStoreCount(0);
    }

    private void transition(DistRegionPromotionApplication application, String status, Long operatorId,
                            String operatorType, String reason) {
        String from = application.getStatus();
        application.setStatus(status);
        String updateBy = operatorName(operatorType, operatorId);
        LocalDateTime now = LocalDateTime.now();
        application.setUpdateBy(updateBy);
        application.setDecisionReason(trim(reason));
        LambdaUpdateWrapper<DistRegionPromotionApplication> update = new LambdaUpdateWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getId, application.getId())
            .eq(DistRegionPromotionApplication::getStatus, from)
            .set(DistRegionPromotionApplication::getStatus, status)
            // MyBatis-Plus 默认跳过实体中的 null 字段，必须通过 update wrapper 显式清空唯一活跃键。
            .set(DistRegionPromotionApplication::getActiveKey,
                PENDING.equals(status) || APPROVED.equals(status) ? application.getActiveKey() : null)
            .set(DistRegionPromotionApplication::getReservedStoreCount,
                PENDING.equals(status) || APPROVED.equals(status) ? application.getReservedStoreCount() : 0)
            .set(DistRegionPromotionApplication::getUpdateBy, updateBy)
            .set(DistRegionPromotionApplication::getUpdateTime, new Date())
            .set(DistRegionPromotionApplication::getDecisionReason, trim(reason));
        if (REJECTED.equals(status)) {
            application.setRejectedAt(now);
            update.set(DistRegionPromotionApplication::getRejectedAt, now);
        }
        if (CANCELLED.equals(status)) {
            application.setCancelledAt(now);
            update.set(DistRegionPromotionApplication::getCancelledAt, now);
        }
        if (applicationMapper.update(null, update) != 1) {
            throw new ServiceException("资格申请状态已发生变化，请刷新后重试");
        }
        appendLog(application, from, status, operatorType, operatorId, reason);
    }

    private DistRegionPromotionApplication findActiveApplication(Long sourceStoreId, String level) {
        return applicationMapper.selectOne(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getSourceStoreId, sourceStoreId)
            .eq(DistRegionPromotionApplication::getTargetLevel, level)
            .in(DistRegionPromotionApplication::getStatus, List.of(PENDING, APPROVED))
            .orderByDesc(DistRegionPromotionApplication::getId)
            .last("LIMIT 1"));
    }

    /**
     * 清理撤回、驳回或失效申请遗留的唯一活跃键。
     *
     * <p>正常状态流转已经显式清空 active_key；该兜底用于部署修复前已经存在的历史脏数据，
     * 并通过 active_key 条件保证并发提交时不会误清理新申请。</p>
     */
    private boolean repairInactiveActiveKey(String activeKey) {
        if (!StringUtils.hasText(activeKey)) {
            return false;
        }
        DistRegionPromotionApplication stale = applicationMapper.selectOne(
            new LambdaQueryWrapper<DistRegionPromotionApplication>()
                .eq(DistRegionPromotionApplication::getActiveKey, activeKey)
                .last("LIMIT 1"));
        if (stale == null || !List.of(CANCELLED, REJECTED, INVALIDATED).contains(stale.getStatus())) {
            return false;
        }
        int updated = applicationMapper.update(null, new LambdaUpdateWrapper<DistRegionPromotionApplication>()
            .eq(DistRegionPromotionApplication::getId, stale.getId())
            .eq(DistRegionPromotionApplication::getActiveKey, activeKey)
            .in(DistRegionPromotionApplication::getStatus, List.of(CANCELLED, REJECTED, INVALIDATED))
            .set(DistRegionPromotionApplication::getActiveKey, null)
            .set(DistRegionPromotionApplication::getReservedStoreCount, 0)
            .set(DistRegionPromotionApplication::getUpdateBy, "system")
            .set(DistRegionPromotionApplication::getUpdateTime, new Date()));
        if (updated != 1) {
            return false;
        }
        long staleReservedCount = referralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, stale.getId()));
        boolean released = staleReservedCount == 0 || referralRecordService.update(new LambdaUpdateWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, stale.getId())
            .set(DistReferralRecord::getPromotionReservedApplicationId, null));
        if (!released || referralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, stale.getId())) != 0) {
            throw new ServiceException("历史资格申请名额释放不完整，请执行数据修复脚本后重试");
        }
        LOGGER.warn("已自动修复非活跃区域资格申请的残留活跃键: applicationId={}, activeKey={}, status={}",
            stale.getId(), activeKey, stale.getStatus());
        return true;
    }

    private void appendLog(DistRegionPromotionApplication application, String from, String to,
                           String operatorType, Long operatorId, String reason) {
        DistRegionPromotionApplicationLog log = new DistRegionPromotionApplicationLog();
        log.setApplicationId(application.getId());
        log.setFromStatus(from);
        log.setToStatus(to);
        log.setOperatorType(operatorType);
        log.setOperatorUserId(operatorId);
        log.setReason(trim(reason));
        log.setCreateTime(LocalDateTime.now());
        logMapper.insert(log);
    }

    private int threshold(String level, RegionPromotionConfigDTO config) {
        return switch (level) {
            case PROVINCE -> config.getProvinceThreshold();
            case CITY -> config.getCityThreshold();
            default -> config.getDistrictThreshold();
        };
    }

    private void validateSourceStoreArea(String level, DistStore sourceStore) {
        if (!hasValidArea(sourceStore, level)) {
            throw new ServiceException("申请区域信息不完整");
        }
    }

    private String normalizeLevel(String level) {
        String value = trim(level);
        if (!List.of(DISTRICT, CITY, PROVINCE).contains(value)) throw new ServiceException("不支持的区域公司级别");
        return value;
    }

    private void validateConfig(RegionPromotionConfigDTO config) {
        if (config == null || config.getDistrictThreshold() == null || config.getCityThreshold() == null
            || config.getProvinceThreshold() == null || config.getDistrictThreshold() <= 0
            || config.getCityThreshold() <= 0 || config.getProvinceThreshold() <= 0
            || config.getDistrictThreshold() > MAX_THRESHOLD
            || config.getCityThreshold() > MAX_THRESHOLD
            || config.getProvinceThreshold() > MAX_THRESHOLD) {
            // 三级门槛由后台按实际运营策略独立维护，不强制区县、市、省之间保持递增关系。
            // 仍保留正数和上限校验，避免错误配置造成无意义的统计范围或整数溢出风险。
            throw new ServiceException("区域公司资格门槛必须为正整数且不超过 100000");
        }
    }

    private int readPositive(String key, int fallback) {
        try {
            int value = Integer.parseInt(Objects.toString(sysConfigService.selectConfigByKey(key), "").trim());
            return value > 0 ? value : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private void upsertConfig(String key, String name, Integer value) {
        SysConfig query = new SysConfig();
        query.setConfigKey(key);
        List<SysConfig> rows = sysConfigService.selectConfigList(query);
        SysConfig config = rows == null || rows.isEmpty() ? new SysConfig() : rows.get(0);
        config.setConfigName(name);
        config.setConfigKey(key);
        config.setConfigValue(String.valueOf(value));
        config.setConfigType("Y");
        config.setRemark("区域公司资格门槛，已兑换申请使用提交时规则快照");
        if (config.getConfigId() == null) {
            config.setCreateBy(SecurityUtils.getUsername());
            sysConfigService.insertConfig(config);
        } else {
            config.setUpdateBy(SecurityUtils.getUsername());
            sysConfigService.updateConfig(config);
        }
    }

    private String ruleVersion(RegionPromotionConfigDTO config) {
        return "REGION-PROMOTION-" + config.getDistrictThreshold() + "-"
            + config.getCityThreshold() + "-" + config.getProvinceThreshold();
    }

    private Long currentOperatorId() {
        try {
            return SecurityUtils.getUserId();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 解析区域资格操作人的审计账号。
     *
     * <p>门店端请求使用 AppLoginUser，不能调用只识别后台 LoginUser 的
     * {@link SecurityUtils#getUsername()}。门店操作已经在入口处通过 userId 校验，
     * 因此从分销用户表读取稳定的 username；后台操作则继续沿用后台登录态。</p>
     */
    private String operatorName(String operatorType, Long operatorId) {
        if ("store".equals(operatorType)) {
            DistUser operator = operatorId == null ? null : userService.getById(operatorId);
            if (operator == null || !StringUtils.hasText(operator.getUsername())) {
                throw new ServiceException("门店用户不存在");
            }
            return operator.getUsername();
        }
        return SecurityUtils.getUsername();
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
