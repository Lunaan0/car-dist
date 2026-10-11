package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistOwnerSalesmanAttribution;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.mapper.DistOwnerSalesmanAttributionMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 分销后台数据范围解析服务。
 *
 * <p>本服务只处理数据可见范围，不处理菜单或接口功能权限。返回 {@code null} 表示总部账号拥有全量范围；
 * 返回空集合表示当前账号没有任何可访问对象。调用方必须保留这一语义差异，不能将空集合视为全量查询。</p>
 */
@Service
@RequiredArgsConstructor
public class DistAccessScopeService {

    private final DistUserMapper distUserMapper;
    private final DistOwnerSalesmanAttributionMapper ownerSalesmanAttributionMapper;
    /**
     * 判断当前系统账号是否具有总部全量数据权限。
     *
     * @return 系统管理员为 {@code true}；其他账号仍需按绑定的分销成员及角色范围解析
     */
    public boolean hasFullAccess() {
        return SecurityUtils.isAdmin();
    }

    /**
     * 获取当前系统账号绑定的非车主分销成员。
     *
     * <p>车主不属于分销后台组织管理主体，不能以车主身份获得后台数据范围。</p>
     *
     * @return 已绑定的分销成员；总部账号或未绑定账号返回 {@code null}
     */
    public DistUser getCurrentBoundUser() {
        if (hasFullAccess()) {
            return null;
        }
        Long sysUserId = SecurityUtils.getUserId();
        if (sysUserId == null) {
            return null;
        }
        return distUserMapper.selectOne(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getSysUserId, sysUserId)
            .ne(DistUser::getLevel, DistUserLevel.OWNER)
            .last("limit 1"));
    }

    /**
     * 根据当前成员的角色数据范围计算可访问的分销成员主键。
     *
     * <p>先按角色的自身、直属下级、自定义组织或自定义区域生成候选集，再叠加层级和区域严格限制。
     * 当角色缺失或配置无效时采用保守默认范围，避免授权缺失意外扩大可见数据。</p>
     *
     * @param includeSelf 是否保留当前绑定成员自身
     * @return {@code null} 表示全量；空集合表示无任何访问范围；其他情况为可访问成员主键
     */
    public List<Long> resolveScopedUserIds(boolean includeSelf) {
        if (hasFullAccess()) {
            return null;
        }
        DistUser currentUser = getCurrentBoundUser();
        if (currentUser == null) {
            return Collections.emptyList();
        }
        Set<Long> scopedIds = new LinkedHashSet<>();
        if (includeSelf) {
            scopedIds.add(currentUser.getId());
        }
        if (currentUser.getLevel() != DistUserLevel.SALESMAN) {
            scopedIds.addAll(listManagedUsers().stream()
                .filter(item -> Objects.equals(item.getParentId(), currentUser.getId()))
                .map(DistUser::getId)
                .collect(Collectors.toList()));
        }
        return new ArrayList<>(scopedIds);
    }

    /**
     * 通过车主当前业务员或门店归属解析当前成员可访问的车主账号。
     *
     * <p>组织成员范围不包含车主账号本身；需要按车主 ID 统计的业务只能通过已归属到
     * 可访问业务员或门店的关系纳入范围，未归属车主仍由总部全量权限账号统计。</p>
     *
     * @param scopedUserIds 当前账号可访问的组织成员 ID
     * @return {@code null} 表示全量；空集合表示没有可访问车主
     */
    public List<Long> resolveScopedOwnerUserIds(List<Long> scopedUserIds) {
        if (hasFullAccess()) {
            return null;
        }
        if (scopedUserIds == null || scopedUserIds.isEmpty()) {
            return Collections.emptyList();
        }
        DistUser currentUser = getCurrentBoundUser();
        if (currentUser == null) {
            return Collections.emptyList();
        }

        Set<Long> scopedSalesmanIds = distUserMapper.selectBatchIds(scopedUserIds).stream()
            .filter(user -> DistUserLevel.SALESMAN.equals(user.getLevel()))
            .map(DistUser::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> scopedStoreIds = DistUserLevel.SALESMAN.equals(currentUser.getLevel())
            ? Collections.emptySet()
            : new LinkedHashSet<>(resolveScopedStoreIds(true));
        if (scopedSalesmanIds.isEmpty() && scopedStoreIds.isEmpty()) {
            return Collections.emptyList();
        }

        LambdaQueryWrapper<DistOwnerSalesmanAttribution> wrapper = new LambdaQueryWrapper<DistOwnerSalesmanAttribution>()
            .select(DistOwnerSalesmanAttribution::getOwnerUserId);
        if (!scopedSalesmanIds.isEmpty() && !scopedStoreIds.isEmpty()) {
            wrapper.and(query -> query.in(DistOwnerSalesmanAttribution::getSalesmanUserId, scopedSalesmanIds)
                .or().in(DistOwnerSalesmanAttribution::getStoreId, scopedStoreIds));
        } else if (!scopedSalesmanIds.isEmpty()) {
            wrapper.in(DistOwnerSalesmanAttribution::getSalesmanUserId, scopedSalesmanIds);
        } else {
            wrapper.in(DistOwnerSalesmanAttribution::getStoreId, scopedStoreIds);
        }
        return ownerSalesmanAttributionMapper.selectList(wrapper).stream()
            .map(DistOwnerSalesmanAttribution::getOwnerUserId)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
    }
    /**
     * 从当前成员及其可见成员反推可访问门店。
     *
     * @param includeCurrentStore 是否无条件包含当前成员所属门店
     * @return {@code null} 表示全量；空集合表示无可见门店
     */
    public List<Long> resolveScopedStoreIds(boolean includeCurrentStore) {
        if (hasFullAccess()) {
            return null;
        }
        DistUser currentUser = getCurrentBoundUser();
        if (currentUser == null) {
            return Collections.emptyList();
        }
        Set<Long> storeIds = new LinkedHashSet<>();
        if (includeCurrentStore && currentUser.getStoreId() != null) {
            storeIds.add(currentUser.getStoreId());
        }
        List<Long> scopedUserIds = resolveScopedUserIds(true);
        if (scopedUserIds != null && !scopedUserIds.isEmpty()) {
            List<DistUser> users = distUserMapper.selectBatchIds(scopedUserIds);
            storeIds.addAll(users.stream()
                .map(DistUser::getStoreId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList()));
        }
        return new ArrayList<>(storeIds);
    }

    /**
     * 断言当前账号能够访问指定分销成员。
     *
     * @param targetUserId 被访问成员主键；为空时不进行限制
     * @param allowSelf 是否允许访问当前绑定成员自身
     */
    public void assertUserAccessible(Long targetUserId, boolean allowSelf) {
        if (targetUserId == null || hasFullAccess()) {
            return;
        }
        DistUser currentUser = getCurrentBoundUser();
        if (currentUser == null) {
            throw new ServiceException("当前账号未绑定组织成员，无法访问分销数据");
        }
        if (allowSelf && Objects.equals(currentUser.getId(), targetUserId)) {
            return;
        }
        List<Long> allowedIds = resolveScopedUserIds(false);
        if (!allowedIds.contains(targetUserId)) {
            throw new ServiceException("无权访问当前组织成员数据");
        }
    }

    /**
     * 断言当前账号能够访问指定门店。
     *
     * @param storeId 被访问门店主键；为空时不进行限制
     * @param includeCurrentStore 是否将当前成员门店纳入可见范围
     */
    public void assertStoreAccessible(Long storeId, boolean includeCurrentStore) {
        if (storeId == null || hasFullAccess()) {
            return;
        }
        List<Long> allowedStoreIds = resolveScopedStoreIds(includeCurrentStore);
        if (!allowedStoreIds.contains(storeId)) {
            throw new ServiceException("无权访问当前门店数据");
        }
    }

    /**
     * 非总部账号仅能在本人名下创建直属下级，避免借助新增入口跨组织挂接成员。
     *
     * @param parentId 新成员的目标上级主键
     */
    public void assertDirectChildCreation(Long parentId) {
        if (hasFullAccess()) {
            return;
        }
        DistUser currentUser = getCurrentBoundUser();
        if (currentUser == null) {
            throw new ServiceException("当前账号未绑定组织成员，无法创建分销成员");
        }
        if (!Objects.equals(currentUser.getId(), parentId)) {
            throw new ServiceException("当前账号仅允许在本人名下创建直属下级");
        }
    }

    private List<DistUser> listManagedUsers() {
        return distUserMapper.selectList(new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER));
    }
}
