package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistStoreEmployment;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.StoreSalesmanStoreUpdateDTO;
import com.ruoyi.server.entity.vo.DistStoreOptionVO;
import com.ruoyi.server.entity.vo.StoreOrganizationVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 财务中心维护的门店人员组织关系。
 *
 * <p>门店人员查询和业务员转店都在这里完成，以免财务通过通用用户维护接口误改角色、密码或上下级。</p>
 */
@Service
@RequiredArgsConstructor
public class StoreOrganizationService {

    private static final String EMPLOYMENT_EFFECTIVE = "effective";

    private final FinanceSensitiveAccessPolicy accessPolicy;
    private final DistAccessScopeService distAccessScopeService;
    private final IDistStoreService storeService;
    private final DistUserMapper userMapper;
    private final IDistStoreEmploymentService storeEmploymentService;
    private final DistCompanyMapper companyMapper;

    public IPage<StoreOrganizationVO> listOrganizations(Integer pageNum, Integer pageSize) {
        accessPolicy.assertFinanceAccess();
        int currentPage = PageUtils.normalizePageNum(pageNum);
        int currentSize = PageUtils.normalizePageSize(pageSize, 20, 100);
        List<Long> scopedStoreIds = distAccessScopeService.resolveScopedStoreIds(true);
        if (scopedStoreIds != null && scopedStoreIds.isEmpty()) {
            return new Page<StoreOrganizationVO>(currentPage, currentSize, 0);
        }

        // 先按门店主表分页，再为当前页批量组装人员，避免为了展示一页门店而加载全量门店和任职记录。
        LambdaQueryWrapper<DistStore> storeQuery = new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getStatus, "0")
            .orderByAsc(DistStore::getStoreName)
            .orderByAsc(DistStore::getId);
        if (scopedStoreIds != null) {
            storeQuery.in(DistStore::getId, scopedStoreIds);
        }
        IPage<DistStore> storePage = storeService.page(new Page<>(currentPage, currentSize), storeQuery);
        List<DistStore> stores = storePage.getRecords();
        if (stores == null || stores.isEmpty()) {
            return storePage.convert(item -> null);
        }
        Set<Long> pageStoreIds = stores.stream().map(DistStore::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<DistStoreEmployment> employments = storeEmploymentService.list(new LambdaQueryWrapper<DistStoreEmployment>()
            .in(DistStoreEmployment::getStoreId, pageStoreIds)
            .eq(DistStoreEmployment::getEmploymentStatus, EMPLOYMENT_EFFECTIVE)
            .isNull(DistStoreEmployment::getExpireAt));
        Set<Long> userIds = employments.stream().map(DistStoreEmployment::getUserId).filter(Objects::nonNull)
            .collect(Collectors.toSet());
        stores.stream().map(DistStore::getUserId).filter(Objects::nonNull).forEach(userIds::add);
        // 历史数据可能只写了 dist_user.store_id，尚未补齐任职记录；查询当前门店下的全部账号后再合并，
        // 才能让财务在门店组织页看见并调整这些存量业务员。
        List<DistUser> storeUsers = userMapper.selectList(new LambdaQueryWrapper<DistUser>()
            .in(DistUser::getStoreId, pageStoreIds));
        storeUsers.stream().map(DistUser::getId).filter(Objects::nonNull).forEach(userIds::add);
        Map<Long, DistUser> users = userIds.isEmpty() ? Map.of() : userMapper.selectBatchIds(userIds).stream()
            .collect(Collectors.toMap(DistUser::getId, item -> item));
        Map<Long, List<DistStoreEmployment>> employmentByStore = employments.stream()
            .collect(Collectors.groupingBy(DistStoreEmployment::getStoreId));

        return storePage.convert(store -> toOrganization(store, employmentByStore.get(store.getId()), users));
    }

    /**
     * 转店操作需要展示当前数据范围内的全部可选门店，不能复用组织表当前页数据；
     * 否则组织表翻页后会把其他页面的门店从下拉选项中错误地隐藏。
     */
    public List<DistStoreOptionVO> listOrganizationOptions() {
        accessPolicy.assertFinanceAccess();
        return storeService.listOptions();
    }

    @Transactional(rollbackFor = Exception.class)
    public void moveSalesman(Long userId, StoreSalesmanStoreUpdateDTO dto) {
        accessPolicy.assertFinanceAccess();
        DistUser salesman = userMapper.selectById(userId);
        if (salesman == null || salesman.getRoleType() != DistUserRoleType.SALESMAN) {
            throw new ServiceException("仅业务员账号允许调整所属门店");
        }
        if (storeEmploymentService.isEffectiveManager(userId, salesman.getStoreId())) {
            throw new ServiceException("当前用户是有效营销主管，请先结束主管任职后再调整门店");
        }
        DistStore targetStore = requireEnabledStore(dto.getStoreId());
        if (Objects.equals(salesman.getStoreId(), targetStore.getId())) {
            return;
        }
        DistCompany company = companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getStoreId, targetStore.getId())
            .eq(DistCompany::getCompanyType, "store")
            .eq(DistCompany::getStatus, "0")
            .last("LIMIT 1"), false);
        if (company == null) {
            throw new ServiceException("目标门店没有可用的门店主体，不能调整业务员归属");
        }
        String operator = SecurityUtils.getUsername();
        LocalDateTime now = LocalDateTime.now();
        storeEmploymentService.update(new LambdaUpdateWrapper<DistStoreEmployment>()
            .eq(DistStoreEmployment::getUserId, userId)
            .eq(DistStoreEmployment::getEmploymentType, "salesman")
            .eq(DistStoreEmployment::getEmploymentStatus, EMPLOYMENT_EFFECTIVE)
            .isNull(DistStoreEmployment::getExpireAt)
            .set(DistStoreEmployment::getEmploymentStatus, "ended")
            .set(DistStoreEmployment::getExpireAt, now)
            .set(DistStoreEmployment::getTerminatedAt, now)
            .set(DistStoreEmployment::getTerminationReason, dto.getReason()));
        salesman.setStoreId(targetStore.getId());
        salesman.setCompanyId(company.getId());
        salesman.setIsStoreEmployee(true);
        salesman.setUpdateBy(operator);
        if (userMapper.updateById(salesman) != 1) {
            throw new ServiceException("更新业务员门店归属失败");
        }
        DistStoreEmployment employment = new DistStoreEmployment();
        employment.setUserId(userId);
        employment.setStoreId(targetStore.getId());
        employment.setEmploymentType("salesman");
        employment.setEmploymentStatus(EMPLOYMENT_EFFECTIVE);
        employment.setEffectiveAt(now);
        employment.setApprovedAt(now);
        employment.setTerminationReason(dto.getReason());
        employment.setVersion(0);
        if (!storeEmploymentService.save(employment)) {
            throw new ServiceException("建立业务员新门店任职关系失败");
        }
    }

    private DistStore requireEnabledStore(Long storeId) {
        DistStore store = storeId == null ? null : storeService.getById(storeId);
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("目标门店不存在或已停用");
        }
        return store;
    }

    private StoreOrganizationVO toOrganization(DistStore store,
                                                List<DistStoreEmployment> employments, Map<Long, DistUser> users) {
        StoreOrganizationVO vo = new StoreOrganizationVO();
        vo.setStoreId(store.getId());
        vo.setStoreName(store.getStoreName());
        vo.setStoreManagerUserId(store.getUserId());
        vo.setStoreManagerName(displayName(users.get(store.getUserId())));
        List<StoreOrganizationVO.MemberVO> managers = new ArrayList<>();
        List<StoreOrganizationVO.MemberVO> salesmen = new ArrayList<>();
        for (DistStoreEmployment employment : employments == null ? List.<DistStoreEmployment>of() : employments) {
            DistUser user = users.get(employment.getUserId());
            if (user == null) continue;
            StoreOrganizationVO.MemberVO member = member(user, employment.getEmploymentType());
            if ("marketing_manager".equals(employment.getEmploymentType())) managers.add(member);
            if ("salesman".equals(employment.getEmploymentType())) salesmen.add(member);
        }
        // 旧数据可能尚未创建业务员任职记录，仍从当前门店归属补齐展示，避免后台无法管理存量业务员。
        Set<Long> includedSalesmen = salesmen.stream().map(StoreOrganizationVO.MemberVO::getUserId).collect(Collectors.toSet());
        for (DistUser user : users.values()) {
            if (Objects.equals(user.getStoreId(), store.getId()) && user.getRoleType() == DistUserRoleType.SALESMAN
                && !includedSalesmen.contains(user.getId())) {
                salesmen.add(member(user, "salesman"));
            }
        }
        vo.setMarketingManagers(managers);
        vo.setSalesmen(salesmen);
        return vo;
    }

    private StoreOrganizationVO.MemberVO member(DistUser user, String employmentType) {
        StoreOrganizationVO.MemberVO member = new StoreOrganizationVO.MemberVO();
        member.setUserId(user.getId());
        member.setUsername(user.getUsername());
        member.setRealName(user.getRealName());
        member.setEmploymentType(employmentType);
        return member;
    }

    private String displayName(DistUser user) {
        if (user == null) return null;
        return user.getRealName() == null || user.getRealName().isBlank() ? user.getUsername() : user.getRealName();
    }
}
