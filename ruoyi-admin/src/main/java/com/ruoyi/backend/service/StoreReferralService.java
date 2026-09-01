package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistCompanySaveDTO;
import com.ruoyi.backend.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.backend.entity.vo.DistCompanyOptionVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * 荐店业务的统一编排服务。
 *
 * <p>门店档案、门店主体、门店账号、荐店事实和 Outbox 事件属于同一条业务链，必须参与调用方的同一事务。
 * 本服务不提供额外接口层，避免把跨表一致性拆散到账号服务、门店服务和奖励服务中。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoreReferralService {

    public static final String EVENT_STORE_REFERRAL_RECONCILE_REQUESTED =
        "STORE_REFERRAL_RECONCILE_REQUESTED";
    private static final String REFERRAL_RULE_VERSION = "store_referral_v2";
    private static final String RECONCILIATION_VERSION = "v1";
    private static final Pattern REGION_CODE_PATTERN = Pattern.compile("\\d{2}|\\d{4}|\\d{6}");

    private final DistStoreMapper storeMapper;
    private final DistUserMapper userMapper;
    private final DistReferralRecordService referralRecordService;
    private final IDistCompanyService companyService;
    private final DistributorEligibilityService distributorEligibilityService;
    private final DistAccessScopeService accessScopeService;
    private final BusinessOutboxService businessOutboxService;
    private final ObjectMapper objectMapper;
    private final PlatformTransactionManager transactionManager;
    /**
     * 对账采用进程内主键游标跳过本轮已检查的数据，避免固定从最小 ID 开始时，异常旧数据占满每个批次。
     * 应用重启后游标归零是刻意设计：旧异常数据仍会被周期性复核，但不会在单次进程生命周期内阻塞后续门店。
     */
    private final AtomicLong reconciliationCursor = new AtomicLong(0L);

    /**
     * 后台新增门店账号前创建门店档案和门店公司主体，并把生成的主键回填到 DTO。
     * 外层账号服务已开启事务，因此后续账号或荐店记录创建失败时，这里的两项写入也会整体回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public void prepareStoreForNewAccount(DistUserManageSaveDTO dto) {
        if (!DistUserRoleType.STORE.getCode().equals(dto.getRoleType()) || dto.getStoreId() != null) {
            return;
        }
        String storeName = normalize(dto.getStoreName());
        String storeLocation = normalize(dto.getStoreLocation());
        if (storeName == null) {
            throw new ServiceException("新增门店账号时门店名称不能为空");
        }
        if (storeLocation == null) {
            throw new ServiceException("新增门店账号时门店地址不能为空");
        }
        // 新版后台会同时提交省、市、区县和完整地址；旧客户端只提交完整地址时继续兼容。
        String provinceName = normalize(dto.getProvinceName());
        String cityName = normalize(dto.getCityName());
        String districtName = normalize(dto.getDistrictName());
        if ((cityName != null && provinceName == null) || (districtName != null && cityName == null)) {
            throw new ServiceException("门店行政区域填写不完整，请按省、市、区县顺序选择");
        }
        if ((normalize(dto.getProvinceCode()) != null || normalize(dto.getCityCode()) != null
            || normalize(dto.getDistrictCode()) != null) && (provinceName == null || cityName == null)) {
            throw new ServiceException("门店行政区域名称与编码不完整，请按省、市顺序选择");
        }
        validateRegionCodes(dto.getProvinceCode(), dto.getCityCode(), dto.getDistrictCode());
        if (storeMapper.selectCount(new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getStoreName, storeName)) > 0) {
            throw new ServiceException("门店名称已存在");
        }
        DistUser parent = dto.getParentId() == null ? null : userMapper.selectById(dto.getParentId());
        Long companyParentId = resolveStoreCompanyParentId(parent);
        requireEligibleReferrer(dto.getStoreReferrerUserId(), true);

        provinceName = firstText(provinceName, parent == null ? null : parent.getProvinceName());
        cityName = firstText(cityName, parent == null ? null : parent.getCityName());
        districtName = firstText(districtName, parent == null ? null : parent.getDistrictName());
        String contractUrl = normalize(dto.getStoreContractUrl());
        DistStore store = new DistStore();
        store.setStoreName(storeName);
        store.setLocation(storeLocation);
        store.setContractUrl(contractUrl);
        store.setProvinceName(provinceName);
        store.setCityName(cityName);
        store.setDistrictName(districtName);
        store.setReferrerUserId(dto.getStoreReferrerUserId());
        store.setDistrictControlStatus("pending");
        store.setContractStatus(contractUrl == null ? "unsigned" : "pending");
        if (contractUrl != null) {
            // 后台创建账号时一并提交的证明和后续补传保持同一版本语义，审核端无需为存量入口做特殊判断。
            store.setContractProofVersion(1);
            store.setContractProofSubmittedAt(LocalDateTime.now());
        }
        store.setStatus("0");
        store.setCreateBy(SecurityUtils.getUsername());
        store.setCreateTime(LocalDateTime.now());
        try {
            if (storeMapper.insert(store) != 1) {
                throw new ServiceException("创建门店档案失败");
            }
        } catch (DuplicateKeyException duplicate) {
            // 应用层查重用于友好提示，数据库唯一索引用于阻止两个并发请求创建同名门店。
            throw new ServiceException("门店名称已存在");
        }

        DistCompanySaveDTO company = new DistCompanySaveDTO();
        company.setParentId(companyParentId);
        company.setCompanyType("store");
        company.setCompanyName(storeName);
        company.setShortName(storeName);
        company.setRegisteredAddress(storeLocation);
        company.setProvinceName(provinceName);
        company.setCityName(cityName);
        company.setDistrictName(districtName);
        company.setLegalPersonName(normalize(dto.getRealName()));
        company.setLegalPersonIdCardNo(normalize(dto.getIdCardNo()));
        company.setLegalPersonPhone(normalize(dto.getPhone()));
        company.setStoreId(store.getId());
        company.setStatus("0");
        company.setRemark("新增门店账号时自动创建，电子签约前可在公司主体管理中补充证照和签章配置");
        dto.setStoreId(store.getId());
        dto.setCompanyId(companyService.saveCompany(company));
    }

    /**
     * 校验前端级联选择提交的行政区编码，防止绕过级联控件后写入跨省、市、区县的组合。
     * 编码为空时保留旧客户端兼容；只要提交了任一编码，就要求编码层级完整且父子前缀一致。
     */
    private void validateRegionCodes(String provinceCode, String cityCode, String districtCode) {
        String province = normalize(provinceCode);
        String city = normalize(cityCode);
        String district = normalize(districtCode);
        if (province == null && city == null && district == null) {
            return;
        }
        if ((province != null && city == null) || (city != null && province == null)
            || (district != null && city == null)) {
            throw new ServiceException("门店行政区编码填写不完整，请按省、市、区县顺序选择");
        }
        if ((province != null && !REGION_CODE_PATTERN.matcher(province).matches())
            || (city != null && !REGION_CODE_PATTERN.matcher(city).matches())
            || (district != null && !REGION_CODE_PATTERN.matcher(district).matches())) {
            throw new ServiceException("门店行政区编码格式不正确");
        }
        if ((province != null && province.length() != 2)
            || (city != null && city.length() != 4)
            || (district != null && district.length() != 6)) {
            throw new ServiceException("门店行政区编码层级不正确");
        }
        if ((city != null && !city.startsWith(province))
            || (district != null && !district.startsWith(city))) {
            throw new ServiceException("门店行政区编码归属关系不正确");
        }
    }

    /**
     * 门店有区域代理时沿用代理账号代表的区县主体；尚无代理时挂到集团根主体，
     * 使门店账号可以先创建并等待后续区域代理配置，同时保留合同所需的门店主体。
     */
    private Long resolveStoreCompanyParentId(DistUser parent) {
        if (parent != null) {
            if (parent.getCompanyId() == null) {
                throw new ServiceException("请先为门店上级账号绑定区县公司主体");
            }
            return parent.getCompanyId();
        }
        List<DistCompanyOptionVO> groups = companyService.listOptions("group");
        return groups.stream()
            .filter(item -> item.getParentId() == null)
            .map(DistCompanyOptionVO::getId)
            .findFirst()
            .orElseThrow(() -> new ServiceException("请先维护集团根主体，再创建无上级门店账号"));
    }

    /**
     * 门店账号落库后绑定门店，并在有推荐人时创建唯一荐店事实。账号已经启用时追加合同准备事件；
     * 事件使用门店级稳定幂等键，重复启用或事务重试不会创建第二条事件。
     */
    @Transactional(rollbackFor = Exception.class)
    public void initializeStoreReferral(DistUser storeAccount, Long referrerUserId) {
        initialize(storeAccount, referrerUserId, true, false);
    }

    /** 后台候选列表和保存校验共用同一业务资格判断。 */
    public boolean isEligibleReferrer(DistUser referrer) {
        try {
            validateCurrentEligibility(referrer);
            return true;
        } catch (ServiceException exception) {
            return false;
        }
    }

    /**
     * 校验推荐人。后台请求必须额外执行数据范围校验；定时补偿没有登录上下文，只核验当前业务资格。
     */
    public DistUser requireEligibleReferrer(Long referrerUserId, boolean enforceAccessScope) {
        if (referrerUserId == null) {
            return null;
        }
        if (enforceAccessScope) {
            accessScopeService.assertUserAccessible(referrerUserId, true);
        }
        DistUser referrer = userMapper.selectById(referrerUserId);
        validateCurrentEligibility(referrer);
        return referrer;
    }

    /**
     * 每次只处理有限数量的明确缺失记录。无效推荐人或账号关联异常只记录告警，不推断推荐关系、也不自动发奖，
     * 以便运营根据门店 ID 和推荐人 ID 进行人工复核。
     */
    public synchronized int reconcileMissingReferrals(int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, 500));
        long cursor = reconciliationCursor.get();
        List<DistStore> stores = selectReconciliationCandidates(cursor, limit);
        if (stores.isEmpty() && cursor > 0) {
            reconciliationCursor.set(0L);
            stores = selectReconciliationCandidates(0L, limit);
        }

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        int repaired = 0;
        for (DistStore candidate : stores) {
            try {
                Boolean completed = transaction.execute(status -> reconcileOneStore(candidate.getId()));
                if (Boolean.TRUE.equals(completed)) {
                    repaired++;
                }
            } catch (RuntimeException exception) {
                log.warn("荐店补偿跳过不满足自动处理条件的数据，storeId={}, userId={}, referrerUserId={}, reason={}",
                    candidate.getId(), candidate.getUserId(), candidate.getReferrerUserId(), exception.getMessage());
            } finally {
                // 无论成功、数据异常还是事务回滚，都推进游标，确保当前批次不会长期饿死后续记录。
                reconciliationCursor.set(candidate.getId());
            }
        }
        return repaired;
    }

    private List<DistStore> selectReconciliationCandidates(long afterId, int limit) {
        return storeMapper.selectList(new LambdaQueryWrapper<DistStore>()
            .gt(afterId > 0, DistStore::getId, afterId)
            .isNotNull(DistStore::getReferrerUserId)
            .isNull(DistStore::getReferralRecordId)
            .orderByAsc(DistStore::getId)
            .last("LIMIT " + limit));
    }

    private boolean reconcileOneStore(Long storeId) {
        // 候选查询和实际修复之间可能发生并发变化，必须在独立事务中重新读取并再次确认缺失状态。
        DistStore store = storeMapper.selectById(storeId);
        if (store == null || store.getReferrerUserId() == null || store.getReferralRecordId() != null) {
            return false;
        }
        DistUser account = store.getUserId() == null ? null : userMapper.selectById(store.getUserId());
        if (account == null || account.getRoleType() != DistUserRoleType.STORE
            || !store.getId().equals(account.getStoreId())) {
            log.warn("荐店补偿跳过账号关联异常数据，storeId={}, userId={}, referrerUserId={}",
                store.getId(), store.getUserId(), store.getReferrerUserId());
            return false;
        }
        // initialize 内的记录创建、门店回写和 Outbox 追加必须全部成功，否则 REQUIRES_NEW 事务整体回滚。
        initialize(account, store.getReferrerUserId(), false, true);
        return true;
    }

    private void initialize(DistUser storeAccount, Long referrerUserId,
                            boolean enforceAccessScope, boolean reconciliation) {
        if (storeAccount == null || storeAccount.getRoleType() != DistUserRoleType.STORE
            || storeAccount.getStoreId() == null) {
            return;
        }
        DistStore store = storeMapper.selectById(storeAccount.getStoreId());
        if (store == null) {
            throw new ServiceException("门店档案不存在");
        }
        DistUser referrer = requireEligibleReferrer(referrerUserId, enforceAccessScope);
        store.setUserId(storeAccount.getId());
        store.setReferrerUserId(referrerUserId);
        if (referrer != null) {
            DistReferralRecord record = findOrCreateRecord(store, storeAccount, referrer,
                reconciliation ? "store-referral-reconcile" : SecurityUtils.getUsername());
            store.setReferralRecordId(record.getId());
        }
        store.setUpdateBy(reconciliation ? "store-referral-reconcile" : SecurityUtils.getUsername());
        store.setUpdateTime(LocalDateTime.now());
        if (storeMapper.updateById(store) != 1) {
            throw new ServiceException("绑定门店账号失败");
        }

        if (reconciliation) {
            businessOutboxService.append("DIST_STORE", store.getId(),
                EVENT_STORE_REFERRAL_RECONCILE_REQUESTED,
                "STORE-REFERRAL-RECONCILE:" + RECONCILIATION_VERSION + ":" + store.getId(),
                Map.of("storeId", store.getId(), "userId", storeAccount.getId(),
                    "reconciliationVersion", RECONCILIATION_VERSION));
        } else if (!Boolean.TRUE.equals(storeAccount.getStatus())) {
            businessOutboxService.append("DIST_STORE", store.getId(), "STORE_ACCOUNT_ENABLED",
                "STORE-ACCOUNT-ENABLED:" + store.getId(),
                Map.of("storeId", store.getId(), "userId", storeAccount.getId()));
        }
    }

    private DistReferralRecord findOrCreateRecord(DistStore store, DistUser account,
                                                   DistUser referrer, String createBy) {
        String businessNo = "STORE-REFERRAL:" + store.getId();
        DistReferralRecord existing = referralRecordService.getOne(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getBusinessNo, businessNo)
                .last("LIMIT 1"), false);
        if (existing != null) {
            assertReferralRecordMatches(existing, store, account, referrer);
            return existing;
        }
        Long qualificationOrderId = referrer.getRoleType() == DistUserRoleType.OWNER
            ? distributorEligibilityService.qualificationSourceOrderId(referrer.getId()) : null;
        DistReferralRecord record = new DistReferralRecord();
        record.setBusinessNo(businessNo);
        record.setReferrerId(referrer.getId());
        // 区域公司资格归属于推荐发生时的来源门店；以后负责人或组织父链变化也不能改写历史推荐口径。
        record.setReferrerStoreId(referrer.getRoleType() == DistUserRoleType.STORE
            ? referrer.getStoreId() : null);
        record.setPromotionCode(referrer.getPromotionCode());
        record.setQualificationOrderId(qualificationOrderId);
        record.setBindUserId(account.getId());
        record.setBindTime(LocalDateTime.now());
        record.setReferralType("store");
        record.setRefereeUserId(account.getId());
        record.setRefereeStoreId(store.getId());
        record.setRefereeName(account.getRealName());
        record.setRefereePhone(account.getPhone());
        record.setStoreName(store.getStoreName());
        record.setStoreSigned(0);
        record.setBonusPaid(0);
        record.setStatus("pending");
        record.setSettleStatus("pending");
        record.setRuleVersion(REFERRAL_RULE_VERSION);
        record.setRuleSnapshot(buildReferralSnapshot(referrer, qualificationOrderId));
        record.setCreateBy(createBy);
        try {
            if (!referralRecordService.save(record)) {
                throw new ServiceException("创建推荐新店记录失败");
            }
            return record;
        } catch (DuplicateKeyException duplicate) {
            DistReferralRecord concurrent = referralRecordService.getOne(
                new LambdaQueryWrapper<DistReferralRecord>()
                    .eq(DistReferralRecord::getBusinessNo, businessNo)
                    .last("LIMIT 1"), false);
            if (concurrent != null) {
                assertReferralRecordMatches(concurrent, store, account, referrer);
                return concurrent;
            }
            throw duplicate;
        }
    }

    private void assertReferralRecordMatches(DistReferralRecord record, DistStore store,
                                             DistUser account, DistUser referrer) {
        String expectedBusinessNo = "STORE-REFERRAL:" + store.getId();
        if (!"store".equals(record.getReferralType())
            || !Objects.equals(store.getId(), record.getRefereeStoreId())
            || !Objects.equals(account.getId(), record.getRefereeUserId())
            || !Objects.equals(referrer.getId(), record.getReferrerId())
            || !expectedBusinessNo.equals(record.getBusinessNo())) {
            throw new ServiceException("荐店记录与门店、门店账号或推荐人关系不一致，请人工核查");
        }
    }

    private void validateCurrentEligibility(DistUser referrer) {
        if (referrer == null || Boolean.TRUE.equals(referrer.getStatus())
            || !"active".equalsIgnoreCase(referrer.getJobStatus())) {
            throw new ServiceException("推荐人不存在、账号已停用或当前不在岗");
        }
        if (referrer.getRoleType() == DistUserRoleType.OWNER) {
            distributorEligibilityService.assertCanPromote(referrer);
            return;
        }
        if (referrer.getRoleType() == DistUserRoleType.SALESMAN) {
            return;
        }
        if (referrer.getRoleType() != DistUserRoleType.STORE) {
            throw new ServiceException("推荐新店的人只能是有效分销客户、在岗业务员或已签约门店");
        }
        DistStore referrerStore = referrer.getStoreId() == null
            ? null : storeMapper.selectById(referrer.getStoreId());
        if (referrerStore == null || !"0".equals(referrerStore.getStatus())
            || !"signed".equalsIgnoreCase(referrerStore.getContractStatus())) {
            throw new ServiceException("推荐新店的门店必须状态正常且已签署合作合同");
        }
    }

    private String buildReferralSnapshot(DistUser referrer, Long qualificationOrderId) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("version", REFERRAL_RULE_VERSION);
        snapshot.put("referrerRole", referrer.getRoleType().getCode());
        snapshot.put("qualificationSource", switch (referrer.getRoleType()) {
            case OWNER -> "owner_purchase_deposit";
            case SALESMAN -> "active_salesman";
            case STORE -> "signed_store";
            default -> "unsupported";
        });
        if (qualificationOrderId != null) {
            snapshot.put("qualificationOrderId", qualificationOrderId);
        }
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("荐店规则快照生成失败");
        }
    }

    private String firstText(String primary, String fallback) {
        String normalized = normalize(primary);
        return normalized == null ? normalize(fallback) : normalized;
    }

    private String normalize(String value) {
        return StringUtils.isBlank(value) ? null : value.trim();
    }
}
