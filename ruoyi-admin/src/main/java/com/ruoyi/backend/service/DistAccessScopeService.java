package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistOrganizationTree;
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

@Service
@RequiredArgsConstructor
public class DistAccessScopeService {

    private final DistUserMapper distUserMapper;
    private final DistStoreMapper distStoreMapper;
    private final IDistOrganizationTreeService distOrganizationTreeService;
    private final DistPermissionRoleMapper distPermissionRoleMapper;
    private final DistPermissionRoleScopeUserMapper distPermissionRoleScopeUserMapper;
    private final ObjectMapper objectMapper;

    public boolean hasFullAccess() {
        return SecurityUtils.isAdmin();
    }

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

    public void assertStoreAccessible(Long storeId, boolean includeCurrentStore) {
        if (storeId == null || hasFullAccess()) {
            return;
        }
        List<Long> allowedStoreIds = resolveScopedStoreIds(includeCurrentStore);
        if (!allowedStoreIds.contains(storeId)) {
            throw new ServiceException("无权访问当前门店数据");
        }
    }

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
        return distOrganizationTreeService.list(new LambdaQueryWrapper<DistOrganizationTree>()
                .eq(DistOrganizationTree::getAncestorId, userId)
                .gt(DistOrganizationTree::getDepth, 0))
            .stream()
            .map(DistOrganizationTree::getDescendantId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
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
