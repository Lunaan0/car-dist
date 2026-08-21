package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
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
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistRegionPromotionApplicationLogMapper;
import com.ruoyi.backend.mapper.DistRegionPromotionApplicationMapper;
import com.ruoyi.backend.mapper.DistAgentActivationMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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

    private final DistRegionPromotionApplicationMapper applicationMapper;
    private final DistRegionPromotionApplicationLogMapper logMapper;
    private final DistReferralRecordService referralRecordService;
    private final IDistStoreService storeService;
    private final IDistUserService userService;
    private final IDistCompanyService companyService;
    private final DistAgentActivationMapper activationMapper;
    private final ISysConfigService sysConfigService;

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
        List<DistReferralRecord> records = validUnconsumedRecords(sourceStore.getId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceStoreId", sourceStore.getId());
        result.put("ruleVersion", ruleVersion(config));
        result.put("levels", List.of(
            levelProgress(DISTRICT, config.getDistrictThreshold(), records),
            levelProgress(CITY, config.getCityThreshold(), records),
            levelProgress(PROVINCE, config.getProvinceThreshold(), records)));
        result.put("applications", listByStore(sourceStore.getId()));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public DistRegionPromotionApplication submit(Long userId, RegionPromotionApplicationSaveDTO dto) {
        DistStore sourceStore = requireSourceStore(userId);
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
        application.setCreateBy(SecurityUtils.getUsername());
        try {
            applicationMapper.insert(application);
        } catch (DuplicateKeyException duplicate) {
            throw new ServiceException("该门店当前级别已有申请或已兑换成功");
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
    public boolean approve(Long applicationId, RegionPromotionApprovalDTO dto) {
        DistRegionPromotionApplication application = requireApplicationForUpdate(applicationId);
        if (!PENDING.equals(application.getStatus())) {
            throw new ServiceException("当前申请状态不允许审批");
        }
        DistCompany company = companyService.getRequired(dto.getCompanyId());
        DistUser agent = userService.getById(dto.getAgentUserId());
        validateBinding(application, company, agent);
        List<DistReferralRecord> reserved = referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, applicationId));
        if (reserved.size() != application.getThresholdStoreCount()
            || reserved.stream().anyMatch(record -> !isValidRecord(record, application))) {
            releaseReserved(application);
            transition(application, INVALIDATED, currentOperatorId(), "admin", "审批前推荐门店事实已失效");
            return false;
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
        return true;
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

    /** 返回审批抽屉所需的同区域公司和已绑定同级代理账号。 */
    public Map<String, Object> bindingOptions(Long applicationId) {
        DistRegionPromotionApplication application = requireApplication(applicationId);
        List<Map<String, Object>> companies = companyService.listOptions(application.getTargetLevel()).stream()
            .filter(item -> Objects.equals(trim(item.getProvinceName()), trim(application.getProvinceName()))
                && ((!CITY.equals(application.getTargetLevel()) && !DISTRICT.equals(application.getTargetLevel()))
                    || Objects.equals(trim(item.getCityName()), trim(application.getCityName())))
                && (!DISTRICT.equals(application.getTargetLevel()) || Objects.equals(trim(item.getDistrictName()), trim(application.getDistrictName()))))
            .map(item -> optionMap(item.getId(), item.getLabel(), item.getCompanyName(), null))
            .toList();
        DistUserRoleType roleType = switch (application.getTargetLevel()) {
            case PROVINCE -> DistUserRoleType.PROVINCE_AGENT;
            case CITY -> DistUserRoleType.CITY_AGENT;
            default -> DistUserRoleType.DISTRICT_AGENT;
        };
        List<Map<String, Object>> agents = userService.list(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getRoleType, roleType).eq(DistUser::getStatus, false))
            .stream().map(item -> optionMap(item.getId(), Objects.toString(item.getRealName(), item.getUsername()), null,
                item.getCompanyId())).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("companies", companies);
        result.put("agents", agents);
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
        if (store == null || !"0".equals(store.getStatus())
            || !"signed".equalsIgnoreCase(store.getContractStatus())) {
            throw new ServiceException("门店状态正常且签署合作协议后才可以申请区域公司资格");
        }
        return store;
    }

    private List<DistReferralRecord> validUnconsumedRecords(Long sourceStoreId) {
        List<DistReferralRecord> records = referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerStoreId, sourceStoreId)
            .eq(DistReferralRecord::getReferralType, "store")
            .ne(DistReferralRecord::getRefereeStoreId, sourceStoreId)
            .eq(DistReferralRecord::getStoreSigned, 1)
            .notIn(DistReferralRecord::getStatus, List.of("cancelled", "reversed"))
            .isNull(DistReferralRecord::getPromotionReservedApplicationId)
            .isNull(DistReferralRecord::getPromotionConsumedApplicationId)
            .orderByAsc(DistReferralRecord::getStoreSignedTime)
            .orderByAsc(DistReferralRecord::getId));
        Set<Long> seenStoreIds = new HashSet<>();
        return records.stream().filter(record -> {
            DistStore store = record.getRefereeStoreId() == null ? null : storeService.getById(record.getRefereeStoreId());
            return store != null && "0".equals(store.getStatus())
                && "signed".equalsIgnoreCase(store.getContractStatus());
        }).filter(record -> record.getRefereeStoreId() != null
            && seenStoreIds.add(record.getRefereeStoreId())).toList();
    }

    private Map<String, Object> levelProgress(String level, int threshold, List<DistReferralRecord> records) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (DistReferralRecord record : records) {
            DistStore store = storeService.getById(record.getRefereeStoreId());
            if (store == null || !hasValidArea(store, level)) continue;
            String key = areaKey(store, level);
            counts.merge(key, 1, Integer::sum);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("level", level);
        result.put("threshold", threshold);
        result.put("areas", counts.entrySet().stream().map(entry -> Map.of(
            "area", entry.getKey(), "availableStoreCount", entry.getValue(),
            "eligible", entry.getValue() >= threshold)).toList());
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

    private void validateBinding(DistRegionPromotionApplication application, DistCompany company, DistUser agent) {
        if (company == null || !"0".equals(company.getStatus())
            || !Objects.equals(application.getTargetLevel(), company.getCompanyType())
            || !Objects.equals(trim(application.getProvinceName()), trim(company.getProvinceName()))
            || (CITY.equals(application.getTargetLevel()) || DISTRICT.equals(application.getTargetLevel()))
                && !Objects.equals(trim(application.getCityName()), trim(company.getCityName()))
            || DISTRICT.equals(application.getTargetLevel())
                && !Objects.equals(trim(application.getDistrictName()), trim(company.getDistrictName()))) {
            throw new ServiceException("分公司层级或行政区域与申请不匹配");
        }
        String expectedRole = switch (application.getTargetLevel()) {
            case PROVINCE -> DistUserRoleType.PROVINCE_AGENT.getCode();
            case CITY -> DistUserRoleType.CITY_AGENT.getCode();
            default -> DistUserRoleType.DISTRICT_AGENT.getCode();
        };
        if (agent == null || agent.getRoleType() == null || !expectedRole.equals(agent.getRoleType().getCode())
            || !Objects.equals(company.getId(), agent.getCompanyId()) || Boolean.TRUE.equals(agent.getStatus())) {
            throw new ServiceException("代理账号必须是已绑定该分公司的同级有效账号");
        }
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
        referralRecordService.update(new LambdaUpdateWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getPromotionReservedApplicationId, application.getId())
            .set(DistReferralRecord::getPromotionReservedApplicationId, null));
        application.setReservedStoreCount(0);
    }

    private void transition(DistRegionPromotionApplication application, String status, Long operatorId,
                            String operatorType, String reason) {
        String from = application.getStatus();
        application.setStatus(status);
        if (!PENDING.equals(status) && !APPROVED.equals(status)) application.setActiveKey(null);
        application.setUpdateBy(SecurityUtils.getUsername());
        if (REJECTED.equals(status)) application.setRejectedAt(LocalDateTime.now());
        if (CANCELLED.equals(status)) application.setCancelledAt(LocalDateTime.now());
        application.setDecisionReason(trim(reason));
        applicationMapper.updateById(application);
        appendLog(application, from, status, operatorType, operatorId, reason);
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

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
