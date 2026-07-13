package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistPermissionRole;
import com.ruoyi.backend.entity.domain.DistPermissionRoleScopeUser;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistPermissionRegionDTO;
import com.ruoyi.backend.enums.DistPermissionDataScope;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.mapper.DistPermissionRoleMapper;
import com.ruoyi.backend.mapper.DistPermissionRoleScopeUserMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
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
    private final DistStoreMapper distStoreMapper;
    private final IDistOrganizationTreeService distOrganizationTreeService;
    private final DistPermissionRoleMapper distPermissionRoleMapper;
    private final DistPermissionRoleScopeUserMapper distPermissionRoleScopeUserMapper;
    private final ObjectMapper objectMapper;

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
        DistPermissionRole permissionRole = loadPermissionRole(currentUser.getPermissionRoleId());
        DistPermissionDataScope scope = resolveScope(permissionRole, currentUser);
        List<DistUser> managedUsers = listManagedUsers();
        Set<Long> scopedIds = new LinkedHashSet<>();
        switch (scope) {
            case SELF:
                scopedIds.add(currentUser.getId());
                break;
            case DIRECT_CHILDREN:
                scopedIds.addAll(managedUsers.stream()
                    .filter(item -> Objects.equals(item.getParentId(), currentUser.getId()))
                    .map(DistUser::getId)
                    .collect(Collectors.toList()));
                break;
            case SELF_AND_DIRECT_CHILDREN:
                scopedIds.add(currentUser.getId());
                scopedIds.addAll(managedUsers.stream()
                    .filter(item -> Objects.equals(item.getParentId(), currentUser.getId()))
                    .map(DistUser::getId)
                    .collect(Collectors.toList()));
                break;
            case CUSTOM_ORG:
                if (permissionRole != null) {
                    scopedIds.addAll(loadCustomScopeUserIds(permissionRole.getId()));
                }
                break;
            case CUSTOM_REGION:
                scopedIds.addAll(filterByRegion(managedUsers, parseRegions(permissionRole)).stream()
                    .map(DistUser::getId)
                    .collect(Collectors.toList()));
                break;
            default:
                break;
        }
        if (Boolean.TRUE.equals(resolveStrictLevel(permissionRole, currentUser))) {
            Set<Long> lineageScope = loadDescendantIds(currentUser.getId());
            lineageScope.add(currentUser.getId());
            scopedIds = scopedIds.stream()
                .filter(lineageScope::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        if (Boolean.TRUE.equals(resolveStrictRegion(permissionRole, currentUser))) {
            DistUser finalCurrentUser = currentUser;
            scopedIds = scopedIds.stream()
                .map(this::getUserById)
                .filter(Objects::nonNull)
                .filter(item -> matchCurrentRegion(finalCurrentUser, item))
                .map(DistUser::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        if (!includeSelf) {
            scopedIds.remove(currentUser.getId());
        }
        return new ArrayList<>(scopedIds);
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

    private DistPermissionRole loadPermissionRole(Long roleId) {
        if (roleId == null) {
            return null;
        }
        DistPermissionRole role = distPermissionRoleMapper.selectById(roleId);
        if (role == null || !"0".equals(role.getStatus())) {
            return null;
        }
        return role;
    }

    /**
     * 解析角色数据范围。没有启用角色或范围配置非法时采用保守默认值：业务员只能看自己，
     * 其他分销层级只能看直属下级，而不是默认获得整个下级树。
     */
    private DistPermissionDataScope resolveScope(DistPermissionRole permissionRole, DistUser currentUser) {
        String scopeCode = permissionRole != null ? permissionRole.getDataScope() : null;
        if (StringUtils.isEmpty(scopeCode)) {
            return currentUser.getLevel() == DistUserLevel.SALESMAN
                ? DistPermissionDataScope.SELF
                : DistPermissionDataScope.DIRECT_CHILDREN;
        }
        for (DistPermissionDataScope item : DistPermissionDataScope.values()) {
            if (Objects.equals(item.getCode(), scopeCode)) {
                return item;
            }
        }
        return DistPermissionDataScope.DIRECT_CHILDREN;
    }

    private Boolean resolveStrictLevel(DistPermissionRole permissionRole, DistUser currentUser) {
        if (permissionRole == null || permissionRole.getStrictLevel() == null) {
            return currentUser.getLevel() != DistUserLevel.OWNER;
        }
        return permissionRole.getStrictLevel();
    }

    private Boolean resolveStrictRegion(DistPermissionRole permissionRole, DistUser currentUser) {
        if (permissionRole == null || permissionRole.getStrictRegion() == null) {
            return currentUser.getLevel() != DistUserLevel.ADMIN;
        }
        return permissionRole.getStrictRegion();
    }

    private List<Long> loadCustomScopeUserIds(Long roleId) {
        return distPermissionRoleScopeUserMapper.selectList(
                new LambdaQueryWrapper<DistPermissionRoleScopeUser>().eq(DistPermissionRoleScopeUser::getRoleId, roleId))
            .stream()
            .map(DistPermissionRoleScopeUser::getTargetUserId)
            .collect(Collectors.toList());
    }

    private Set<Long> loadDescendantIds(Long userId) {
        return distOrganizationTreeService.listDescendantIds(userId, null);
    }

    private List<DistUser> filterByRegion(List<DistUser> users, List<DistPermissionRegionDTO> regions) {
        if (regions.isEmpty()) {
            return Collections.emptyList();
        }
        return users.stream().filter(user -> regions.stream().anyMatch(region -> matchRegion(region, user))).collect(Collectors.toList());
    }

    private List<DistPermissionRegionDTO> parseRegions(DistPermissionRole role) {
        if (role == null || StringUtils.isEmpty(role.getScopeRegionJson())) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(role.getScopeRegionJson(), new TypeReference<List<DistPermissionRegionDTO>>() {});
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    private boolean matchCurrentRegion(DistUser currentUser, DistUser targetUser) {
        if (currentUser == null || targetUser == null) {
            return false;
        }
        if (StringUtils.isNotEmpty(currentUser.getProvinceName()) && !Objects.equals(currentUser.getProvinceName(), targetUser.getProvinceName())) {
            return false;
        }
        if (StringUtils.isNotEmpty(currentUser.getCityName()) && !Objects.equals(currentUser.getCityName(), targetUser.getCityName())) {
            return false;
        }
        return StringUtils.isEmpty(currentUser.getDistrictName()) || Objects.equals(currentUser.getDistrictName(), targetUser.getDistrictName());
    }

    private boolean matchRegion(DistPermissionRegionDTO region, DistUser user) {
        if (region == null || user == null) {
            return false;
        }
        if (StringUtils.isNotEmpty(region.getProvinceName()) && !Objects.equals(region.getProvinceName(), user.getProvinceName())) {
            return false;
        }
        if (StringUtils.isNotEmpty(region.getCityName()) && !Objects.equals(region.getCityName(), user.getCityName())) {
            return false;
        }
        return StringUtils.isEmpty(region.getDistrictName()) || Objects.equals(region.getDistrictName(), user.getDistrictName());
    }

    private DistUser getUserById(Long userId) {
        if (userId == null) {
            return null;
        }
        return distUserMapper.selectById(userId);
    }

    private List<DistUser> listManagedUsers() {
        return distUserMapper.selectList(new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER));
    }
}
