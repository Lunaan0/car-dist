package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistPermissionRole;
import com.ruoyi.backend.entity.domain.DistPermissionRoleMenu;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.DistPermissionMenuTreeNodeVO;
import com.ruoyi.backend.mapper.DistPermissionRoleMapper;
import com.ruoyi.backend.mapper.DistPermissionRoleMenuMapper;
import com.ruoyi.common.core.domain.entity.SysMenu;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 分销后台运行时菜单与权限过滤服务。
 *
 * <p>该服务在系统原有菜单和权限集合上做收缩过滤，不负责授予任何新权限。总部账号保持原始集合；
 * 普通分销账号只保留其自定义角色授权的分销菜单及必要父节点，同时显式移除角色管理能力，
 * 防止用户借助自身菜单配置提升权限。</p>
 */
@Service
@RequiredArgsConstructor
public class DistPermissionRuntimeService {

    private static final Set<Long> GLOBAL_ROLE_MENU_IDS = Set.of(21005L, 21120L, 21121L, 21122L, 21123L, 21124L);
    private static final String GLOBAL_ROLE_PERMISSION_PREFIX = "dist:role:";

    private final DistAccessScopeService distAccessScopeService;
    private final DistPermissionRoleMapper distPermissionRoleMapper;
    private final DistPermissionRoleMenuMapper distPermissionRoleMenuMapper;

    public Set<String> filterMenuPermissions(Set<String> originalPermissions) {
        if (originalPermissions == null || originalPermissions.isEmpty()) {
            return originalPermissions;
        }
        RuntimeContext context = buildRuntimeContext();
        if (context == null || context.distPermissionSet.isEmpty()) {
            return originalPermissions;
        }
        Set<String> filtered = new LinkedHashSet<>();
        for (String permission : originalPermissions) {
            if (!context.distPermissionSet.contains(permission) || context.allowedPermissionSet.contains(permission)) {
                filtered.add(permission);
            }
        }
        return filtered;
    }

    public List<SysMenu> filterMenuTree(List<SysMenu> menus) {
        if (menus == null || menus.isEmpty()) {
            return menus;
        }
        RuntimeContext context = buildRuntimeContext();
        if (context == null || context.distMenuIdSet.isEmpty()) {
            return menus;
        }
        return menus.stream()
            .map(menu -> filterMenuNode(menu, context))
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

    public Set<Long> getCurrentAllowedDistMenuIds() {
        RuntimeContext context = buildRuntimeContext();
        if (context == null) {
            return null;
        }
        return new LinkedHashSet<>(context.allowedMenuIdSet);
    }

    private RuntimeContext buildRuntimeContext() {
        if (distAccessScopeService.hasFullAccess()) {
            return null;
        }
        DistMenuContext menuContext = loadDistMenuContext();
        if (menuContext == null) {
            return null;
        }
        DistUser currentUser = distAccessScopeService.getCurrentBoundUser();
        if (currentUser == null) {
            return new RuntimeContext(menuContext.distMenuIdSet, Collections.emptySet(), menuContext.distPermissionSet, Collections.emptySet());
        }

        DistPermissionRole role = loadActiveRole(currentUser.getPermissionRoleId());
        if (role == null) {
            return new RuntimeContext(menuContext.distMenuIdSet, Collections.emptySet(), menuContext.distPermissionSet, Collections.emptySet());
        }

        Set<Long> allowedMenuIds = distPermissionRoleMenuMapper.selectList(
                new LambdaQueryWrapper<DistPermissionRoleMenu>().eq(DistPermissionRoleMenu::getRoleId, role.getId()))
            .stream()
            .map(DistPermissionRoleMenu::getMenuId)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (allowedMenuIds.isEmpty()) {
            return new RuntimeContext(menuContext.distMenuIdSet, Collections.emptySet(), menuContext.distPermissionSet, Collections.emptySet());
        }

        Set<Long> expandedAllowedMenuIds = new LinkedHashSet<>(allowedMenuIds);
        for (Long menuId : new ArrayList<>(allowedMenuIds)) {
            Long parentId = menuContext.nodeMap.containsKey(menuId) ? menuContext.nodeMap.get(menuId).getParentId() : null;
            while (parentId != null && menuContext.nodeMap.containsKey(parentId)) {
                expandedAllowedMenuIds.add(parentId);
                parentId = menuContext.nodeMap.get(parentId).getParentId();
            }
        }

        Set<String> allowedPermissions = expandedAllowedMenuIds.stream()
            .map(menuContext.nodeMap::get)
            .filter(Objects::nonNull)
            .map(DistPermissionMenuTreeNodeVO::getPerms)
            .filter(StringUtils::isNotEmpty)
            .flatMap(item -> splitPermissions(item).stream())
            .collect(Collectors.toCollection(LinkedHashSet::new));

        stripGlobalRoleCapabilities(expandedAllowedMenuIds, allowedPermissions);

        return new RuntimeContext(menuContext.distMenuIdSet, expandedAllowedMenuIds, menuContext.distPermissionSet, allowedPermissions);
    }

    private DistPermissionRole loadActiveRole(Long roleId) {
        if (roleId == null) {
            return null;
        }
        DistPermissionRole role = distPermissionRoleMapper.selectById(roleId);
        if (role == null || !"0".equals(role.getDelFlag()) || !"0".equals(role.getStatus())) {
            return null;
        }
        return role;
    }

    private DistMenuContext loadDistMenuContext() {
        List<DistPermissionMenuTreeNodeVO> distMenuNodes = distPermissionRoleMapper.selectDistMenuNodes();
        if (distMenuNodes == null || distMenuNodes.isEmpty()) {
            return null;
        }
        Map<Long, DistPermissionMenuTreeNodeVO> nodeMap = distMenuNodes.stream()
            .collect(Collectors.toMap(DistPermissionMenuTreeNodeVO::getId, Function.identity(), (left, right) -> left));
        Set<Long> distMenuIds = distMenuNodes.stream()
            .map(DistPermissionMenuTreeNodeVO::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> distPermissions = distMenuNodes.stream()
            .map(DistPermissionMenuTreeNodeVO::getPerms)
            .filter(StringUtils::isNotEmpty)
            .flatMap(item -> splitPermissions(item).stream())
            .collect(Collectors.toCollection(LinkedHashSet::new));
        return new DistMenuContext(nodeMap, distMenuIds, distPermissions);
    }

    private SysMenu filterMenuNode(SysMenu menu, RuntimeContext context) {
        List<SysMenu> filteredChildren = menu.getChildren() == null
            ? Collections.emptyList()
            : menu.getChildren().stream()
                .map(child -> filterMenuNode(child, context))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        boolean isDistMenu = menu.getMenuId() != null && context.distMenuIdSet.contains(menu.getMenuId());
        boolean keepCurrent = !isDistMenu || context.allowedMenuIdSet.contains(menu.getMenuId()) || !filteredChildren.isEmpty();
        if (!keepCurrent) {
            return null;
        }

        SysMenu copied = new SysMenu();
        BeanUtils.copyProperties(menu, copied);
        copied.setChildren(filteredChildren);
        return copied;
    }

    private Set<String> splitPermissions(String permissions) {
        Set<String> result = new HashSet<>();
        for (String item : permissions.split(",")) {
            if (StringUtils.isNotEmpty(item)) {
                result.add(item.trim());
            }
        }
        return result;
    }

    private void stripGlobalRoleCapabilities(Set<Long> allowedMenuIds, Set<String> allowedPermissions) {
        allowedMenuIds.removeIf(GLOBAL_ROLE_MENU_IDS::contains);
        allowedPermissions.removeIf(item -> item != null && item.startsWith(GLOBAL_ROLE_PERMISSION_PREFIX));
    }

    private record RuntimeContext(Set<Long> distMenuIdSet,
                                  Set<Long> allowedMenuIdSet,
                                  Set<String> distPermissionSet,
                                  Set<String> allowedPermissionSet) {
    }

    private record DistMenuContext(Map<Long, DistPermissionMenuTreeNodeVO> nodeMap,
                                   Set<Long> distMenuIdSet,
                                   Set<String> distPermissionSet) {
    }
}
