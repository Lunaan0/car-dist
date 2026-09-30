package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistEquityGrant;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistEquityGrantPageDTO;
import com.ruoyi.server.entity.dto.DistEquityGrantSaveDTO;
import com.ruoyi.server.entity.dto.DistEquityGrantRevokeDTO;
import com.ruoyi.server.entity.dto.DistEquityTargetPageDTO;
import com.ruoyi.server.entity.vo.DistEquityGrantExportVO;
import com.ruoyi.server.entity.vo.DistEquitySummaryVO;
import com.ruoyi.server.entity.vo.DistEquityTargetVO;
import com.ruoyi.server.entity.vo.DistEquityGrantVO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.mapper.DistEquityGrantMapper;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.server.service.IDistEquityGrantService;
import com.ruoyi.server.service.SalesmanBusinessNotificationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.defaultString;
import static org.apache.commons.lang3.StringUtils.trim;

@Service
@RequiredArgsConstructor
public class DistEquityGrantServiceImpl extends ServiceImpl<DistEquityGrantMapper, DistEquityGrant> implements IDistEquityGrantService {

    private static final String STATUS_PENDING_EFFECTIVE = "pending_effective";
    private static final String STATUS_LOCKED = "locked";
    private static final String STATUS_ACTIVE = "active";
    private static final String STATUS_REVOKED = "revoked";
    private static final String GRANT_SUBJECT = "总部";
    private static final String OFFICIAL_NOTICE = "平台无偿向门店、区县代理、市级代理、省级代理赠送对应额度期权股权，赠送额度由总部后台统一录入核定；所赠股权绑定合作主体，享有公司上市后资本增值分红权益，依据企业上市估值核算股权收益，股权相关权益规则最终以平台官方公示为准；股权不可私下交易转让，权益仅限合作存续期间有效。";
    private static final List<DistUserLevel> ELIGIBLE_LEVELS = List.of(
        DistUserLevel.STORE,
        DistUserLevel.DISTRICT_AGENT,
        DistUserLevel.CITY_AGENT,
        DistUserLevel.PROVINCE_AGENT
    );

    private final DistUserMapper distUserMapper;
    private final DistStoreMapper distStoreMapper;
    private final SalesmanBusinessNotificationService salesmanBusinessNotificationService;

    /**
     * 总部分页查询股权期权发放记录，查询前先把库中状态同步到当前自然日对应的状态。
     */
    @Override
    public IPage<DistEquityGrantVO> listPage(DistEquityGrantPageDTO query) {
        assertEquityPermission("dist:equity:list");
        syncCurrentGrantStatuses();
        Page<DistEquityGrant> page = new Page<>(PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100));
        return page(page, buildGrantQueryWrapper(query)).convert(this::toGrantVO);
    }

    /**
     * 导出或列表查询场景复用同一套筛选逻辑，保证分页和非分页结果口径一致。
     */
    @Override
    public List<DistEquityGrant> listByQuery(DistEquityGrantPageDTO query) {
        assertEquityPermission("dist:equity:export");
        syncCurrentGrantStatuses();
        return list(buildGrantQueryWrapper(query));
    }

    @Override
    public List<DistEquityGrantExportVO> listExportRows(DistEquityGrantPageDTO query) {
        return listByQuery(query).stream().map(this::toExportRow).toList();
    }

    private DistEquityGrantExportVO toExportRow(DistEquityGrant grant) {
        DistEquityGrantExportVO vo = new DistEquityGrantExportVO();
        vo.setGrantNo(grant.getGrantNo());
        vo.setBatchNo(grant.getBatchNo());
        vo.setGrantSubject(grant.getGrantSubject());
        vo.setGrantedBy(grant.getGrantedBy());
        vo.setTargetName(grant.getTargetName());
        vo.setTargetUsername(grant.getTargetUsername());
        vo.setTargetPhone(grant.getTargetPhone());
        vo.setTargetLevelText(resolveLevelText(grant.getTargetLevel()));
        vo.setRegionText(buildRegionText(grant));
        vo.setStoreName(grant.getStoreName());
        vo.setEquityAmount(grant.getEquityAmount());
        vo.setOptionAmount(grant.getOptionAmount());
        vo.setShareQuantity(grant.getShareQuantity());
        vo.setEffectiveDate(grant.getEffectiveDate());
        vo.setLockMonths(grant.getLockMonths());
        vo.setUnlockDate(grant.getUnlockDate());
        vo.setPayoutCondition(grant.getPayoutCondition());
        vo.setGrantStatusText(resolveGrantStatusText(grant.getGrantStatus()));
        vo.setSupplementaryRemark(grant.getSupplementaryRemark());
        vo.setRemark(grant.getRemark());
        vo.setCreateTime(grant.getCreateTime());
        return vo;
    }

    private String buildRegionText(DistEquityGrant grant) {
        String regionText = java.util.stream.Stream.of(
                grant.getProvinceName(), grant.getCityName(), grant.getDistrictName())
            .map(org.apache.commons.lang3.StringUtils::trimToNull)
            .filter(Objects::nonNull)
            .collect(Collectors.joining("/"));
        return regionText.isEmpty() ? "-" : regionText;
    }

    private String resolveLevelText(Integer level) {
        if (level == null) {
            return "-";
        }
        return switch (level) {
            case 2 -> "门店";
            case 3 -> "区县代";
            case 4 -> "市代";
            case 5 -> "省代";
            case 6 -> "总部";
            default -> "未知";
        };
    }

    private String resolveGrantStatusText(String status) {
        if (STATUS_PENDING_EFFECTIVE.equals(status)) {
            return "待生效";
        }
        if (STATUS_LOCKED.equals(status)) {
            return "锁定中";
        }
        if (STATUS_ACTIVE.equals(status)) {
            return "已生效";
        }
        return status == null ? "-" : status;
    }

    /**
     * 查看单条发放记录详情时也同步状态，避免明细页看到的状态与列表页不一致。
     */
    @Override
    public DistEquityGrantVO getGrantInfo(Long id) {
        assertEquityPermission("dist:equity:query");
        syncCurrentGrantStatuses();
        DistEquityGrant grant = getById(id);
        if (grant == null) {
            throw new ServiceException("股权期权记录不存在");
        }
        return toGrantVO(grant);
    }

    private DistEquityGrantVO toGrantVO(DistEquityGrant grant) {
        DistEquityGrantVO vo = new DistEquityGrantVO();
        BeanUtils.copyProperties(grant, vo);
        return vo;
    }

    /**
     * 汇总看板直接基于全量发放记录聚合，用于展示发放规模、人数和当前状态分布。
     */
    @Override
    public DistEquitySummaryVO getSummary() {
        assertEquityPermission("dist:equity:query");
        syncCurrentGrantStatuses();
        List<DistEquityGrant> grants = list(new LambdaQueryWrapper<DistEquityGrant>()
            .select(
                DistEquityGrant::getId,
                DistEquityGrant::getTargetUserId,
                DistEquityGrant::getEquityAmount,
                DistEquityGrant::getOptionAmount,
                DistEquityGrant::getShareQuantity,
                DistEquityGrant::getGrantStatus
            ));
        DistEquitySummaryVO summary = new DistEquitySummaryVO();
        summary.setTotalGrantCount((long) grants.size());
        summary.setTotalRecipientCount(grants.stream()
            .map(DistEquityGrant::getTargetUserId)
            .filter(Objects::nonNull)
            .distinct()
            .count());
        summary.setTotalEquityAmount(sumAmount(grants.stream().map(DistEquityGrant::getEquityAmount).toList()));
        summary.setTotalOptionAmount(sumAmount(grants.stream().map(DistEquityGrant::getOptionAmount).toList()));
        summary.setTotalShareQuantity(sumAmount(grants.stream().map(DistEquityGrant::getShareQuantity).toList(), 4));
        summary.setPendingCount(grants.stream().filter(item -> STATUS_PENDING_EFFECTIVE.equals(item.getGrantStatus())).count());
        summary.setLockedCount(grants.stream().filter(item -> STATUS_LOCKED.equals(item.getGrantStatus())).count());
        summary.setActiveCount(grants.stream().filter(item -> STATUS_ACTIVE.equals(item.getGrantStatus())).count());
        summary.setOfficialNotice(OFFICIAL_NOTICE);
        return summary;
    }

    /**
     * 可发放对象分页查询只允许命中门店及代理层级，并补齐上级和门店快照信息。
     */
    @Override
    public IPage<DistEquityTargetVO> listTargetPage(DistEquityTargetPageDTO query) {
        assertEquityPermission("dist:equity:query");
        Page<DistUser> page = new Page<>(PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100));
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(DistUser::getLevel, ELIGIBLE_LEVELS);
        wrapper.and(StringUtils.isNotEmpty(query.getKeyword()), item -> item
            .like(DistUser::getRealName, query.getKeyword())
            .or()
            .like(DistUser::getUsername, query.getKeyword())
            .or()
            .like(DistUser::getPhone, query.getKeyword()));
        if (query.getLevel() != null) {
            DistUserLevel level = resolveEligibleLevel(query.getLevel());
            wrapper.eq(DistUser::getLevel, level);
        }
        wrapper.orderByDesc(DistUser::getLevel)
            .orderByDesc(DistUser::getCreateTime)
            .orderByAsc(DistUser::getId);
        IPage<DistUser> userPage = distUserMapper.selectPage(page, wrapper);
        return mapTargetPage(userPage);
    }

    /**
     * 批量新增发放记录时，为每个合作主体冻结一份当时的身份快照，避免后续组织变更影响历史记录。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addGrant(DistEquityGrantSaveDTO dto) {
        assertEquityPermission("dist:equity:add");
        validateGrantInput(dto, true);
        List<DistUser> targets = loadTargetUsers(dto.getTargetUserIds());
        String batchNo = generateBatchNo();
        String operator = SecurityUtils.getUsername();
        int index = 1;
        List<DistEquityGrant> grants = new ArrayList<>();
        Map<Long, DistStore> storeMap = loadStoreMap(targets.stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
        for (DistUser target : targets) {
            DistEquityGrant grant = new DistEquityGrant();
            grant.setGrantNo(generateGrantNo(index++));
            grant.setBatchNo(batchNo);
            grant.setTargetUserId(target.getId());
            // 发放对象的层级、门店和区域信息都要固化进记录里，后续组织调整不能倒灌历史权益台账。
            fillTargetSnapshot(grant, target, storeMap.get(target.getStoreId()));
            applyGrantPayload(grant, dto, operator);
            grants.add(grant);
        }
        if (!saveBatch(grants)) {
            throw new ServiceException("新增股权期权发放记录失败");
        }
        // 同一批权益可能发放给多个主体，通知服务会自动过滤非业务员和关闭权益通知的业务员。
        grants.forEach(salesmanBusinessNotificationService::notifyBenefitGranted);
    }

    /**
     * 编辑仅允许改动发放额度和时间等业务字段，目标主体快照保持原样不变。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editGrant(DistEquityGrantSaveDTO dto) {
        assertEquityPermission("dist:equity:edit");
        validateGrantInput(dto, false);
        if (dto.getId() == null) {
            throw new ServiceException("记录ID不能为空");
        }
        DistEquityGrant grant = getById(dto.getId());
        if (grant == null) {
            throw new ServiceException("股权期权记录不存在");
        }
        if (STATUS_REVOKED.equals(grant.getGrantStatus())) {
            throw new ServiceException("已作废的股权期权记录不能修改");
        }
        String previousGrantStatus = grant.getGrantStatus();
        String operator = SecurityUtils.getUsername();
        grant.setEquityAmount(normalizeAmount(dto.getEquityAmount()));
        grant.setOptionAmount(normalizeAmount(dto.getOptionAmount()));
        grant.setShareQuantity(normalizeAmount(dto.getShareQuantity(), 4));
        grant.setEffectiveDate(dto.getEffectiveDate());
        grant.setLockMonths(defaultLockMonths(dto.getLockMonths()));
        grant.setUnlockDate(resolveUnlockDate(dto.getEffectiveDate(), defaultLockMonths(dto.getLockMonths())));
        grant.setPayoutCondition(trim(dto.getPayoutCondition()));
        grant.setOfficialNotice(OFFICIAL_NOTICE);
        grant.setGrantStatus(resolveGrantStatus(grant.getEffectiveDate(), grant.getUnlockDate()));
        grant.setGrantSubject(GRANT_SUBJECT);
        grant.setGrantedBy(operator);
        grant.setSupplementaryRemark(trim(dto.getSupplementaryRemark()));
        grant.setRemark(trim(dto.getRemark()));
        grant.setUpdateBy(operator);
        LambdaUpdateWrapper<DistEquityGrant> update = new LambdaUpdateWrapper<DistEquityGrant>()
            .eq(DistEquityGrant::getId, grant.getId())
            .eq(DistEquityGrant::getGrantStatus, previousGrantStatus)
            .set(DistEquityGrant::getEquityAmount, grant.getEquityAmount())
            .set(DistEquityGrant::getOptionAmount, grant.getOptionAmount())
            .set(DistEquityGrant::getShareQuantity, grant.getShareQuantity())
            .set(DistEquityGrant::getEffectiveDate, grant.getEffectiveDate())
            .set(DistEquityGrant::getLockMonths, grant.getLockMonths())
            .set(DistEquityGrant::getUnlockDate, grant.getUnlockDate())
            .set(DistEquityGrant::getPayoutCondition, grant.getPayoutCondition())
            .set(DistEquityGrant::getOfficialNotice, grant.getOfficialNotice())
            .set(DistEquityGrant::getGrantStatus, grant.getGrantStatus())
            .set(DistEquityGrant::getGrantSubject, grant.getGrantSubject())
            .set(DistEquityGrant::getGrantedBy, grant.getGrantedBy())
            .set(DistEquityGrant::getSupplementaryRemark, grant.getSupplementaryRemark())
            .set(DistEquityGrant::getRemark, grant.getRemark())
            .set(DistEquityGrant::getUpdateBy, operator);
        if (grant.getUpdateTime() == null) {
            update.isNull(DistEquityGrant::getUpdateTime);
        } else {
            update.eq(DistEquityGrant::getUpdateTime, grant.getUpdateTime());
        }
        if (getBaseMapper().update(null, update) != 1) {
            throw new ServiceException("股权期权记录已被其他操作修改，请刷新后重试");
        }
        // 编辑后的权益金额、有效期和状态均会影响门店端可见台账，使用独立事件键触发一次更新提醒。
        salesmanBusinessNotificationService.notifyBenefitChanged(getById(grant.getId()), "updated");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revokeGrant(DistEquityGrantRevokeDTO dto) {
        assertEquityPermission("dist:equity:remove");
        List<Long> ids = dto.getIds().stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw new ServiceException("请选择需要作废的记录");
        }
        if (count(new LambdaQueryWrapper<DistEquityGrant>().in(DistEquityGrant::getId, ids)) != ids.size()) {
            throw new ServiceException("存在不存在的股权期权记录");
        }
        boolean updated = update(new LambdaUpdateWrapper<DistEquityGrant>()
            .in(DistEquityGrant::getId, ids)
            .ne(DistEquityGrant::getGrantStatus, STATUS_REVOKED)
            .set(DistEquityGrant::getGrantStatus, STATUS_REVOKED)
            .set(DistEquityGrant::getRevokeReason, trim(dto.getReason()))
            .set(DistEquityGrant::getRevokedBy, SecurityUtils.getUsername())
            .set(DistEquityGrant::getRevokedTime, LocalDateTime.now())
            .set(DistEquityGrant::getUpdateBy, SecurityUtils.getUsername()));
        if (!updated) {
            throw new ServiceException("存在已作废的股权期权记录，请刷新后重试");
        }
        // 批量作废需要按单条权益记录派发，确保每个持有人及其所属门店都能收到对应提醒。
        ids.stream().map(this::getById).filter(Objects::nonNull)
            .forEach(grant -> salesmanBusinessNotificationService.notifyBenefitChanged(grant, "revoked"));
    }

    /**
     * 股权期权台账由总部统一管理，但功能访问以角色已分配的模块权限为准。
     *
     * <p>不能额外要求账号绑定总部层级分销成员，否则已获授权的总部财务账号会在进入页面后被错误拦截。
     * 控制器和服务层均执行同一项权限校验，避免通过其他调用路径绕过接口授权。</p>
     */
    private void assertEquityPermission(String permission) {
        if (SecurityUtils.hasPermi(permission)) {
            return;
        }
        throw new ServiceException("当前账号无股权期权管理权限");
    }

    /**
     * 列表筛选围绕编号、对象、门店、状态和生效区间展开，统一用于分页和导出。
     */
    private LambdaQueryWrapper<DistEquityGrant> buildGrantQueryWrapper(DistEquityGrantPageDTO query) {
        LambdaQueryWrapper<DistEquityGrant> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(StringUtils.isNotEmpty(query.getKeyword()), item -> item
            .like(DistEquityGrant::getGrantNo, query.getKeyword())
            .or()
            .like(DistEquityGrant::getTargetName, query.getKeyword())
            .or()
            .like(DistEquityGrant::getTargetUsername, query.getKeyword())
            .or()
            .like(DistEquityGrant::getTargetPhone, query.getKeyword())
            .or()
            .like(DistEquityGrant::getStoreName, query.getKeyword()));
        wrapper.eq(query.getTargetLevel() != null, DistEquityGrant::getTargetLevel, query.getTargetLevel());
        wrapper.eq(StringUtils.isNotEmpty(query.getGrantStatus()), DistEquityGrant::getGrantStatus, query.getGrantStatus());
        wrapper.like(StringUtils.isNotEmpty(query.getBatchNo()), DistEquityGrant::getBatchNo, query.getBatchNo());
        wrapper.ge(query.getEffectiveDateStart() != null, DistEquityGrant::getEffectiveDate, query.getEffectiveDateStart());
        wrapper.le(query.getEffectiveDateEnd() != null, DistEquityGrant::getEffectiveDate, query.getEffectiveDateEnd());
        wrapper.orderByDesc(DistEquityGrant::getCreateTime)
            .orderByDesc(DistEquityGrant::getId);
        return wrapper;
    }

    /**
     * 把候选发放对象补造成前端选择器所需结构，避免页面再为上级或门店名称逐条补查。
     */
    private IPage<DistEquityTargetVO> mapTargetPage(IPage<DistUser> userPage) {
        Page<DistEquityTargetVO> page = new Page<>(userPage.getCurrent(), userPage.getSize(), userPage.getTotal());
        List<DistUser> users = userPage.getRecords();
        if (users.isEmpty()) {
            page.setRecords(Collections.emptyList());
            return page;
        }
        Map<Long, DistStore> storeMap = loadStoreMap(users.stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
        Map<Long, DistUser> parentMap = loadUserMap(users.stream().map(DistUser::getParentId).collect(Collectors.toSet()));
        List<DistEquityTargetVO> records = users.stream().map(user -> {
            DistEquityTargetVO vo = new DistEquityTargetVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setRealName(user.getRealName());
            vo.setPhone(user.getPhone());
            vo.setLevel(user.getLevel() != null ? user.getLevel().getCode() : null);
            DistUser parent = parentMap.get(user.getParentId());
            vo.setParentName(parent == null ? "-" : resolveDisplayName(parent));
            vo.setStoreId(user.getStoreId());
            DistStore store = storeMap.get(user.getStoreId());
            vo.setStoreName(store == null ? "-" : defaultString(store.getStoreName()));
            vo.setStatus(user.getStatus());
            vo.setJobStatus(user.getJobStatus());
            vo.setProvinceName(user.getProvinceName());
            vo.setCityName(user.getCityName());
            vo.setDistrictName(user.getDistrictName());
            return vo;
        }).toList();
        page.setRecords(records);
        return page;
    }

    /**
     * 统一校验录入参数，至少保证股权、期权、份额三者有一项为正值。
     */
    private void validateGrantInput(DistEquityGrantSaveDTO dto, boolean createScene) {
        if (dto == null) {
            throw new ServiceException("发放参数不能为空");
        }
        BigDecimal equityAmount = normalizeAmount(dto.getEquityAmount());
        BigDecimal optionAmount = normalizeAmount(dto.getOptionAmount());
        BigDecimal shareQuantity = normalizeAmount(dto.getShareQuantity(), 4);
        if (equityAmount.compareTo(BigDecimal.ZERO) <= 0
            && optionAmount.compareTo(BigDecimal.ZERO) <= 0
            && shareQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException("股权额度、期权额度、赠送份额至少填写一项且必须大于0");
        }
        if (dto.getEffectiveDate() == null) {
            throw new ServiceException("生效日期不能为空");
        }
        if (dto.getLockMonths() != null && dto.getLockMonths() < 0) {
            throw new ServiceException("锁定期不能小于0");
        }
        if (createScene) {
            if (dto.getTargetUserIds() == null || dto.getTargetUserIds().isEmpty()) {
                throw new ServiceException("请选择需要发放的合作主体");
            }
        }
    }

    /**
     * 按前端选择顺序加载发放对象，并过滤掉不允许接收股权的层级。
     */
    private List<DistUser> loadTargetUsers(List<Long> targetUserIds) {
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>(targetUserIds);
        List<DistUser> users = distUserMapper.selectBatchIds(distinctIds);
        if (users.size() != distinctIds.size()) {
            throw new ServiceException("存在无效的合作主体，请刷新后重试");
        }
        Map<Long, DistUser> userMap = users.stream().collect(Collectors.toMap(DistUser::getId, item -> item));
        List<DistUser> ordered = new ArrayList<>();
        for (Long id : distinctIds) {
            ordered.add(userMap.get(id));
        }
        for (DistUser user : ordered) {
            if (user.getLevel() == null || !ELIGIBLE_LEVELS.contains(user.getLevel())) {
                throw new ServiceException("仅支持向省代、市代、区县代、门店发放股权期权");
            }
        }
        return ordered;
    }

    /**
     * 固化发放对象的组织快照，后续报表和明细都直接读这里而不是回表查实时组织结构。
     */
    private void fillTargetSnapshot(DistEquityGrant grant, DistUser user, DistStore store) {
        grant.setTargetUserId(user.getId());
        grant.setTargetLevel(user.getLevel() != null ? user.getLevel().getCode() : null);
        grant.setTargetRoleType(user.getRoleType() != null ? user.getRoleType().getCode() : null);
        grant.setTargetName(resolveDisplayName(user));
        grant.setTargetUsername(user.getUsername());
        grant.setTargetPhone(user.getPhone());
        grant.setProvinceName(trim(user.getProvinceName()));
        grant.setCityName(trim(user.getCityName()));
        grant.setDistrictName(trim(user.getDistrictName()));
        grant.setStoreId(user.getStoreId());
        grant.setStoreName(store == null ? null : trim(store.getStoreName()));
    }

    /**
     * 把公共发放字段灌入记录，同时根据生效日和锁定期推导出当前权益状态。
     */
    private void applyGrantPayload(DistEquityGrant grant, DistEquityGrantSaveDTO dto, String operator) {
        grant.setEquityAmount(normalizeAmount(dto.getEquityAmount()));
        grant.setOptionAmount(normalizeAmount(dto.getOptionAmount()));
        grant.setShareQuantity(normalizeAmount(dto.getShareQuantity(), 4));
        grant.setEffectiveDate(dto.getEffectiveDate());
        grant.setLockMonths(defaultLockMonths(dto.getLockMonths()));
        grant.setUnlockDate(resolveUnlockDate(dto.getEffectiveDate(), defaultLockMonths(dto.getLockMonths())));
        grant.setPayoutCondition(trim(dto.getPayoutCondition()));
        grant.setOfficialNotice(OFFICIAL_NOTICE);
        grant.setGrantStatus(resolveGrantStatus(grant.getEffectiveDate(), grant.getUnlockDate()));
        grant.setGrantSubject(GRANT_SUBJECT);
        grant.setGrantedBy(operator);
        grant.setSupplementaryRemark(trim(dto.getSupplementaryRemark()));
        grant.setRemark(trim(dto.getRemark()));
        grant.setCreateBy(operator);
        grant.setUpdateBy(operator);
    }

    /**
     * 依据“未生效 / 锁定中 / 已激活”三段状态规则批量纠正库中状态，避免依赖定时任务。
     */
    @Override
    public void syncCurrentGrantStatuses() {
        LocalDate today = LocalDate.now();
        // 作废记录是终态，绝不能在每日同步时被重新激活。先找出实际发生状态转换的记录，
        // 再在更新成功后发送一次状态更新通知，避免“无变化的轮询”反复打扰持有人和店长。
        List<DistEquityGrant> pendingEffective = list(new LambdaQueryWrapper<DistEquityGrant>()
            .gt(DistEquityGrant::getEffectiveDate, today)
            .notIn(DistEquityGrant::getGrantStatus, STATUS_PENDING_EFFECTIVE, STATUS_REVOKED));
        updateGrantStatuses(pendingEffective, STATUS_PENDING_EFFECTIVE, "pending-effective");

        List<DistEquityGrant> locked = list(new LambdaQueryWrapper<DistEquityGrant>()
            .le(DistEquityGrant::getEffectiveDate, today)
            .isNotNull(DistEquityGrant::getUnlockDate)
            .gt(DistEquityGrant::getUnlockDate, today)
            .notIn(DistEquityGrant::getGrantStatus, STATUS_LOCKED, STATUS_REVOKED));
        updateGrantStatuses(locked, STATUS_LOCKED, "locked");

        List<DistEquityGrant> active = list(new LambdaQueryWrapper<DistEquityGrant>()
            .le(DistEquityGrant::getEffectiveDate, today)
            .and(wrapper -> wrapper.isNull(DistEquityGrant::getUnlockDate).or().le(DistEquityGrant::getUnlockDate, today))
            .notIn(DistEquityGrant::getGrantStatus, STATUS_ACTIVE, STATUS_REVOKED));
        updateGrantStatuses(active, STATUS_ACTIVE, "active");
    }

    /**
     * 状态同步只有实际更新成功时才派发通知。按 ID 与原状态双条件更新，避免并发编辑后把旧快照的
     * 状态写回；派发时重新读取记录，以便事件键包含持久化后的更新时间。
     */
    private void updateGrantStatuses(List<DistEquityGrant> grants, String targetStatus, String eventType) {
        for (DistEquityGrant grant : grants) {
            if (getBaseMapper().update(null, new LambdaUpdateWrapper<DistEquityGrant>()
                .eq(DistEquityGrant::getId, grant.getId())
                .eq(DistEquityGrant::getGrantStatus, grant.getGrantStatus())
                .set(DistEquityGrant::getGrantStatus, targetStatus)) == 1) {
                salesmanBusinessNotificationService.notifyBenefitChanged(getById(grant.getId()), eventType);
            }
        }
    }

    private DistUserLevel resolveEligibleLevel(Integer code) {
        for (DistUserLevel level : ELIGIBLE_LEVELS) {
            if (Objects.equals(level.getCode(), code)) {
                return level;
            }
        }
        throw new ServiceException("仅支持筛选省代、市代、区县代、门店层级");
    }

    private Map<Long, DistStore> loadStoreMap(Collection<Long> storeIds) {
        Set<Long> validIds = storeIds == null ? Collections.emptySet() : storeIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distStoreMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistStore::getId, item -> item));
    }

    private Map<Long, DistUser> loadUserMap(Collection<Long> userIds) {
        Set<Long> validIds = userIds == null ? Collections.emptySet() : userIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distUserMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistUser::getId, item -> item));
    }

    private String generateBatchNo() {
        return "EQB" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + IdUtils.fastSimpleUUID().substring(0, 4).toUpperCase();
    }

    private String generateGrantNo(int sequence) {
        return "EQ" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%02d", sequence) + IdUtils.fastSimpleUUID().substring(0, 4).toUpperCase();
    }

    /**
     * 根据日期确定权益状态。边界日按当天生效、当天解锁处理：
     * 生效日大于今天为待生效，解锁日大于今天为锁定中，其余均为已激活。
     */
    private String resolveGrantStatus(LocalDate effectiveDate, LocalDate unlockDate) {
        return resolveGrantStatus(effectiveDate, unlockDate, LocalDate.now());
    }

    static String resolveGrantStatus(LocalDate effectiveDate, LocalDate unlockDate, LocalDate today) {
        if (effectiveDate != null && effectiveDate.isAfter(today)) {
            return STATUS_PENDING_EFFECTIVE;
        }
        if (unlockDate != null && unlockDate.isAfter(today)) {
            return STATUS_LOCKED;
        }
        return STATUS_ACTIVE;
    }

    /**
     * 锁定期按自然月加算。零个月和未配置锁定期均不生成解锁日，表示权益在生效日即可激活。
     */
    private LocalDate resolveUnlockDate(LocalDate effectiveDate, Integer lockMonths) {
        if (effectiveDate == null) {
            return null;
        }
        return effectiveDate.plusMonths(lockMonths == null ? 0 : lockMonths);
    }

    private Integer defaultLockMonths(Integer lockMonths) {
        return lockMonths == null ? 0 : lockMonths;
    }

    private BigDecimal normalizeAmount(BigDecimal value) {
        return normalizeAmount(value, 2);
    }

    private BigDecimal normalizeAmount(BigDecimal value, int scale) {
        return value == null ? BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP) : value.setScale(scale, RoundingMode.HALF_UP);
    }

    private BigDecimal sumAmount(List<BigDecimal> values) {
        return sumAmount(values, 2);
    }

    private BigDecimal sumAmount(List<BigDecimal> values, int scale) {
        BigDecimal total = BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP);
        for (BigDecimal value : values) {
            total = total.add(value == null ? BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP) : value.setScale(scale, RoundingMode.HALF_UP));
        }
        return total;
    }

    private String resolveDisplayName(DistUser user) {
        if (user == null) {
            return "-";
        }
        if (StringUtils.isNotEmpty(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername().trim();
        }
        return "ID:" + user.getId();
    }

}
