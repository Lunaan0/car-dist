package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAgentActivation;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistRegionPromotionApplication;
import com.ruoyi.backend.entity.domain.DistRegionPromotionApplicationLog;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.RegionPromotionApplicationSaveDTO;
import com.ruoyi.backend.entity.dto.RegionPromotionApprovalDTO;
import com.ruoyi.backend.entity.dto.RegionPromotionConfigDTO;
import com.ruoyi.backend.entity.dto.StoreAgentUpgradeApplicationQueryDTO;
import com.ruoyi.backend.entity.dto.AppAgentPasswordSetupDTO;
import com.ruoyi.backend.entity.dto.AppAgentPasswordSetupSmsDTO;
import com.ruoyi.backend.entity.dto.StoreAgentUpgradeAgentAccountDTO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.mapper.DistRegionPromotionApplicationLogMapper;
import com.ruoyi.backend.mapper.DistRegionPromotionApplicationMapper;
import com.ruoyi.backend.entity.vo.StoreAgentUpgradeApplicationVO;
import com.ruoyi.backend.entity.vo.RegionPromotionApprovalResultVO;
import com.ruoyi.backend.entity.vo.StoreAgentUpgradeAgentAccountVO;
import com.ruoyi.backend.mapper.DistAgentActivationMapper;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.common.exception.ServiceException;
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
public class RegionPromotionService extends ServiceImpl<DistRegionPromotionApplicationMapper,
    DistRegionPromotionApplication> {

    private static final Logger LOGGER = LoggerFactory.getLogger(RegionPromotionService.class);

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

    private static final String DISTRICT_KEY = "dist.region.promotion.district-threshold";
    private static final String CITY_KEY = "dist.region.promotion.city-threshold";
    private static final String PROVINCE_KEY = "dist.region.promotion.province-threshold";
    private static final String SETUP_TOKEN_PREFIX = "app:agent:password:setup:";
    private static final String SETUP_SMS_SCENE = "store_agent_upgrade_password_setup";

    private final DistRegionPromotionApplicationMapper applicationMapper;
    private final DistRegionPromotionApplicationLogMapper logMapper;
    private final DistReferralRecordService referralRecordService;
    private final IDistStoreService storeService;
    private final IDistUserService userService;
    private final IDistCompanyService companyService;
    private final DistAgentActivationMapper activationMapper;
    private final ISysConfigService sysConfigService;
    private final RedisCache redisCache;
    private final AliyunSmsService aliyunSmsService;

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
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceStoreId", sourceStore.getId());
        result.put("ruleVersion", ruleVersion(config));
        result.put("levels", List.of(
            levelProgress(DISTRICT, config.getDistrictThreshold(), eligibleRecords, sourceStore.getId()),
            levelProgress(CITY, config.getCityThreshold(), eligibleRecords, sourceStore.getId()),
            levelProgress(PROVINCE, config.getProvinceThreshold(), eligibleRecords, sourceStore.getId())));
        result.put("promotionRecords", allRecords.stream()
            .map(record -> toPromotionRecordOverview(record, eligibleRecordIds.contains(record.getId())))
            .toList());
        result.put("applications", listByStore(sourceStore.getId()));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public DistRegionPromotionApplication submit(Long userId, RegionPromotionApplicationSaveDTO dto) {
        DistStore sourceStore = requireSignedSourceStore(userId);
        String level = normalizeLevel(dto.getTargetLevel());
        validateArea(level, dto);
        RegionPromotionConfigDTO config = getConfig();
        if (hasSuccessfulLevel(sourceStore.getId(), level)
            || hasPendingLevel(sourceStore.getId(), level)) {
            throw new ServiceException("该门店当前级别已有申请或已兑换成功");
        }
        int threshold = threshold(level, config);
        List<DistReferralRecord> candidates = validUnconsumedRecords(sourceStore.getId()).stream()
            .filter(record -> sameArea(record, level, dto))
            .limit(threshold)
            .toList();
        if (candidates.size() < threshold) {
            throw new ServiceException("当前区域有效推荐门店数量未达到申请门槛");
        }
        DistRegionPromotionApplication application = new DistRegionPromotionApplication();
        application.setSourceStoreId(sourceStore.getId());
        application.setApplicantUserId(userId);
        application.setTargetLevel(level);
        application.setProvinceName(trim(dto.getProvinceName()));
        application.setCityName(trim(dto.getCityName()));
        application.setDistrictName(trim(dto.getDistrictName()));
        application.setThresholdStoreCount(threshold);
        application.setRuleVersion(ruleVersion(config));
        application.setReservedStoreCount(threshold);
        application.setStatus(PENDING);
        application.setActiveKey(sourceStore.getId() + ":" + level);
        application.setSubmittedAt(LocalDateTime.now());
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
        return application;
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long userId, Long applicationId) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!Objects.equals(application.getApplicantUserId(), userId)) {
            throw new ServiceException("无权操作该资格申请");
        }
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许撤销");
        }
        releaseReserved(application);
        transition(application, CANCELLED, userId, "store", "门店撤销资格申请");
    }

    @Transactional(rollbackFor = Exception.class)
    public RegionPromotionApprovalResultVO approve(Long applicationId, RegionPromotionApprovalDTO dto) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许审批");
        }
        DistCompany company = companyService.getRequired(dto.getCompanyId());
        validateCompanyBinding(application, company);
        DistUser agent = userService.getById(dto.getAgentUserId());
        validateAgentBinding(application, company, agent);
        DistUser parent = agent.getParentId() == null ? null : userService.getById(agent.getParentId());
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
        application.setReservedStoreCount(0);
        application.setTargetCompanyId(company.getId());
        application.setAgentUserId(agent.getId());
        application.setApprovedAt(LocalDateTime.now());
        application.setDecisionReason(trim(dto.getReason()));
        application.setUpdateBy(SecurityUtils.getUsername());
        application.setStatus(APPROVED);
        applicationMapper.updateById(application);
        recordQualificationSource(agent, company, application);
        appendLog(application, PENDING, APPROVED, "admin", currentOperatorId(), dto.getReason());
        // 创建代理账号时已设置初始密码，门店升级审核通过后直接可用，不再发送首次设置密码短信。
        appendLog(application, APPROVED, APPROVED, "system", agent.getId(), "代理账号已完成初始密码设置，无需发送短信");
        RegionPromotionApprovalResultVO result = new RegionPromotionApprovalResultVO();
        result.setApplicationId(application.getId());
        result.setAgentUserId(agent.getId());
        result.setAgentUsername(agent.getUsername());
        result.setAgentName(agent.getRealName());
        result.setAgentPhone(agent.getPhone());
        result.setCompanyId(company.getId());
        result.setCompanyName(company.getCompanyName());
        result.setParentUserId(parent == null ? null : parent.getId());
        result.setParentUserName(parent == null ? null : displayName(parent));
        result.setActivationStatus(AgentActivationService.PREPARING);
        result.setPasswordSetupStatus(StringUtils.hasText(agent.getPassword()) ? "completed" : "pending");
        return result;
    }

    /**
     * 预创建申请对应的新代理账号。账号创建和申请状态更新分离，管理员仍需回到审核弹窗确认绑定。
     * 同一申请重复点击时通过申请行锁和 agent_user_id 幂等返回，不重复创建账号。
     */
    @Transactional(rollbackFor = Exception.class)
    public StoreAgentUpgradeAgentAccountVO createAgentAccount(Long applicationId, StoreAgentUpgradeAgentAccountDTO dto) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许新增代理账号");
        }
        DistCompany company = companyService.getRequired(dto.getCompanyId());
        validateCompanyBinding(application, company);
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
        DistUser parent = findAutoParent(company, application.getTargetLevel(), application);
        DistUser agent = new DistUser();
        DistUserRoleType roleType = roleType(application.getTargetLevel());
        agent.setUsername(uniqueAgentUsername(application.getId(), dto.getUsername()));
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
        agent.setStatus(false);
        agent.setJobStatus("active");
        agent.setIsStoreEmployee(false);
        agent.setCreateBy(SecurityUtils.getUsername());
        if (StringUtils.hasText(dto.getPassword())) {
            agent.setPassword(SecurityUtils.encryptPassword(dto.getPassword().trim()));
        }
        // 该专用入口有意允许代理账号与来源门店复用手机号；普通 /dist-user 新增仍保持手机号唯一校验。
        if (!userService.save(agent) || agent.getId() == null) {
            throw new ServiceException("创建代理账号失败");
        }
        userService.refreshOrganizationRelations();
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
        return result;
    }

    private String uniqueAgentUsername(Long applicationId, String requested) {
        String base = StringUtils.hasText(requested) ? requested.trim() : "agent_" + applicationId;
        if (userService.count(new LambdaQueryWrapper<DistUser>().eq(DistUser::getUsername, base)) == 0) {
            return base;
        }
        String generated;
        do {
            generated = "agent_" + applicationId + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        } while (userService.count(new LambdaQueryWrapper<DistUser>().eq(DistUser::getUsername, generated)) > 0);
        return generated;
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
            activation.setCreateBy(SecurityUtils.getUsername());
        }
        activation.setCompanyId(company.getId());
        activation.setAgentLevel(company.getCompanyType());
        // 人工开通已有明确来源时保留原审计事实；待开通或无来源记录才绑定本次兑换申请。
        if (!StringUtils.hasText(activation.getQualificationSourceType())) {
            activation.setQualificationSourceType("referral_redemption");
            activation.setQualificationSourceId(application.getId());
        }
        activation.setUpdateBy(SecurityUtils.getUsername());
        if (activation.getId() == null) {
            activationMapper.insert(activation);
        } else {
            activationMapper.updateById(activation);
        }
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

    public List<DistRegionPromotionApplication> listApplications(String status, String targetLevel) {
        return applicationMapper.selectList(new LambdaQueryWrapper<DistRegionPromotionApplication>()
            .eq(StringUtils.hasText(status), DistRegionPromotionApplication::getStatus, status)
            .eq(StringUtils.hasText(targetLevel), DistRegionPromotionApplication::getTargetLevel, targetLevel)
            .orderByDesc(DistRegionPromotionApplication::getId));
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
        row.setTargetCompanyId(application.getTargetCompanyId());
        row.setAgentUserId(application.getAgentUserId());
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
        if (application.getTargetCompanyId() != null) {
            try {
                DistCompany company = companyService.getRequired(application.getTargetCompanyId());
                row.setTargetCompanyName(company.getCompanyName());
            } catch (ServiceException ignored) {
                // 主体可能已归档，列表仍需保留申请事实并展示主体 ID。
            }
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

    /** 返回审批抽屉所需的同区域公司和自动绑定上级预览。 */
    public Map<String, Object> bindingOptions(Long applicationId) {
        DistRegionPromotionApplication application = requireApplication(applicationId);
        List<Map<String, Object>> companies = new java.util.ArrayList<>();
        companyService.listOptions(application.getTargetLevel()).stream()
            .filter(item -> Objects.equals(trim(item.getProvinceName()), trim(application.getProvinceName()))
                && ((!CITY.equals(application.getTargetLevel()) && !DISTRICT.equals(application.getTargetLevel()))
                    || Objects.equals(trim(item.getCityName()), trim(application.getCityName())))
                && (!DISTRICT.equals(application.getTargetLevel()) || Objects.equals(trim(item.getDistrictName()), trim(application.getDistrictName()))))
            .forEach(item -> {
                Map<String, Object> option = optionMap(item.getId(), item.getLabel(), item.getCompanyName(), null);
                try {
                    DistCompany company = companyService.getRequired(item.getId());
                    DistUser parent = findAutoParent(company, application.getTargetLevel(), application);
                    if (parent != null) {
                        option.put("parentUserId", parent.getId());
                        option.put("parentUserName", displayName(parent));
                        option.put("parentRoleName", parent.getRoleType().getMessage());
                    } else {
                        // 上级代理尚未建立时仍返回主体选项，允许先创建代理账号再补组织关系。
                        option.put("parentNotice", "暂无上级代理，可先创建账号");
                    }
                } catch (ServiceException ignored) {
                    option.put("parentError", "当前主体组织链不完整，无法确定代理上级");
                }
                companies.add(option);
            });
        DistUserRoleType roleType = roleType(application.getTargetLevel());
        List<Map<String, Object>> agents = userService.list(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getRoleType, roleType).eq(DistUser::getStatus, false))
            .stream()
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
                    return true;
                } catch (ServiceException ignored) {
                    return false;
                }
            })
            .map(agent -> {
                Map<String, Object> option = optionMap(agent.getId(), displayName(agent), null, agent.getCompanyId());
                option.put("phone", agent.getPhone());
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
        Map<String, Object> parentPreview = null;
        if (companies.size() == 1) {
            Map<String, Object> selected = companies.get(0);
            if (selected.get("parentUserId") != null) {
                parentPreview = new LinkedHashMap<>();
                parentPreview.put("userId", selected.get("parentUserId"));
                parentPreview.put("userName", selected.get("parentUserName"));
                parentPreview.put("roleName", selected.get("parentRoleName"));
            }
        }
        result.put("parentPreview", parentPreview);
        if (companies.isEmpty()) {
            result.put("message", "当前申请区域暂无已启用的同级分公司主体，请先维护主体的省市区信息后再审核");
        } else if (companies.size() > 1) {
            result.put("message", "当前区域存在多个可用分公司主体，请选择实际承接业务的主体");
        }
        return result;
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
    private Map<String, Object> toPromotionRecordOverview(DistReferralRecord record, boolean eligibleForQualification) {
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
        result.put("countedForQualification", eligibleForQualification);
        result.put("ineligibleReason", ineligibleReason);
        result.put("rewardStatus", record.getSettleStatus());
        result.put("rewardAmountCents", record.getTotalBonusCents());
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
                                              Long sourceStoreId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (DistReferralRecord record : records) {
            DistStore store = storeService.getById(record.getRefereeStoreId());
            if (store == null || !hasValidArea(store, level)) continue;
            String key = areaKey(store, level);
            counts.merge(key, 1, Integer::sum);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        int maxAreaCount = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        int totalEligibleCount = counts.values().stream().mapToInt(Integer::intValue).sum();
        boolean canApply = maxAreaCount >= threshold && !hasSuccessfulLevel(sourceStoreId, level)
            && !hasPendingLevel(sourceStoreId, level);
        result.put("level", level);
        result.put("threshold", threshold);
        // currentCount 表示任一可申请行政区域当前可用的最高数量；totalEligibleCount 保留总量，
        // 防止不同区域的门店被错误相加后显示为可申请。
        result.put("currentCount", maxAreaCount);
        result.put("totalEligibleCount", totalEligibleCount);
        result.put("remainingCount", Math.max(0, threshold - maxAreaCount));
        result.put("canApply", canApply);
        result.put("areas", counts.entrySet().stream().map(entry -> {
            Map<String, Object> area = new LinkedHashMap<>();
            area.put("area", entry.getKey());
            area.put("availableStoreCount", entry.getValue());
            area.put("currentCount", entry.getValue());
            area.put("remainingCount", Math.max(0, threshold - entry.getValue()));
            area.put("eligible", entry.getValue() >= threshold);
            area.put("canApply", entry.getValue() >= threshold
                && !hasSuccessfulLevel(sourceStoreId, level) && !hasPendingLevel(sourceStoreId, level));
            return area;
        }).toList());
        return result;
    }

    private boolean sameArea(DistReferralRecord record, String level, RegionPromotionApplicationSaveDTO dto) {
        DistStore store = storeService.getById(record.getRefereeStoreId());
        if (store == null) return false;
        return Objects.equals(trim(dto.getProvinceName()), trim(store.getProvinceName()))
            && (!CITY.equals(level) && !DISTRICT.equals(level)
                || Objects.equals(trim(dto.getCityName()), trim(store.getCityName())))
            && (!DISTRICT.equals(level) || Objects.equals(trim(dto.getDistrictName()), trim(store.getDistrictName())));
    }

    private String areaKey(DistStore store, String level) {
        if (DISTRICT.equals(level)) return trim(store.getProvinceName()) + "/" + trim(store.getCityName()) + "/" + trim(store.getDistrictName());
        if (CITY.equals(level)) return trim(store.getProvinceName()) + "/" + trim(store.getCityName());
        return trim(store.getProvinceName());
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

    private void validateCompanyBinding(DistRegionPromotionApplication application, DistCompany company) {
        if (company == null || !"0".equals(company.getStatus())
            || !Objects.equals(application.getTargetLevel(), company.getCompanyType())
            || !Objects.equals(trim(application.getProvinceName()), trim(company.getProvinceName()))
            || (CITY.equals(application.getTargetLevel()) || DISTRICT.equals(application.getTargetLevel()))
                && !Objects.equals(trim(application.getCityName()), trim(company.getCityName()))
            || DISTRICT.equals(application.getTargetLevel())
                && !Objects.equals(trim(application.getDistrictName()), trim(company.getDistrictName()))) {
            throw new ServiceException("分公司层级或行政区域与申请不匹配");
        }
    }

    private void validateAgentBinding(DistRegionPromotionApplication application, DistCompany company, DistUser agent) {
        String expectedRole = roleType(application.getTargetLevel()).getCode();
        if (agent == null || agent.getRoleType() == null || !expectedRole.equals(agent.getRoleType().getCode())
            || !Objects.equals(company.getId(), agent.getCompanyId()) || Boolean.TRUE.equals(agent.getStatus())
            || !"active".equalsIgnoreCase(agent.getJobStatus())) {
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
        DistUser expectedParent = findAutoParent(company, application.getTargetLevel(), application);
        if (expectedParent == null ? parent != null : parent == null || !Objects.equals(parent.getId(), expectedParent.getId())) {
            throw new ServiceException("代理账号上级组织与分公司主体不匹配");
        }
    }

    private DistUser findAutoParent(DistCompany company, String targetLevel, DistRegionPromotionApplication application) {
        DistUserRoleType expectedRole;
        Long parentCompanyId = company == null ? null : company.getParentId();
        if (PROVINCE.equals(targetLevel)) {
            expectedRole = DistUserRoleType.ADMIN;
        } else if (CITY.equals(targetLevel)) {
            expectedRole = DistUserRoleType.PROVINCE_AGENT;
        } else {
            expectedRole = DistUserRoleType.CITY_AGENT;
        }
        LambdaQueryWrapper<DistUser> query = new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getRoleType, expectedRole)
            .eq(DistUser::getStatus, false)
            .orderByAsc(DistUser::getId)
            .last("LIMIT 1");
        if (!PROVINCE.equals(targetLevel)) {
            if (parentCompanyId == null) return null;
            query.eq(DistUser::getCompanyId, parentCompanyId);
        }
        DistUser parent = userService.getOne(query, false);
        if (parent == null) return null;
        if (application != null && expectedRole != DistUserRoleType.ADMIN
            && (!Objects.equals(trim(application.getProvinceName()), trim(parent.getProvinceName()))
            || (CITY.equals(targetLevel) || DISTRICT.equals(targetLevel))
                && !Objects.equals(trim(application.getCityName()), trim(parent.getCityName())))) {
            throw new ServiceException("自动匹配的代理上级行政区域与申请不一致，请先维护组织资料");
        }
        return parent;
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
            case PROVINCE_AGENT -> com.ruoyi.backend.enums.DistUserLevel.PROVINCE_AGENT;
            case CITY_AGENT -> com.ruoyi.backend.enums.DistUserLevel.CITY_AGENT;
            default -> com.ruoyi.backend.enums.DistUserLevel.DISTRICT_AGENT;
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
        return store != null && "0".equals(store.getStatus()) && "signed".equalsIgnoreCase(store.getContractStatus())
            && Objects.equals(trim(application.getProvinceName()), trim(store.getProvinceName()))
            && (!CITY.equals(application.getTargetLevel()) && !DISTRICT.equals(application.getTargetLevel())
                || Objects.equals(trim(application.getCityName()), trim(store.getCityName())))
            && (!DISTRICT.equals(application.getTargetLevel())
                || Objects.equals(trim(application.getDistrictName()), trim(store.getDistrictName())));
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

    private void validateArea(String level, RegionPromotionApplicationSaveDTO dto) {
        if (!StringUtils.hasText(dto.getProvinceName())
            || (CITY.equals(level) || DISTRICT.equals(level)) && !StringUtils.hasText(dto.getCityName())
            || DISTRICT.equals(level) && !StringUtils.hasText(dto.getDistrictName())) {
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
            || config.getDistrictThreshold() > MAX_THRESHOLD
            || config.getCityThreshold() > MAX_THRESHOLD
            || config.getProvinceThreshold() > MAX_THRESHOLD
            || config.getDistrictThreshold() >= config.getCityThreshold()
            || config.getCityThreshold() >= config.getProvinceThreshold()) {
            throw new ServiceException("区域公司资格门槛必须为正整数且严格递增");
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
