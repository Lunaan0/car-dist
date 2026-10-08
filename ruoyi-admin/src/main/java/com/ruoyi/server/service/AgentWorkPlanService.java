package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.AgentWorkPlan;
import com.ruoyi.server.entity.domain.AgentWorkPlanLog;
import com.ruoyi.server.entity.domain.AgentWorkPlanPhoto;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.AgentWorkPlanActionDTO;
import com.ruoyi.server.entity.dto.AgentWorkPlanCompleteDTO;
import com.ruoyi.server.entity.dto.AgentWorkPlanSaveDTO;
import com.ruoyi.server.entity.vo.AgentWorkPlanSummaryVO;
import com.ruoyi.server.mapper.AgentWorkPlanLogMapper;
import com.ruoyi.server.mapper.AgentWorkPlanMapper;
import com.ruoyi.server.mapper.AgentWorkPlanPhotoMapper;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 代理工作计划的辖区校验、状态机、附件权限、日志及通知编排。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentWorkPlanService {
    /** 计划时间统一按业务口径的北京时间计算，不能随部署服务器时区漂移。 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Map<String, String> WORK_TYPE_NAMES = Map.of(
        "store_visit", "探店巡访", "operation_support", "经营帮扶", "sales_support", "销售协助",
        "training", "培训带教", "marketing_activity", "营销活动", "delivery_coordination", "交付协同",
        "after_sale_support", "售后协调", "other", "其他工作");
    private static final Set<String> WORK_TYPES = WORK_TYPE_NAMES.keySet();
    private static final Set<String> CANCELLABLE = Set.of("pending_review", "rejected", "approved", "in_progress");
    private static final String PHOTO_ROOT = "agent-work-plan";
    private static final long MAX_PHOTO_SIZE = 10L * 1024 * 1024;
    private static final long MAX_PHOTO_COUNT = 9L;
    private static final int LOG_REMARK_MAX_LENGTH = 500;

    private final AgentWorkPlanMapper planMapper;
    private final AgentWorkPlanLogMapper logMapper;
    private final AgentWorkPlanPhotoMapper photoMapper;
    private final DistStoreMapper storeMapper;
    private final AgentCompanyScopeService scopeService;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties storageProperties;
    private final ObjectMapper objectMapper;
    private final IBusinessOutboxService outboxService;

    public List<Map<String, Object>> stores(Long agentUserId) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(agentUserId, true);
        if (scope.getStoreIds().isEmpty()) {
            log.warn("代理工作计划辖区门店为空，agentUserId={}, roleType={}, companyId={}, companyCount={}, storeIdCount=0",
                agentUserId, scope.getAgent().getRoleType(), scope.getCompany().getId(), scope.getCompanyIds().size());
            return List.of();
        }
        List<Map<String, Object>> result = storeMapper.selectList(new LambdaQueryWrapper<DistStore>()
                .in(DistStore::getId, scope.getStoreIds()).eq(DistStore::getStatus, "0")
                .orderByAsc(DistStore::getStoreName).orderByAsc(DistStore::getId)).stream()
                // 查询条件由数据库保证，服务层再次过滤用于防止测试替身、缓存或异常 Mapper 实现把停用门店带入 App。
                .filter(store -> "0".equals(store.getStatus()))
                .sorted(java.util.Comparator.comparing(DistStore::getStoreName,
                    java.util.Comparator.nullsLast(String::compareToIgnoreCase))
                    .thenComparing(DistStore::getId, java.util.Comparator.nullsLast(Long::compareTo)))
                .map(store -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", store.getId()); row.put("storeName", store.getStoreName()); row.put("location", store.getLocation());
                    return row;
                }).toList();
        if (result.isEmpty()) {
            log.warn("代理工作计划辖区无启用门店，agentUserId={}, roleType={}, companyId={}, companyCount={}, storeIdCount={}",
                agentUserId, scope.getAgent().getRoleType(), scope.getCompany().getId(),
                scope.getCompanyIds().size(), scope.getStoreIds().size());
        } else {
            log.debug("代理工作计划辖区门店查询完成，agentUserId={}, roleType={}, companyId={}, companyCount={}, storeIdCount={}, enabledStoreCount={}",
                agentUserId, scope.getAgent().getRoleType(), scope.getCompany().getId(),
                scope.getCompanyIds().size(), scope.getStoreIds().size(), result.size());
        }
        return result;
    }

    public Map<String, Long> summary(Long agentUserId) {
        scopeService.resolve(agentUserId, true);
        LocalDateTime now = now();
        LocalDateTime dayStart = LocalDate.now(BUSINESS_ZONE).atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        AgentWorkPlanSummaryVO summary = planMapper.selectAppSummary(agentUserId, dayStart, dayEnd, now);
        Map<String, Long> result = new LinkedHashMap<>();
        result.put("today", summaryValue(summary == null ? null : summary.getToday()));
        result.put("pendingReview", summaryValue(summary == null ? null : summary.getPendingReview()));
        result.put("pendingExecution", summaryValue(summary == null ? null : summary.getPendingExecution()));
        result.put("inProgress", summaryValue(summary == null ? null : summary.getInProgress()));
        result.put("completed", summaryValue(summary == null ? null : summary.getCompleted()));
        result.put("overdue", summaryValue(summary == null ? null : summary.getOverdue()));
        return result;
    }

    public Page<Map<String, Object>> appPage(Long agentUserId, LocalDate date, YearMonth month, String type, String status,
                                              Long storeId, Integer current, Integer size) {
        scopeService.resolve(agentUserId, true);
        LambdaQueryWrapper<AgentWorkPlan> query = new LambdaQueryWrapper<AgentWorkPlan>()
            .eq(AgentWorkPlan::getAgentUserId, agentUserId)
            .eq(type != null && !type.isBlank(), AgentWorkPlan::getWorkType, type)
            .eq(storeId != null, AgentWorkPlan::getStoreId, storeId);
        applyStatus(query, status);
        if (date != null) {
            query.ge(AgentWorkPlan::getPlannedStartTime, date.atStartOfDay())
                .lt(AgentWorkPlan::getPlannedStartTime, date.plusDays(1).atStartOfDay())
                .orderByAsc(AgentWorkPlan::getPlannedStartTime)
                .orderByAsc(AgentWorkPlan::getId);
        } else {
            // 精确日期用于安排当天执行顺序；月份和全部历史优先显示最新计划，避免历史页落在最早记录。
            if (month != null) {
                query.ge(AgentWorkPlan::getPlannedStartTime, month.atDay(1).atStartOfDay())
                    .lt(AgentWorkPlan::getPlannedStartTime, month.plusMonths(1).atDay(1).atStartOfDay());
            }
            query.orderByDesc(AgentWorkPlan::getPlannedStartTime)
                .orderByDesc(AgentWorkPlan::getId);
        }
        return mapPage(planMapper.selectPage(page(current, size), query));
    }

    public Page<Map<String, Object>> adminPage(String agentName, String level, String storeName, String type,
                                                String status, LocalDate startDate, LocalDate endDate,
                                                Integer current, Integer size) {
        LambdaQueryWrapper<AgentWorkPlan> query = new LambdaQueryWrapper<AgentWorkPlan>()
            .like(agentName != null && !agentName.isBlank(), AgentWorkPlan::getAgentName, agentName)
            .eq(level != null && !level.isBlank(), AgentWorkPlan::getAgentLevel, level)
            .like(storeName != null && !storeName.isBlank(), AgentWorkPlan::getStoreName, storeName)
            .eq(type != null && !type.isBlank(), AgentWorkPlan::getWorkType, type)
            .ge(startDate != null, AgentWorkPlan::getPlannedStartTime, startDate == null ? null : startDate.atStartOfDay())
            .lt(endDate != null, AgentWorkPlan::getPlannedStartTime, endDate == null ? null : endDate.plusDays(1).atStartOfDay())
            .orderByDesc(AgentWorkPlan::getCreateTime);
        applyStatus(query, status);
        return mapPage(planMapper.selectPage(page(current, size), query));
    }

    public Map<String, Object> appDetail(Long agentUserId, Long id) {
        scopeService.resolve(agentUserId, true);
        AgentWorkPlan plan = requirePlan(id);
        if (!Objects.equals(plan.getAgentUserId(), agentUserId)) throw new ServiceException("无权查看该工作计划");
        return detail(plan);
    }

    public Map<String, Object> adminDetail(Long id) { return detail(requirePlan(id)); }

    @Transactional
    public Map<String, Object> create(Long agentUserId, AgentWorkPlanSaveDTO dto) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(agentUserId, true);
        validateSave(dto, true);
        String requestId = trim(dto.getRequestId());
        if (requestId == null) throw new ServiceException("创建请求号不能为空");
        AgentWorkPlan existing = findByRequestId(agentUserId, requestId);
        if (existing != null) return detail(existing);
        DistStore store = requireScopedStore(scope, dto.getStoreId());
        AgentWorkPlan plan = new AgentWorkPlan();
        fillBusiness(plan, dto, store);
        DistUser agent = scope.getAgent();
        plan.setPlanNo("AWP" + now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
            + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        plan.setRequestId(requestId);
        plan.setAgentUserId(agentUserId);
        plan.setAgentName(Objects.toString(agent.getRealName(), agent.getUsername()));
        plan.setAgentCompanyId(scope.getCompany().getId());
        plan.setAgentCompanyName(scope.getCompany().getCompanyName());
        plan.setAgentLevel(agent.getRoleType() == null ? null : agent.getRoleType().name().toLowerCase());
        plan.setStatus("pending_review"); plan.setReviewRound(1); plan.setVersion(0);
        plan.setCreateBy(plan.getAgentName()); plan.setUpdateBy(plan.getAgentName());
        try {
            planMapper.insert(plan);
        } catch (DuplicateKeyException ex) {
            // 同一创建请求并发到达时，唯一索引只允许一条记录；后到请求返回先到请求的结果。
            AgentWorkPlan concurrent = findByRequestId(agentUserId, requestId);
            if (concurrent != null) return detail(concurrent);
            throw ex;
        }
        log(plan, "create", "agent", agentUserId, plan.getAgentName(), null, "pending_review", "创建并提交审批");
        return detail(plan);
    }

    @Transactional
    public Map<String, Object> resubmit(Long agentUserId, Long id, AgentWorkPlanSaveDTO dto) {
        AgentCompanyScopeService.Scope scope = scopeService.resolve(agentUserId, true);
        AgentWorkPlan plan = requireOwned(agentUserId, id);
        requireVersion(dto.getVersion(), plan);
        if (!"rejected".equals(plan.getStatus())) throw changed();
        validateSave(dto, true);
        DistStore store = requireScopedStore(scope, dto.getStoreId());
        fillBusiness(plan, dto, store);
        int nextRound = plan.getReviewRound() + 1;
        plan.setStatus("pending_review"); plan.setReviewRound(nextRound);
        plan.setReviewerUserId(null); plan.setReviewerName(null); plan.setReviewedTime(null);
        plan.setReviewOpinion(null); plan.setRejectReason(null); plan.setVersion(plan.getVersion() + 1);
        int changed = planMapper.update(plan, new LambdaUpdateWrapper<AgentWorkPlan>()
            .eq(AgentWorkPlan::getId, id).eq(AgentWorkPlan::getAgentUserId, agentUserId)
            .eq(AgentWorkPlan::getStatus, "rejected").eq(AgentWorkPlan::getVersion, dto.getVersion()));
        if (changed != 1) throw changed();
        log(plan, "resubmit", "agent", agentUserId, plan.getAgentName(), "rejected", "pending_review", "修改后重新提交");
        return detail(requirePlan(id));
    }

    @Transactional
    public void approve(Long id, Integer version, String opinion, Long adminId, String adminName) {
        if (opinion != null && opinion.trim().length() > 500) throw new ServiceException("审批意见不能超过500字");
        AgentWorkPlan plan = requirePlan(id); requireVersion(version, plan);
        if (!"pending_review".equals(plan.getStatus()) || !plan.getPlannedEndTime().isAfter(now())) throw changed();
        LocalDateTime now = now();
        if (planMapper.review(id, "pending_review", "approved", version, adminId, adminName, now, opinion, null) != 1) throw changed();
        log(plan, "approve", "admin", adminId, adminName, "pending_review", "approved", opinion);
        String content = approvalContent(plan);
        appendNotification(plan, plan.getAgentUserId(), "approve", content);
        DistStore store = storeMapper.selectById(plan.getStoreId());
        if (store != null && store.getUserId() != null) {
            appendNotification(plan, store.getUserId(), "approve", content);
        }
    }

    @Transactional
    public void reject(Long id, Integer version, String reason, Long adminId, String adminName) {
        if (reason == null || reason.isBlank()) throw new ServiceException("驳回原因不能为空");
        if (reason.trim().length() > 500) throw new ServiceException("驳回原因不能超过500字");
        AgentWorkPlan plan = requirePlan(id); requireVersion(version, plan);
        if (!"pending_review".equals(plan.getStatus()) || !plan.getPlannedEndTime().isAfter(now())) throw changed();
        LocalDateTime now = now();
        if (planMapper.review(id, "pending_review", "rejected", version, adminId, adminName, now, null, reason.trim()) != 1) throw changed();
        log(plan, "reject", "admin", adminId, adminName, "pending_review", "rejected", reason.trim());
        appendNotification(plan, plan.getAgentUserId(), "reject", "计划已被驳回，原因：" + reason.trim());
    }

    @Transactional
    public void start(Long agentUserId, Long id, Integer version) {
        AgentWorkPlan plan = requireOwned(agentUserId, id); requireVersion(version, plan);
        transition(plan, "approved", "in_progress", agentUserId, plan.getAgentName(), null, "start");
    }

    @Transactional
    public void cancel(Long agentUserId, Long id, AgentWorkPlanActionDTO dto) {
        if (dto == null || dto.getReason() == null || dto.getReason().isBlank()) throw new ServiceException("取消原因不能为空");
        if (dto.getReason().trim().length() > 500) throw new ServiceException("取消原因不能超过500字");
        AgentWorkPlan plan = requireOwned(agentUserId, id); requireVersion(dto.getVersion(), plan);
        if (!CANCELLABLE.contains(plan.getStatus())) throw changed();
        String before = plan.getStatus();
        transition(plan, before, "cancelled", agentUserId, plan.getAgentName(), dto.getReason(), "cancel");
        if ("in_progress".equals(before)) {
            appendPhotoCleanup(plan, List.of(), "cancelled");
        }
        if ("approved".equals(before) || "in_progress".equals(before)) {
            DistStore store = storeMapper.selectById(plan.getStoreId());
            if (store != null && store.getUserId() != null) {
                appendNotification(plan, store.getUserId(), "cancel", "已审批的计划已取消：" + dto.getReason());
            }
        }
    }

    @Transactional
    public void complete(Long agentUserId, Long id, AgentWorkPlanCompleteDTO dto) {
        if (dto == null || dto.getCompletionSummary() == null || dto.getCompletionSummary().isBlank())
            throw new ServiceException("请填写完成总结");
        if (dto.getCompletionSummary().trim().length() > 2000
            || (dto.getDiscoveredIssues() != null && dto.getDiscoveredIssues().trim().length() > 1000)
            || (dto.getFollowUpActions() != null && dto.getFollowUpActions().trim().length() > 1000))
            throw new ServiceException("完成记录内容超过长度限制");
        // 与上传、移除照片共用计划行锁，避免照片校验通过后被并发删除，最终记录引用不存在的对象。
        AgentWorkPlan plan = requireOwnedForUpdate(agentUserId, id); requireVersion(dto.getVersion(), plan);
        if (!"in_progress".equals(plan.getStatus())) throw changed();
        if (dto.getPhotoObjectKeys() == null) throw new ServiceException("请上传至少一张现场照片");
        List<String> keys = dto.getPhotoObjectKeys().stream().distinct().toList();
        if (keys.isEmpty() || keys.size() > 9 || keys.size() != dto.getPhotoObjectKeys().size())
            throw new ServiceException("现场照片须为1到9张且不能重复");
        Set<String> registeredKeys = photoMapper.selectList(new LambdaQueryWrapper<AgentWorkPlanPhoto>()
            .eq(AgentWorkPlanPhoto::getPlanId, id).eq(AgentWorkPlanPhoto::getAgentUserId, agentUserId))
            .stream().map(AgentWorkPlanPhoto::getObjectKey).collect(java.util.stream.Collectors.toSet());
        for (String key : keys) {
            if (!registeredKeys.contains(key)) throw new ServiceException("照片未通过当前计划上传");
            validatePhotoKey(plan, key, true);
        }
        String json = writeJson(keys);
        int changed = planMapper.update(null, new LambdaUpdateWrapper<AgentWorkPlan>()
            .set(AgentWorkPlan::getStatus, "completed").set(AgentWorkPlan::getActualEndTime, now())
            .set(AgentWorkPlan::getCompletionSummary, dto.getCompletionSummary().trim())
            .set(AgentWorkPlan::getDiscoveredIssues, trim(dto.getDiscoveredIssues()))
            .set(AgentWorkPlan::getFollowUpActions, trim(dto.getFollowUpActions()))
            .set(AgentWorkPlan::getPhotoObjectKeys, json).set(AgentWorkPlan::getVersion, plan.getVersion() + 1)
            .eq(AgentWorkPlan::getId, id).eq(AgentWorkPlan::getAgentUserId, agentUserId)
            .eq(AgentWorkPlan::getStatus, "in_progress").eq(AgentWorkPlan::getVersion, dto.getVersion()));
        if (changed != 1) throw changed();
        log(plan, "complete", "agent", agentUserId, plan.getAgentName(), "in_progress", "completed", dto.getCompletionSummary());
        appendPhotoCleanup(plan, keys, "completed");
    }

    @Transactional
    public ObjectStorageUploadVo uploadPhoto(Long agentUserId, Long id, MultipartFile file) {
        AgentWorkPlan plan = requireOwnedForUpdate(agentUserId, id);
        // 现场照片是执行结果的一部分。仅允许在已开始执行后上传，避免待执行计划提前拼接
        // 与现场无关的对象键；完成接口再以该计划专属目录和对象存在性做二次校验。
        if (!"in_progress".equals(plan.getStatus())) throw new ServiceException("请先开始执行计划后再上传现场照片");
        String type = Objects.toString(file.getContentType(), "").toLowerCase();
        if (file.isEmpty() || file.getSize() > MAX_PHOTO_SIZE) throw new ServiceException("单张照片不能超过10MB");
        if (!Set.of("image/jpeg", "image/png", "image/webp").contains(type)) throw new ServiceException("仅支持JPEG、PNG、WEBP图片");
        long uploaded = photoMapper.selectCount(new LambdaQueryWrapper<AgentWorkPlanPhoto>()
            .eq(AgentWorkPlanPhoto::getPlanId, id));
        if (uploaded >= MAX_PHOTO_COUNT) throw new ServiceException("每个计划最多上传9张现场照片，请先移除不需要的照片");
        ObjectStorageUploadVo upload = objectStorageService.upload(file, photoFolder(plan), ObjectStorageAccessPolicy.PRIVATE);
        AgentWorkPlanPhoto photo = new AgentWorkPlanPhoto();
        photo.setPlanId(id); photo.setAgentUserId(agentUserId); photo.setObjectKey(upload.getObjectKey()); photo.setCreateTime(now());
        try {
            photoMapper.insert(photo);
        } catch (RuntimeException ex) {
            deletePhotoObjectQuietly(upload.getObjectKey());
            throw ex;
        }
        return upload;
    }

    @Transactional
    public void removePhoto(Long agentUserId, Long id, String objectKey) {
        AgentWorkPlan plan = requireOwnedForUpdate(agentUserId, id);
        if (!"in_progress".equals(plan.getStatus())) throw new ServiceException("当前计划不能移除现场照片");
        AgentWorkPlanPhoto photo = photoMapper.selectOne(new LambdaQueryWrapper<AgentWorkPlanPhoto>()
            .eq(AgentWorkPlanPhoto::getPlanId, id).eq(AgentWorkPlanPhoto::getAgentUserId, agentUserId)
            .eq(AgentWorkPlanPhoto::getObjectKey, objectKey));
        if (photo == null) throw new ServiceException("现场照片不存在或不属于当前计划");
        objectStorageService.delete(storageProperties.getPrivateBucket(), objectKey);
        photoMapper.deleteById(photo.getId());
    }

    public String appPhotoUrl(Long agentUserId, Long id, String objectKey) {
        AgentWorkPlan plan = requireOwned(agentUserId, id); validatePhotoKey(plan, objectKey, false);
        return objectStorageService.createPresignedPreviewUrl(storageProperties.getPrivateBucket(), objectKey);
    }

    /** 通过 App 自身的鉴权域名代理读取私有照片，避免把内部 RustFS 地址交给手机直连。 */
    public Path downloadPhoto(Long agentUserId, Long id, String objectKey) {
        AgentWorkPlan plan = requireOwned(agentUserId, id);
        validatePhotoKey(plan, objectKey, false);
        return objectStorageService.downloadPrivateObjectToTemporaryFile(
            storageProperties.getPrivateBucket(), objectKey);
    }

    public String adminPhotoUrl(Long id, String objectKey) {
        AgentWorkPlan plan = requirePlan(id); validatePhotoKey(plan, objectKey, false);
        return objectStorageService.createPresignedPreviewUrl(storageProperties.getPrivateBucket(), objectKey);
    }

    private void transition(AgentWorkPlan plan, String expected, String target, Long operatorId,
                            String operatorName, String remark, String action) {
        if (!expected.equals(plan.getStatus()) || planMapper.transition(plan.getId(), expected, target, plan.getVersion(),
            now(), remark, operatorId, operatorName) != 1) throw changed();
        log(plan, action, "agent", operatorId, operatorName, expected, target, remark);
    }

    private void validateSave(AgentWorkPlanSaveDTO dto, boolean requireFutureEnd) {
        if (dto == null || dto.getStoreId() == null || dto.getWorkType() == null || dto.getTitle() == null
            || dto.getWorkContent() == null || dto.getPlannedStartTime() == null || dto.getPlannedEndTime() == null)
            throw new ServiceException("计划字段不完整");
        if (dto.getTitle().trim().length() > 100 || dto.getWorkContent().trim().length() > 1000)
            throw new ServiceException("计划字段超过长度限制");
        if (!WORK_TYPES.contains(dto.getWorkType())) throw new ServiceException("工作类型无效");
        if (!dto.getPlannedEndTime().isAfter(dto.getPlannedStartTime())) throw new ServiceException("计划结束时间必须晚于开始时间");
        if (requireFutureEnd && !dto.getPlannedEndTime().isAfter(now())) throw new ServiceException("计划结束时间必须晚于当前时间");
    }

    private DistStore requireScopedStore(AgentCompanyScopeService.Scope scope, Long storeId) {
        if (!scope.getStoreIds().contains(storeId)) throw new ServiceException("目标门店不在当前代理辖区内");
        DistStore store = storeMapper.selectById(storeId);
        if (store == null || !"0".equals(store.getStatus())) throw new ServiceException("目标门店不存在或已停用");
        return store;
    }

    private void fillBusiness(AgentWorkPlan plan, AgentWorkPlanSaveDTO dto, DistStore store) {
        plan.setStoreId(store.getId()); plan.setStoreName(store.getStoreName()); plan.setStoreAddress(store.getLocation());
        plan.setWorkType(dto.getWorkType()); plan.setTitle(dto.getTitle().trim()); plan.setWorkContent(dto.getWorkContent().trim());
        plan.setPlannedStartTime(dto.getPlannedStartTime()); plan.setPlannedEndTime(dto.getPlannedEndTime());
    }

    private Map<String, Object> detail(AgentWorkPlan plan) {
        Map<String, Object> result = toMap(plan);
        result.put("logs", logMapper.selectList(new LambdaQueryWrapper<AgentWorkPlanLog>()
            .eq(AgentWorkPlanLog::getPlanId, plan.getId()).orderByAsc(AgentWorkPlanLog::getId)));
        result.put("photoObjectKeys", readKeys(plan.getPhotoObjectKeys()));
        return result;
    }

    private Map<String, Object> toMap(AgentWorkPlan p) {
        Map<String, Object> row = objectMapper.convertValue(p, new TypeReference<LinkedHashMap<String, Object>>() {});
        row.put("overdue", isOverdue(p, now()));
        return row;
    }

    private Page<Map<String, Object>> mapPage(Page<AgentWorkPlan> source) {
        Page<Map<String, Object>> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setRecords(source.getRecords().stream().map(this::toMap).toList()); return target;
    }

    private void applyStatus(LambdaQueryWrapper<AgentWorkPlan> query, String status) {
        if ("overdue".equals(status)) query.in(AgentWorkPlan::getStatus, "approved", "in_progress")
            .lt(AgentWorkPlan::getPlannedEndTime, now());
        else query.eq(status != null && !status.isBlank(), AgentWorkPlan::getStatus, status);
    }

    private AgentWorkPlan requirePlan(Long id) {
        AgentWorkPlan plan = planMapper.selectById(id);
        if (plan == null) throw new ServiceException("工作计划不存在"); return plan;
    }

    private AgentWorkPlan requireOwned(Long agentUserId, Long id) {
        scopeService.resolve(agentUserId, true);
        AgentWorkPlan plan = requirePlan(id);
        if (!Objects.equals(plan.getAgentUserId(), agentUserId)) throw new ServiceException("无权操作该工作计划"); return plan;
    }

    private AgentWorkPlan requireOwnedForUpdate(Long agentUserId, Long id) {
        scopeService.resolve(agentUserId, true);
        AgentWorkPlan plan = planMapper.selectByIdForUpdate(id);
        if (plan == null) throw new ServiceException("工作计划不存在");
        if (!Objects.equals(plan.getAgentUserId(), agentUserId)) throw new ServiceException("无权操作该工作计划");
        return plan;
    }

    private void requireVersion(Integer version, AgentWorkPlan plan) {
        if (version == null || !version.equals(plan.getVersion())) throw changed();
    }

    private ServiceException changed() { return new ServiceException("状态已变化，请刷新后重试"); }
    private LocalDateTime now() { return LocalDateTime.now(BUSINESS_ZONE); }
    private boolean isOverdue(AgentWorkPlan p, LocalDateTime now) { return Set.of("approved", "in_progress").contains(p.getStatus()) && p.getPlannedEndTime().isBefore(now); }
    private long summaryValue(Long value) { return value == null ? 0L : value; }
    private Page<AgentWorkPlan> page(Integer current, Integer size) { return new Page<>(current == null ? 1 : Math.max(1, current), size == null ? 10 : Math.max(1, Math.min(100, size))); }
    private String trim(String text) { return text == null || text.isBlank() ? null : text.trim(); }
    private String photoFolder(AgentWorkPlan plan) { return PHOTO_ROOT + "/" + plan.getAgentUserId() + "/" + plan.getId(); }

    private AgentWorkPlan findByRequestId(Long agentUserId, String requestId) {
        return planMapper.selectOne(new LambdaQueryWrapper<AgentWorkPlan>()
            .eq(AgentWorkPlan::getAgentUserId, agentUserId).eq(AgentWorkPlan::getRequestId, requestId));
    }

    private void deletePhotoObjectQuietly(String objectKey) {
        try { objectStorageService.delete(storageProperties.getPrivateBucket(), objectKey); }
        catch (Exception ignored) { }
    }

    private void validatePhotoKey(AgentWorkPlan plan, String key, boolean requireExists) {
        if (key == null || !key.startsWith(photoFolder(plan) + "/")) throw new ServiceException("照片不属于当前工作计划");
        if (!readKeys(plan.getPhotoObjectKeys()).contains(key) && !requireExists) throw new ServiceException("照片未被该计划引用");
        if (requireExists && !objectStorageService.exists(storageProperties.getPrivateBucket(), key)) throw new ServiceException("现场照片不存在，请重新上传");
    }

    private List<String> readKeys(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        try { return objectMapper.readValue(raw, new TypeReference<List<String>>() {}); }
        catch (Exception ex) { throw new ServiceException("计划照片数据格式错误"); }
    }
    private String writeJson(List<String> keys) {
        try { return objectMapper.writeValueAsString(keys); }
        catch (Exception ex) { throw new ServiceException("保存计划照片失败"); }
    }

    private void log(AgentWorkPlan plan, String action, String operatorType, Long operatorId, String operatorName,
                     String before, String after, String remark) {
        AgentWorkPlanLog item = new AgentWorkPlanLog(); item.setPlanId(plan.getId()); item.setAction(action);
        item.setOperatorType(operatorType); item.setOperatorId(operatorId); item.setOperatorName(operatorName);
        item.setBeforeStatus(before); item.setAfterStatus(after); item.setReviewRound(plan.getReviewRound());
        String normalizedRemark = trim(remark);
        if (normalizedRemark != null && normalizedRemark.length() > LOG_REMARK_MAX_LENGTH) {
            normalizedRemark = normalizedRemark.substring(0, LOG_REMARK_MAX_LENGTH);
        }
        item.setRemark(normalizedRemark); item.setCreateTime(now()); logMapper.insert(item);
    }

    private String approvalContent(AgentWorkPlan plan) {
        return "代理" + plan.getAgentName() + "的" + WORK_TYPE_NAMES.getOrDefault(plan.getWorkType(), plan.getWorkType())
            + "“" + plan.getTitle() + "”已审批通过，计划时间：" +
            plan.getPlannedStartTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    /**
     * 通知与计划状态处于同一事务：提交后由 Notification 责任域解析并派发，不能再使用 afterCommit
     * 回调，否则进程在提交后退出会永久丢失通知。
     */
    private void appendNotification(AgentWorkPlan plan, Long receiverId, String action, String content) {
        if (receiverId == null) {
            return;
        }
        String outId = plan.getId() + ":" + action + ":" + plan.getReviewRound() + ":" + receiverId;
        outboxService.appendPersonalScenePublish("agent_work_plan", plan.getId(), "agent_work_plan", receiverId,
            outId, "工作计划通知", content, "AGENT_WORK_PLAN", plan.getId());
    }

    /**
     * 只冻结保留照片的对象键；消费者按计划读取登记记录并删除未保留对象，避免生产者直接操作对象存储。
     */
    private void appendPhotoCleanup(AgentWorkPlan plan, List<String> retainedKeys, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("planId", plan.getId());
        payload.put("planVersion", plan.getVersion() + 1);
        payload.put("retainedKeys", retainedKeys == null ? List.of() : List.copyOf(retainedKeys));
        payload.put("reason", reason);
        outboxService.append("agent_work_plan", plan.getId(), "OBJECT_STORAGE_CLEANUP_REQUESTED",
            "agent-work-plan-photo-cleanup:" + plan.getId() + ":" + (plan.getVersion() + 1) + ":" + reason, payload);
    }
}
