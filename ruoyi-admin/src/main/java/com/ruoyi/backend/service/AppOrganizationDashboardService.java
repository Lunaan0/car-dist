package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppOrganizationDashboardVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 聚合门店和区域代理的组织范围、购车订单与本人收益。
 *
 * <p>该服务直接接受 App token 解析出的分销用户 ID，不依赖管理端 SysUser 数据权限上下文。</p>
 */
@Service
@RequiredArgsConstructor
public class AppOrganizationDashboardService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistOrganizationTreeService organizationTreeService;
    private final ICarOrderService carOrderService;
    private final DistReferralIncomeDetailService incomeDetailService;

    public AppOrganizationDashboardVO getDashboard(Long distUserId) {
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            return null;
        }
        if (!isOrganizationRole(currentUser.getRoleType())) {
            throw new ServiceException("当前角色无组织仪表盘权限");
        }

        List<DistUser> allUsers = safeList(distUserService.list());
        ScopeContext scope = resolveScope(currentUser, allUsers);
        Date monthStart = Date.from(LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        List<CarOrder> orders = listMonthOrders(scope.storeIds, monthStart);
        List<DistReferralIncomeDetail> incomeDetails = safeList(incomeDetailService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getUserId, distUserId)
                .ge(DistReferralIncomeDetail::getCreateTime, monthStart)));

        List<CarOrder> validOrders = orders.stream()
            .filter(order -> order.getOrderStatus() != CarOrderStatus.CANCELED)
            .collect(Collectors.toList());
        long salesAmountCents = validOrders.stream().map(CarOrder::getTotalAmount)
            .filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        long incomeAmountCents = incomeDetails.stream()
            .filter(item -> !"cancelled".equals(item.getIncomeStatus()))
            .map(DistReferralIncomeDetail::getAmountCents)
            .filter(Objects::nonNull).mapToLong(Long::longValue).sum();

        return AppOrganizationDashboardVO.builder()
            .roleType(currentUser.getRoleType().getCode())
            .scopeName(scope.scopeName)
            .overview(AppOrganizationDashboardVO.OverviewVO.builder()
                .memberCount(scope.scopedMemberIds.size())
                .storeCount(scope.storeIds.size())
                .orderCount(validOrders.size())
                .completedOrderCount((int) validOrders.stream()
                    .filter(order -> order.getOrderStatus() == CarOrderStatus.COMPLETED).count())
                .salesAmountCents(salesAmountCents)
                .incomeAmountCents(incomeAmountCents)
                .build())
            .organizations(buildOrganizationItems(scope.visibleMembers))
            .recentOrders(buildRecentOrders(orders))
            .build();
    }

    private ScopeContext resolveScope(DistUser currentUser, List<DistUser> allUsers) {
        if (currentUser.getRoleType() == DistUserRoleType.STORE) {
            if (currentUser.getStoreId() == null) {
                return new ScopeContext(resolveName(currentUser), Collections.emptyList(), Collections.emptySet(), Collections.emptySet());
            }
            List<DistUser> members = allUsers.stream()
                .filter(user -> Objects.equals(currentUser.getStoreId(), user.getStoreId()))
                .filter(user -> !Objects.equals(currentUser.getId(), user.getId()))
                .collect(Collectors.toList());
            DistStore store = distStoreService.getById(currentUser.getStoreId());
            return new ScopeContext(store != null ? store.getStoreName() : resolveName(currentUser), members,
                members.stream().map(DistUser::getId).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new)),
                Set.of(currentUser.getStoreId()));
        }

        Set<Long> descendantIds = organizationTreeService.listDescendantIds(currentUser.getId(), allUsers);
        List<DistUser> directChildren = allUsers.stream()
            .filter(user -> Objects.equals(currentUser.getId(), user.getParentId()))
            .collect(Collectors.toList());
        List<DistStore> stores = listAgentStores(currentUser);
        return new ScopeContext(resolveRegionName(currentUser), directChildren, descendantIds,
            stores.stream().map(DistStore::getId).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    private List<DistStore> listAgentStores(DistUser user) {
        LambdaQueryWrapper<DistStore> wrapper = new LambdaQueryWrapper<>();
        if (user.getRoleType() == DistUserRoleType.PROVINCE_AGENT) {
            wrapper.eq(DistStore::getProvinceAgentId, user.getId());
        } else if (user.getRoleType() == DistUserRoleType.CITY_AGENT) {
            wrapper.eq(DistStore::getCityAgentId, user.getId());
        } else {
            wrapper.eq(DistStore::getDistrictAgentId, user.getId());
        }
        return safeList(distStoreService.list(wrapper));
    }

    private List<CarOrder> listMonthOrders(Set<Long> storeIds, Date monthStart) {
        if (storeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return safeList(carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .in(CarOrder::getStoreId, storeIds)
            .ge(CarOrder::getCreateTime, monthStart)
            .orderByDesc(CarOrder::getCreateTime)));
    }

    private List<AppOrganizationDashboardVO.OrganizationItemVO> buildOrganizationItems(List<DistUser> users) {
        return users.stream().limit(10).map(user -> AppOrganizationDashboardVO.OrganizationItemVO.builder()
            .userId(user.getId())
            .name(resolveName(user))
            .roleType(user.getRoleType() != null ? user.getRoleType().getCode() : null)
            .regionName(resolveRegionName(user))
            .disabled(Boolean.TRUE.equals(user.getStatus()))
            .build()).collect(Collectors.toList());
    }

    private List<AppOrganizationDashboardVO.OrderItemVO> buildRecentOrders(List<CarOrder> orders) {
        return orders.stream()
            .sorted(Comparator.comparing(CarOrder::getCreateTime, Comparator.nullsLast(Comparator.reverseOrder())))
            .limit(5)
            .map(order -> AppOrganizationDashboardVO.OrderItemVO.builder()
                .orderId(order.getId())
                .orderNo(order.getOrderNo())
                .status(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : null)
                .amountCents(order.getTotalAmount())
                .createTime(order.getCreateTime())
                .build())
            .collect(Collectors.toList());
    }

    private boolean isOrganizationRole(DistUserRoleType roleType) {
        return roleType == DistUserRoleType.STORE || roleType == DistUserRoleType.DISTRICT_AGENT
            || roleType == DistUserRoleType.CITY_AGENT || roleType == DistUserRoleType.PROVINCE_AGENT;
    }

    private String resolveRegionName(DistUser user) {
        if (user.getRoleType() == DistUserRoleType.PROVINCE_AGENT && hasText(user.getProvinceName())) return user.getProvinceName();
        if (user.getRoleType() == DistUserRoleType.CITY_AGENT && hasText(user.getCityName())) return user.getCityName();
        if (user.getRoleType() == DistUserRoleType.DISTRICT_AGENT && hasText(user.getDistrictName())) return user.getDistrictName();
        return resolveName(user);
    }

    private String resolveName(DistUser user) {
        if (hasText(user.getRealName())) return user.getRealName();
        if (hasText(user.getUsername())) return user.getUsername();
        return "未命名成员";
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private <T> List<T> safeList(List<T> source) {
        return source != null ? source : Collections.emptyList();
    }

    private static final class ScopeContext {
        private final String scopeName;
        private final List<DistUser> visibleMembers;
        private final Set<Long> scopedMemberIds;
        private final Set<Long> storeIds;

        private ScopeContext(String scopeName, List<DistUser> visibleMembers, Set<Long> scopedMemberIds, Set<Long> storeIds) {
            this.scopeName = scopeName;
            this.visibleMembers = visibleMembers;
            this.scopedMemberIds = scopedMemberIds;
            this.storeIds = storeIds;
        }
    }
}
