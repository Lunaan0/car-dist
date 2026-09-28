package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistStoreAgentUpgradeApplicationService;
import com.ruoyi.server.service.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistAgentActivation;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistStoreAgentUpgradeApplication;
import com.ruoyi.server.entity.domain.DistStoreAgentUpgradeApplicationLog;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.StoreAgentUpgradeApplyDTO;
import com.ruoyi.server.entity.dto.StoreAgentUpgradeApprovalDTO;
import com.ruoyi.server.entity.dto.AppAgentPasswordSetupDTO;
import com.ruoyi.server.entity.dto.AppAgentPasswordSetupSmsDTO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistAgentActivationMapper;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistStoreAgentUpgradeApplicationMapper;
import com.ruoyi.server.mapper.DistStoreAgentUpgradeApplicationLogMapper;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.extend.service.AliyunSmsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 历史门店代理升级申请兼容服务。
 *
 * <p>申请查询、提交、撤销和审批已统一迁移到 {@link IDistRegionPromotionApplicationService}，
 * 本服务仅保留旧表的兼容能力以及已有代理账号密码设置流程，避免破坏历史客户端。</p>
 */
@Service
@RequiredArgsConstructor
public class DistStoreAgentUpgradeApplicationServiceImpl extends ServiceImpl<DistStoreAgentUpgradeApplicationMapper, DistStoreAgentUpgradeApplication> implements IDistStoreAgentUpgradeApplicationService {
    /** 兼容升级申请创建的代理账号也必须获得可用于分享的唯一推广码。 */
    @org.springframework.beans.factory.annotation.Autowired
    private PromotionCodeService promotionCodeService;

    public static final String PENDING = "pending";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";
    public static final String CANCELLED = "cancelled";
    private static final int DEFAULT_TARGET_ORDER_COUNT = 3;
    private static final String TARGET_ORDER_COUNT_KEY = "dist.store.agent.upgrade.target.order.count";

    private final DistStoreAgentUpgradeApplicationMapper applicationMapper;
    private final DistStoreAgentUpgradeApplicationLogMapper logMapper;
    private final DistAgentActivationMapper activationMapper;
    private final DistCompanyMapper companyMapper;
    private final IDistStoreService storeService;
    private final IDistUserService userService;
    private final IDistReferralRecordService referralRecordService;
    private final StorePersonnelApplicationNotificationService notificationService;
    private final ISysConfigService sysConfigService;
    private final RedisCache redisCache;
    private final AliyunSmsService aliyunSmsService;
    private final IDistRegionPromotionApplicationService regionPromotionService;
    private static final String SETUP_TOKEN_PREFIX = "app:agent:password:setup:";
    private static final String SETUP_SMS_SCENE = "store_agent_upgrade_password_setup";

    public Map<String, Object> overview(Long userId) {
        DistUser manager = requireStoreManager(userId);
        DistStore store = storeService.getById(manager.getStoreId());
        int count = validOrderCount(manager);
        int target = targetOrderCount();
        DistStoreAgentUpgradeApplication active = applicationMapper.selectOne(new LambdaQueryWrapper<DistStoreAgentUpgradeApplication>()
            .eq(DistStoreAgentUpgradeApplication::getStoreId, manager.getStoreId())
            .in(DistStoreAgentUpgradeApplication::getStatus, PENDING, APPROVED)
            .orderByDesc(DistStoreAgentUpgradeApplication::getId).last("LIMIT 1"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("storeId", manager.getStoreId());
        result.put("storeName", store == null ? null : store.getStoreName());
        result.put("qualifiedOrderCount", count);
        result.put("targetOrderCount", target);
        result.put("eligible", count >= target && active == null);
        result.put("agentLevelOptions", List.of(Map.of("code", "district", "name", "区县代理"), Map.of("code", "city", "name", "市级代理"), Map.of("code", "province", "name", "省级代理")));
        result.put("applicationStatus", active == null ? null : active.getStatus());
        result.put("agentUserId", active == null ? null : active.getAgentUserId());
        result.put("rejectReason", active == null ? null : active.getRejectReason());
        result.put("applications", listByStore(manager.getStoreId()));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public DistStoreAgentUpgradeApplication submit(Long userId, StoreAgentUpgradeApplyDTO dto) {
        DistUser manager = requireStoreManager(userId);
        int target = targetOrderCount();
        if (validOrderCount(manager) < target) throw new ServiceException("有效推广订单未达到申请门槛");
        Long storeId = manager.getStoreId();
        if (applicationMapper.selectCount(new LambdaQueryWrapper<DistStoreAgentUpgradeApplication>()
            .eq(DistStoreAgentUpgradeApplication::getStoreId, storeId).in(DistStoreAgentUpgradeApplication::getStatus, PENDING, APPROVED)) > 0) {
            throw new ServiceException("该门店已有处理中或已通过的代理申请");
        }
        DistStoreAgentUpgradeApplication application = new DistStoreAgentUpgradeApplication();
        application.setStoreId(storeId); application.setApplicantUserId(userId);
        application.setQualifiedOrderCount(validOrderCount(manager)); application.setTargetOrderCount(target);
        application.setRuleVersion("store-agent-v1");
        DistStore store = storeService.getById(storeId);
        application.setProvinceName(dto.getProvinceName() == null ? store == null ? null : store.getProvinceName() : dto.getProvinceName());
        application.setCityName(dto.getCityName() == null ? store == null ? null : store.getCityName() : dto.getCityName());
        application.setDistrictName(dto.getDistrictName() == null ? store == null ? null : store.getDistrictName() : dto.getDistrictName());
        application.setStatus(PENDING); application.setActiveKey(storeId + ":active"); application.setSubmittedAt(LocalDateTime.now());
        application.setCreateBy(String.valueOf(userId)); applicationMapper.insert(application);
        log(application.getId(), "submitted", userId, "门店提交代理升级申请");
        notificationService.notifyAgentUpgradeSubmitted(manager, application);
        return application;
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long userId, Long id) {
        DistUser manager = requireStoreManager(userId);
        DistStoreAgentUpgradeApplication app = requireOwned(id, manager.getStoreId());
        if (!PENDING.equals(app.getStatus())) throw new ServiceException("当前申请状态不允许撤销");
        app.setStatus(CANCELLED); app.setActiveKey(null); app.setUpdateBy(String.valueOf(userId)); app.setUpdateTime(LocalDateTime.now()); applicationMapper.updateById(app);
        log(id, "cancelled", userId, "门店撤销代理升级申请");
    }

    public List<DistStoreAgentUpgradeApplication> listByStore(Long storeId) {
        return applicationMapper.selectList(new LambdaQueryWrapper<DistStoreAgentUpgradeApplication>().eq(DistStoreAgentUpgradeApplication::getStoreId, storeId).orderByDesc(DistStoreAgentUpgradeApplication::getId));
    }

    public List<DistStoreAgentUpgradeApplication> list(String status) {
        LambdaQueryWrapper<DistStoreAgentUpgradeApplication> q = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) q.eq(DistStoreAgentUpgradeApplication::getStatus, status);
        return applicationMapper.selectList(q.orderByDesc(DistStoreAgentUpgradeApplication::getId));
    }

    public List<DistStoreAgentUpgradeApplication> list(String status, String phone) {
        List<DistStoreAgentUpgradeApplication> rows = list(status);
        if (phone == null || phone.isBlank()) return rows;
        String normalized = phone.trim();
        return rows.stream().filter(row -> {
            DistUser user = userService.getById(row.getApplicantUserId());
            return user != null && normalized.equals(user.getPhone());
        }).toList();
    }

    public Map<String, Object> page(String status, String phone, int pageNum, int pageSize) {
        List<DistStoreAgentUpgradeApplication> all = list(status, phone);
        int size = Math.max(1, Math.min(pageSize, 100));
        int page = Math.max(1, pageNum);
        int from = Math.min((page - 1) * size, all.size());
        int to = Math.min(from + size, all.size());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("records", all.subList(from, to)); result.put("total", all.size());
        result.put("pageNum", page); result.put("pageSize", size);
        return result;
    }

    public Map<String, Object> detail(Long id) {
        DistStoreAgentUpgradeApplication app = requireApplication(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("application", app);
        result.put("store", storeService.getById(app.getStoreId()));
        result.put("applicant", userService.getById(app.getApplicantUserId()));
        result.put("agent", app.getAgentUserId() == null ? null : userService.getById(app.getAgentUserId()));
        result.put("qualifiedOrderCount", app.getApplicantUserId() == null ? 0 : validOrderCount(userService.getById(app.getApplicantUserId())));
        result.put("logs", logMapper.selectList(new LambdaQueryWrapper<DistStoreAgentUpgradeApplicationLog>()
            .eq(DistStoreAgentUpgradeApplicationLog::getApplicationId, id)
            .orderByDesc(DistStoreAgentUpgradeApplicationLog::getId)));
        return result;
    }

    public Map<String, Object> options(String targetLevel) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("levels", List.of(Map.of("code", "district", "name", "区县代理"), Map.of("code", "city", "name", "市级代理"), Map.of("code", "province", "name", "省级代理")));
        Integer levelCode = "district".equals(targetLevel) ? DistUserLevel.DISTRICT_AGENT.getCode()
            : "city".equals(targetLevel) ? DistUserLevel.CITY_AGENT.getCode()
            : "province".equals(targetLevel) ? DistUserLevel.PROVINCE_AGENT.getCode() : null;
        result.put("parents", levelCode == null ? List.of() : userService.getParentOptions(levelCode, null));
        result.put("companies", targetLevel == null ? List.of() : companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, targetLevel).eq(DistCompany::getStatus, "0").orderByAsc(DistCompany::getId)));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long operatorId, Long id, StoreAgentUpgradeApprovalDTO dto) {
        DistStoreAgentUpgradeApplication app = applicationMapper.selectForUpdate(id);
        if (app == null) throw new ServiceException("代理升级申请不存在");
        if (!PENDING.equals(app.getStatus())) throw new ServiceException("当前申请状态不允许审批");
        DistUser applicant = userService.getById(app.getApplicantUserId());
        if (validOrderCount(applicant) < app.getTargetOrderCount()) throw new ServiceException("申请人的推广资格已失效");
        DistCompany company = companyMapper.selectById(dto.getCompanyId());
        DistUser manager = userService.getById(app.getApplicantUserId());
        if (company == null || !"0".equals(company.getStatus()) || manager == null) throw new ServiceException("公司或门店账号不存在");
        DistUserRoleType role = role(dto.getTargetLevel());
        if (!java.util.Objects.equals(company.getCompanyType(), dto.getTargetLevel())) throw new ServiceException("代理级别与公司主体不匹配");
        validateParent(dto, role, app);
        DistUser agent = userService.getOne(new LambdaQueryWrapper<DistUser>().eq(DistUser::getPhone, manager.getPhone()).eq(DistUser::getRoleType, role).last("LIMIT 1"));
        if (agent == null) {
            agent = new DistUser();
            agent.setUsername("agent_" + manager.getPhone() + "_" + System.currentTimeMillis() % 10000);
            agent.setRealName(manager.getRealName() == null ? manager.getUsername() : manager.getRealName());
            agent.setPhone(manager.getPhone()); agent.setRoleType(role); agent.setLevel(level(role)); agent.setParentId(dto.getParentId());
            agent.setCompanyId(company.getId()); agent.setStoreId(null); agent.setProvinceName(app.getProvinceName()); agent.setCityName(app.getCityName()); agent.setDistrictName(app.getDistrictName());
            agent.setStatus(false); agent.setJobStatus("active"); agent.setIsStoreEmployee(false); agent.setCreateBy("store-agent-upgrade");
            if (!userService.save(agent)) throw new ServiceException("创建代理账号失败");
            promotionCodeService.assignAgentCodeIfMissing(agent.getId());
            userService.refreshOrganizationRelations();
        }
        if (agent.getId() == null) throw new ServiceException("代理账号创建失败");
        DistAgentActivation activation = activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>().eq(DistAgentActivation::getUserId, agent.getId()).last("LIMIT 1"));
        if (activation == null) { activation = new DistAgentActivation(); activation.setUserId(agent.getId()); activation.setVersion(0); activation.setCreateBy("store-agent-upgrade"); }
        activation.setCompanyId(company.getId()); activation.setAgentLevel(dto.getTargetLevel()); activation.setActivationStatus(AgentActivationService.PREPARING); activation.setQualificationSourceType("store_agent_upgrade"); activation.setQualificationSourceId(app.getId());
        if (activation.getId() == null) activationMapper.insert(activation); else activationMapper.updateById(activation);
        app.setTargetLevel(dto.getTargetLevel()); app.setCompanyId(company.getId()); app.setAgentUserId(agent.getId()); app.setStatus(APPROVED); app.setApproverUserId(operatorId); app.setReviewedAt(LocalDateTime.now()); app.setUpdateBy(String.valueOf(operatorId)); applicationMapper.updateById(app);
        log(id, "approved", operatorId, "后台审核通过并创建代理账号:" + agent.getId());
        notificationService.notifyAgentUpgradeDecision(manager, app, true, null);
        scheduleSetupSms(app, manager);
    }

    public void sendSetupSms(AppAgentPasswordSetupSmsDTO dto) {
        if (regionPromotionService.isRegionSetupToken(dto == null ? null : dto.getSetupToken())) {
            regionPromotionService.sendSetupSms(dto);
            return;
        }
        String token = dto == null ? null : dto.getSetupToken();
        DistStoreAgentUpgradeApplication app = resolveSetupApplication(token, null);
        DistUser agent = userService.getById(app.getAgentUserId());
        if (agent == null || agent.getPhone() == null) throw new ServiceException("代理账号不存在");
        String code = newSetupCode();
        redisCache.setCacheObject(SETUP_TOKEN_PREFIX + token, List.of(String.valueOf(app.getId()), String.valueOf(app.getAgentUserId()), agent.getPhone(), code), 24, TimeUnit.HOURS);
        redisCache.setCacheObject(SETUP_TOKEN_PREFIX + code, List.of(String.valueOf(app.getId()), String.valueOf(app.getAgentUserId()), agent.getPhone(), code), 24, TimeUnit.HOURS);
        sendSetupSmsNow(app, agent, code);
    }

    public void resendSetupSms(Long applicationId) {
        DistStoreAgentUpgradeApplication app = requireApplication(applicationId);
        if (!APPROVED.equals(app.getStatus()) || app.getAgentUserId() == null) {
            throw new ServiceException("当前申请尚未创建可用代理账号");
        }
        DistUser agent = userService.getById(app.getAgentUserId());
        if (agent == null) throw new ServiceException("代理账号不存在");
        String token = UUID.randomUUID().toString().replace("-", "");
        String code = newSetupCode();
        redisCache.setCacheObject(SETUP_TOKEN_PREFIX + token,
            List.of(String.valueOf(app.getId()), String.valueOf(app.getAgentUserId()), agent.getPhone(), code), 24, TimeUnit.HOURS);
        redisCache.setCacheObject(SETUP_TOKEN_PREFIX + code,
            List.of(String.valueOf(app.getId()), String.valueOf(app.getAgentUserId()), agent.getPhone(), code), 24, TimeUnit.HOURS);
        sendSetupSmsNow(app, agent, code);
        log(app.getId(), "sms_sent", 0L, "后台重新发送代理首次设置密码短信");
    }

    @Transactional(rollbackFor = Exception.class)
    public void setupPassword(AppAgentPasswordSetupDTO dto) {
        if (dto == null || !java.util.Objects.equals(dto.getPassword(), dto.getConfirmPassword())) {
            throw new ServiceException("两次输入的密码不一致");
        }
        if (regionPromotionService.isRegionSetupToken(dto == null ? null : dto.getSetupToken())) {
            regionPromotionService.setupPassword(dto);
            return;
        }
        DistStoreAgentUpgradeApplication app = resolveSetupApplication(dto.getSetupToken(), dto.getSmsCode());
        userService.setInitialAppPassword(app.getAgentUserId(), dto.getPassword());
        redisCache.deleteObject(SETUP_TOKEN_PREFIX + dto.getSetupToken());
        redisCache.deleteObject(SETUP_TOKEN_PREFIX + dto.getSmsCode());
        log(app.getId(), "password_setup", app.getAgentUserId(), "代理账号完成首次密码设置");
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long operatorId, Long id, String reason) {
        DistStoreAgentUpgradeApplication app = requireApplication(id); if (!PENDING.equals(app.getStatus())) throw new ServiceException("当前申请状态不允许驳回");
        app.setStatus(REJECTED); app.setRejectReason(reason); app.setApproverUserId(operatorId); app.setReviewedAt(LocalDateTime.now()); app.setUpdateBy(String.valueOf(operatorId)); applicationMapper.updateById(app);
        log(id, "rejected", operatorId, reason);
        notificationService.notifyAgentUpgradeDecision(userService.getById(app.getApplicantUserId()), app, false, reason);
    }

    private int validOrderCount(DistUser user) {
        if (user == null || user.getStoreId() == null) return 0;
        return (int) referralRecordService.countStoreQualifiedOrders(user.getId(), user.getStoreId());
    }
    private int targetOrderCount() {
        try {
            String value = sysConfigService.selectConfigByKey(TARGET_ORDER_COUNT_KEY);
            int parsed = Integer.parseInt(value == null ? "" : value.trim());
            return parsed > 0 ? parsed : DEFAULT_TARGET_ORDER_COUNT;
        } catch (Exception ignored) {
            return DEFAULT_TARGET_ORDER_COUNT;
        }
    }
    private void scheduleSetupSms(DistStoreAgentUpgradeApplication app, DistUser manager) {
        Runnable task = () -> {
            String token = UUID.randomUUID().toString().replace("-", "");
            String code = newSetupCode();
            redisCache.setCacheObject(SETUP_TOKEN_PREFIX + token,
                List.of(String.valueOf(app.getId()), String.valueOf(app.getAgentUserId()), manager.getPhone(), code), 24, TimeUnit.HOURS);
            redisCache.setCacheObject(SETUP_TOKEN_PREFIX + code,
                List.of(String.valueOf(app.getId()), String.valueOf(app.getAgentUserId()), manager.getPhone(), code), 24, TimeUnit.HOURS);
            try {
                sendSetupSmsNow(app, userService.getById(app.getAgentUserId()), code);
                log(app.getId(), "sms_sent", 0L, "代理首次设置密码短信已发送");
            } catch (Exception ex) {
                log(app.getId(), "sms_failed", 0L, "代理首次设置密码短信发送失败：" + ex.getMessage());
                notificationService.notifyAgentUpgradePasswordSetupFailed(manager, app);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { task.run(); }
            });
        } else task.run();
    }
    private void sendSetupSmsNow(DistStoreAgentUpgradeApplication app, DistUser agent, String code) {
        if (agent == null || agent.getPhone() == null) throw new ServiceException("代理账号不存在");
        aliyunSmsService.sendSceneSms(SETUP_SMS_SCENE, agent.getPhone(),
            Map.of("code", code, "agentName", agent.getRealName() == null ? "代理" : agent.getRealName()),
            "store-agent-upgrade-password:" + app.getId());
    }
    private DistStoreAgentUpgradeApplication resolveSetupApplication(String token, String smsCode) {
        String lookup = token == null || token.isBlank() ? smsCode : token;
        if (lookup == null || lookup.isBlank()) throw new ServiceException("设置密码凭证不能为空");
        List<?> payload = redisCache.getCacheObject(SETUP_TOKEN_PREFIX + lookup);
        if (payload == null || payload.size() < 4) throw new ServiceException("设置密码凭证已过期");
        if (smsCode != null && !smsCode.equals(String.valueOf(payload.get(3)))) throw new ServiceException("短信验证码不正确");
        DistStoreAgentUpgradeApplication app = requireApplication(Long.valueOf(String.valueOf(payload.get(0))));
        if (!APPROVED.equals(app.getStatus()) || app.getAgentUserId() == null
            || !String.valueOf(app.getAgentUserId()).equals(String.valueOf(payload.get(1)))) {
            throw new ServiceException("设置密码凭证无效");
        }
        return app;
    }
    private String newSetupCode() { return String.format("%06d", Math.abs(UUID.randomUUID().hashCode()) % 1000000); }
    private DistUser requireStoreManager(Long id) { DistUser user = userService.getById(id); if (user == null || user.getRoleType() != DistUserRoleType.STORE || user.getStoreId() == null) throw new ServiceException("只有门店账号可以申请代理"); return user; }
    private DistStoreAgentUpgradeApplication requireApplication(Long id) { DistStoreAgentUpgradeApplication app = applicationMapper.selectById(id); if (app == null) throw new ServiceException("代理升级申请不存在"); return app; }
    private DistStoreAgentUpgradeApplication requireOwned(Long id, Long storeId) { DistStoreAgentUpgradeApplication app = requireApplication(id); if (!storeId.equals(app.getStoreId())) throw new ServiceException("无权操作该申请"); return app; }
    private DistUserRoleType role(String level) { return switch (level) { case "district" -> DistUserRoleType.DISTRICT_AGENT; case "city" -> DistUserRoleType.CITY_AGENT; case "province" -> DistUserRoleType.PROVINCE_AGENT; default -> throw new ServiceException("不支持的代理级别"); }; }
    private DistUserLevel level(DistUserRoleType role) { return switch (role) { case DISTRICT_AGENT -> DistUserLevel.DISTRICT_AGENT; case CITY_AGENT -> DistUserLevel.CITY_AGENT; case PROVINCE_AGENT -> DistUserLevel.PROVINCE_AGENT; default -> throw new ServiceException("不支持的代理级别"); }; }
    private void validateParent(StoreAgentUpgradeApprovalDTO dto, DistUserRoleType role, DistStoreAgentUpgradeApplication app) {
        if (role == DistUserRoleType.PROVINCE_AGENT) {
            if (dto.getParentId() != null) throw new ServiceException("省级代理不能绑定上级代理");
            return;
        }
        if (dto.getParentId() == null) throw new ServiceException("请选择合法的上级代理");
        DistUser parent = userService.getById(dto.getParentId());
        DistUserRoleType expected = role == DistUserRoleType.CITY_AGENT ? DistUserRoleType.PROVINCE_AGENT : DistUserRoleType.CITY_AGENT;
        if (parent == null || parent.getRoleType() != expected || Boolean.TRUE.equals(parent.getStatus())) throw new ServiceException("上级代理不存在或层级不匹配");
        if (role == DistUserRoleType.CITY_AGENT && app.getProvinceName() != null && !app.getProvinceName().equals(parent.getProvinceName())) throw new ServiceException("上级代理区域不匹配");
        if (role == DistUserRoleType.DISTRICT_AGENT && app.getCityName() != null && !app.getCityName().equals(parent.getCityName())) throw new ServiceException("上级代理区域不匹配");
    }
    private void log(Long applicationId, String eventType, Long operatorId, String detail) { DistStoreAgentUpgradeApplicationLog item = new DistStoreAgentUpgradeApplicationLog(); item.setApplicationId(applicationId); item.setEventType(eventType); item.setOperatorUserId(operatorId); item.setDetail(detail); item.setCreateTime(LocalDateTime.now()); logMapper.insert(item); }
}
