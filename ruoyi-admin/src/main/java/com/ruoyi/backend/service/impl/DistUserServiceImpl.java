package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistOrganizationTree;
import com.ruoyi.backend.entity.domain.DistPermissionRole;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserChangeLog;
import com.ruoyi.backend.entity.dto.DistUserChangeLogQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserEmployeeUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserManageQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.backend.entity.dto.DistUserParentBindDTO;
import com.ruoyi.backend.entity.dto.DistUserPermissionResetDTO;
import com.ruoyi.backend.entity.dto.DistUserRegionUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserStatusUpdateDTO;
import com.ruoyi.backend.entity.vo.DistUserArchiveVO;
import com.ruoyi.backend.entity.vo.DistUserChangeLogVO;
import com.ruoyi.backend.entity.vo.DistUserDashboardVO;
import com.ruoyi.backend.entity.vo.DistUserManageVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistUserOptionVO;
import com.ruoyi.backend.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistPermissionRoleMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserChangeLogMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.DistPermissionRuntimeService;
import com.ruoyi.backend.service.IDistOrganizationTreeService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistUserServiceImpl extends ServiceImpl<DistUserMapper, DistUser> implements IDistUserService {

    private static final List<String> ALLOWED_JOB_STATUS = List.of("active", "suspended", "transferred", "left");

    private final IDistOrganizationTreeService distOrganizationTreeService;
    private final DistPermissionRoleMapper distPermissionRoleMapper;
    private final DistStoreMapper distStoreMapper;
    private final DistUserChangeLogMapper distUserChangeLogMapper;
    private final DistAccessScopeService distAccessScopeService;
    private final DistPermissionRuntimeService distPermissionRuntimeService;
    private final ObjectMapper objectMapper;

    @Override
    public IPage<DistUserManageVO> listManagePage(DistUserManageQueryDTO query) {
        Page<DistUserManageVO> page = new Page<>(
            query.getPageNum() != null ? query.getPageNum() : 1,
            query.getPageSize() != null ? query.getPageSize() : 10
        );
        List<Long> scopeIds = mergeScopeIds(resolveVisibleUserIds(true), resolveScopeIds(query.getTreeNodeId()));
        if (scopeIds != null && scopeIds.isEmpty()) {
            page.setRecords(Collections.emptyList());
            page.setTotal(0);
            return page;
        }
        return baseMapper.selectManagePage(
            page,
            normalizeText(query.getKeyword()),
            normalizeText(query.getPhone()),
            normalizeText(query.getRoleType()),
            query.getLevel(),
            query.getStatus(),
            normalizeText(query.getJobStatus()),
            query.getParentId(),
            query.getStoreId(),
            normalizeText(query.getProvinceName()),
            normalizeText(query.getCityName()),
            normalizeText(query.getDistrictName()),
            scopeIds
        );
    }

    @Override
    public DistUserDashboardVO getDashboard() {
        List<DistUser> users = listManagedUsers(true);
        DistUserDashboardVO dashboard = new DistUserDashboardVO();
        dashboard.setTotalCount((long) users.size());
        dashboard.setEnabledCount(users.stream().filter(user -> !Boolean.TRUE.equals(user.getStatus())).count());
        dashboard.setDisabledCount(users.stream().filter(user -> Boolean.TRUE.equals(user.getStatus())).count());
        dashboard.setActiveCount(users.stream().filter(user -> "active".equalsIgnoreCase(user.getJobStatus())).count());
        dashboard.setProvinceCount(countByLevel(users, DistUserLevel.PROVINCE_AGENT));
        dashboard.setCityCount(countByLevel(users, DistUserLevel.CITY_AGENT));
        dashboard.setDistrictCount(countByLevel(users, DistUserLevel.DISTRICT_AGENT));
        dashboard.setStoreCount(countByLevel(users, DistUserLevel.STORE));
        dashboard.setSalesmanCount(countByLevel(users, DistUserLevel.SALESMAN));
        return dashboard;
    }

    @Override
    public List<DistUserTreeNodeVO> getOrganizationTree() {
        List<DistUser> users = listManagedUsers(true);
        Map<Long, Integer> childrenCountMap = buildChildrenCountMap(users);
        Map<Long, DistUserTreeNodeVO> nodeMap = new LinkedHashMap<>();
        for (DistUser user : users) {
            DistUserTreeNodeVO node = new DistUserTreeNodeVO();
            node.setId(user.getId());
            node.setUsername(user.getUsername());
            node.setRealName(user.getRealName());
            node.setPhone(user.getPhone());
            node.setRoleType(user.getRoleType() != null ? user.getRoleType().getCode() : null);
            node.setLevel(user.getLevel() != null ? user.getLevel().getCode() : null);
            node.setStatus(user.getStatus());
            node.setJobStatus(user.getJobStatus());
            node.setChildrenCount(childrenCountMap.getOrDefault(user.getId(), 0));
            node.setLabel(buildOptionLabel(user));
            nodeMap.put(user.getId(), node);
        }

        List<DistUserTreeNodeVO> roots = new ArrayList<>();
        for (DistUser user : users) {
            DistUserTreeNodeVO current = nodeMap.get(user.getId());
            if (user.getParentId() != null && nodeMap.containsKey(user.getParentId())) {
                nodeMap.get(user.getParentId()).getChildren().add(current);
            } else {
                roots.add(current);
            }
        }
        sortTreeNodes(roots);
        return roots;
    }

    @Override
    public DistUserArchiveVO getArchive(Long id) {
        distAccessScopeService.assertUserAccessible(id, true);
        DistUserManageVO profile = baseMapper.selectManageDetail(id);
        if (profile == null) {
            throw new ServiceException("组织成员不存在");
        }
        DistUser current = getById(id);
        DistUserArchiveVO archive = new DistUserArchiveVO();
        archive.setProfile(profile);
        archive.setUpline(buildUpline(current));
        archive.setSubordinates(getSubordinates(id).stream().map(this::toOption).collect(Collectors.toList()));
        archive.setRecentLogs(distUserChangeLogMapper.selectRecentByUserId(id, 20));
        return archive;
    }

    @Override
    public DistUser getManageInfo(Long id) {
        distAccessScopeService.assertUserAccessible(id, true);
        DistUser user = baseMapper.selectManageUser(id);
        if (user == null) {
            throw new ServiceException("缁勭粐鎴愬憳涓嶅瓨鍦");
        }
        return user;
    }

    @Override
    public List<DistUserOptionVO> getParentOptions(Integer level, Long excludeUserId) {
        DistUserLevel currentLevel = EnumUtils.getByCode(DistUserLevel.class, level);
        validateManagedLevel(currentLevel);
        if (DistUserLevel.ADMIN == currentLevel) {
            return Collections.emptyList();
        }
        int expectedParentLevel = currentLevel.getCode() + 1;
        Set<Long> excludedIds = new HashSet<>();
        if (excludeUserId != null) {
            excludedIds.add(excludeUserId);
            excludedIds.addAll(loadDescendantIds(excludeUserId));
        }
        return listManagedUsers(true).stream()
            .filter(user -> user.getLevel() != null && Objects.equals(user.getLevel().getCode(), expectedParentLevel))
            .filter(user -> !Boolean.TRUE.equals(user.getStatus()))
            .filter(user -> !excludedIds.contains(user.getId()))
            .sorted(buildUserComparator())
            .map(this::toOption)
            .collect(Collectors.toList());
    }

    @Override
    public List<DistPermissionRoleOptionVO> getPermissionRoleOptions() {
        List<DistPermissionRoleOptionVO> options = distPermissionRoleMapper.selectEnabledOptions();
        if (options.isEmpty() || distAccessScopeService.hasFullAccess()) {
            return options;
        }
        Set<Long> allowedMenuIds = distPermissionRuntimeService.getCurrentAllowedDistMenuIds();
        if (allowedMenuIds == null) {
            return options;
        }
        return options.stream()
            .filter(option -> canAssignPermissionRole(option.getId(), allowedMenuIds))
            .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addDistUser(DistUserManageSaveDTO dto) {
        distAccessScopeService.assertDirectChildCreation(dto.getParentId());
        assertPermissionRoleAssignableIfChanged(null, dto.getPermissionRoleId());
        DistUser distUser = new DistUser();
        applySaveDto(distUser, dto);
        if (!checkPhoneUnique(distUser)) {
            throw new ServiceException("新增账号失败，手机号已存在");
        }
        distUser.setPermissionVersion(1);
        distUser.setCreateBy(SecurityUtils.getUsername());
        if (!save(distUser)) {
            throw new ServiceException("新增账号失败");
        }
        refreshOrganizationRelations();
        logChange(distUser.getId(), "CREATE", "新增账号", null, distUser,
            "新增组织账号：" + buildOptionLabel(distUser), dto.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editDistUser(DistUserManageSaveDTO dto) {
        DistUser existing = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(existing.getId(), false);
        DistUser before = copyUser(existing);
        assertPermissionRoleAssignableIfChanged(before.getPermissionRoleId(), dto.getPermissionRoleId());
        applySaveDto(existing, dto);
        if (!checkPhoneUnique(existing)) {
            throw new ServiceException("修改账号失败，手机号已存在");
        }
        if (isHierarchyChanged(before, existing)) {
            existing.setLastTransferTime(new Date());
        }
        existing.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(existing)) {
            throw new ServiceException("修改账号失败");
        }
        refreshOrganizationRelations();
        logChange(existing.getId(), "PROFILE_UPDATE", "编辑档案", before, existing,
            buildDiffSummary(before, existing), dto.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateEmployeeFlag(DistUserEmployeeUpdateDTO dto) {
        DistUser distUser = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(distUser.getId(), false);
        DistUser before = copyUser(distUser);
        distUser.setIsStoreEmployee(dto.getIsStoreEmployee());
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("更新正式员工标记失败");
        }
        logChange(distUser.getId(), "EMPLOYEE_FLAG", "正式员工标记", before, distUser,
            "正式员工标记调整为" + yesNo(dto.getIsStoreEmployee()), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindParent(DistUserParentBindDTO dto) {
        DistUser distUser = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(distUser.getId(), false);
        DistUser before = copyUser(distUser);
        distUser.setParentId(dto.getParentId());
        normalizeStoreBinding(distUser);
        validateUserForManagement(distUser, distUser.getId());
        distUser.setLastTransferTime(new Date());
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("绑定上下级失败");
        }
        refreshOrganizationRelations();
        logChange(distUser.getId(), "PARENT_BIND", "绑定上下级", before, distUser,
            "上级绑定调整为" + resolveParentLabel(distUser.getParentId()), dto.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRegion(DistUserRegionUpdateDTO dto) {
        DistUser distUser = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(distUser.getId(), false);
        DistUser before = copyUser(distUser);
        applyRegion(distUser, dto.getProvinceName(), dto.getCityName(), dto.getDistrictName());
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("调整区域失败");
        }
        logChange(distUser.getId(), "REGION_UPDATE", "调整区域", before, distUser,
            buildRegionSummary(before, distUser), dto.getRemark());

        if (Boolean.TRUE.equals(dto.getCascadeToChildren())) {
            List<DistUser> children = list(
                new LambdaQueryWrapper<DistUser>()
                    .in(DistUser::getId, loadDescendantIds(dto.getId()))
                    .ne(DistUser::getId, dto.getId())
            );
            if (!children.isEmpty()) {
                Date now = new Date();
                for (DistUser child : children) {
                    DistUser childBefore = copyUser(child);
                    applyRegion(child, dto.getProvinceName(), dto.getCityName(), dto.getDistrictName());
                    child.setUpdateBy(SecurityUtils.getUsername());
                    child.setUpdateTime(now);
                }
                updateBatchById(children);
                for (DistUser child : children) {
                    logChange(child.getId(), "REGION_CASCADE", "级联区域同步", null, child,
                        "跟随上级同步区域为" + buildRegionText(child), dto.getRemark());
                }
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(DistUserStatusUpdateDTO dto) {
        validateJobStatus(dto.getJobStatus());
        DistUser distUser = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(distUser.getId(), false);
        DistUser before = copyUser(distUser);
        distUser.setStatus(dto.getStatus());
        distUser.setJobStatus(dto.getJobStatus());
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("更新账号状态失败");
        }
        logChange(distUser.getId(), "STATUS_UPDATE", "冻结启用账号", before, distUser,
            "账号状态切换为" + (Boolean.TRUE.equals(dto.getStatus()) ? "停用" : "启用") + "，在岗状态为" + dto.getJobStatus(), dto.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPermission(DistUserPermissionResetDTO dto) {
        assertPermissionRoleAdmin();
        DistUser distUser = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(distUser.getId(), false);
        DistUser before = copyUser(distUser);
        distUser.setPermissionVersion(distUser.getPermissionVersion() == null ? 1 : distUser.getPermissionVersion() + 1);
        distUser.setPermissionResetBy(SecurityUtils.getUsername());
        distUser.setPermissionResetTime(new Date());
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("重置权限失败");
        }
        logChange(distUser.getId(), "PERMISSION_RESET", "重置权限", before, distUser,
            "权限版本重置为 V" + distUser.getPermissionVersion(), dto.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeDistUser(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return;
        }
        List<Long> idList = List.of(ids);
        for (Long id : idList) {
            distAccessScopeService.assertUserAccessible(id, false);
        }
        long childrenCount = count(new LambdaQueryWrapper<DistUser>().in(DistUser::getParentId, idList));
        if (childrenCount > 0) {
            throw new ServiceException("请先迁移下级成员后再删除");
        }
        List<DistUser> users = listByIds(idList);
        for (DistUser user : users) {
            logChange(user.getId(), "DELETE", "删除账号", user, null, "删除组织账号：" + buildOptionLabel(user), null);
        }
        if (!removeByIds(idList)) {
            throw new ServiceException("删除账号失败");
        }
        refreshOrganizationRelations();
    }

    @Override
    public IPage<DistUserChangeLogVO> listChangeLogs(DistUserChangeLogQueryDTO query) {
        Page<DistUserChangeLogVO> page = new Page<>(
            query.getPageNum() != null ? query.getPageNum() : 1,
            query.getPageSize() != null ? query.getPageSize() : 10
        );
        List<Long> scopeIds = mergeScopeIds(resolveVisibleUserIds(true), resolveScopeIds(query.getTreeNodeId()));
        if (scopeIds != null && scopeIds.isEmpty()) {
            page.setRecords(Collections.emptyList());
            page.setTotal(0);
            return page;
        }
        return distUserChangeLogMapper.selectManagePage(
            page,
            query.getUserId(),
            normalizeText(query.getKeyword()),
            normalizeText(query.getChangeType()),
            scopeIds
        );
    }

    @Override
    public List<DistUser> getSubordinates(Long userId) {
        return list(
            new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getParentId, userId)
                .orderByDesc(DistUser::getLevel)
                .orderByAsc(DistUser::getId)
        );
    }

    @Override
    public List<DistUser> traceUpline(Long userId) {
        List<DistUser> chain = new ArrayList<>();
        Long currentId = userId;
        int maxDepth = 10;
        while (currentId != null && maxDepth-- > 0) {
            DistUser user = getById(currentId);
            if (user == null) {
                break;
            }
            if (user.getLevel() != null && user.getLevel().getCode() >= 1) {
                chain.add(0, user);
            }
            currentId = user.getParentId();
        }
        return chain;
    }

    @Override
    public boolean countByPromotionCode(String code) {
        return count(new LambdaQueryWrapper<DistUser>().eq(DistUser::getPromotionCode, code)) > 0;
    }

    private long countByLevel(List<DistUser> users, DistUserLevel level) {
        return users.stream()
            .filter(user -> user.getLevel() == level)
            .count();
    }

    private List<DistUser> listManagedUsers(boolean includeSelf) {
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER)
            .orderByDesc(DistUser::getLevel)
            .orderByAsc(DistUser::getCreateTime)
            .orderByAsc(DistUser::getId);
        List<Long> visibleIds = resolveVisibleUserIds(includeSelf);
        if (visibleIds != null) {
            if (visibleIds.isEmpty()) {
                return Collections.emptyList();
            }
            wrapper.in(DistUser::getId, visibleIds);
        }
        return list(wrapper);
    }

    private void applySaveDto(DistUser distUser, DistUserManageSaveDTO dto) {
        DistUserRoleType roleType = EnumUtils.getByCode(DistUserRoleType.class, dto.getRoleType());
        DistUserLevel level = EnumUtils.getByCode(DistUserLevel.class, dto.getLevel());
        validateManagedLevel(level);
        validateRoleLevel(roleType, level);
        validateJobStatus(dto.getJobStatus());

        distUser.setUsername(normalizeText(dto.getUsername()));
        distUser.setRealName(normalizeText(dto.getRealName()));
        distUser.setIdCardNo(normalizeText(dto.getIdCardNo()));
        distUser.setEmail(normalizeText(dto.getEmail()));
        distUser.setPhone(normalizeText(dto.getPhone()));
        distUser.setAvatar(normalizeText(dto.getAvatar()));
        distUser.setRoleType(roleType);
        distUser.setLevel(level);
        distUser.setParentId(dto.getParentId());
        distUser.setReferrerId(dto.getReferrerId());
        distUser.setPromotionCode(normalizeText(dto.getPromotionCode()));
        distUser.setStoreId(dto.getStoreId());
        distUser.setIsStoreEmployee(Boolean.TRUE.equals(dto.getIsStoreEmployee()));
        distUser.setStatus(Boolean.TRUE.equals(dto.getStatus()));
        distUser.setSysUserId(dto.getSysUserId());
        distUser.setPermissionRoleId(dto.getPermissionRoleId());
        distUser.setProvinceName(normalizeText(dto.getProvinceName()));
        distUser.setCityName(normalizeText(dto.getCityName()));
        distUser.setDistrictName(normalizeText(dto.getDistrictName()));
        distUser.setJobStatus(normalizeText(dto.getJobStatus()));
        distUser.setRemark(normalizeText(dto.getRemark()));

        normalizeStoreBinding(distUser);
        validateUserForManagement(distUser, distUser.getId());
    }

    private void normalizeStoreBinding(DistUser distUser) {
        if (distUser.getLevel() == DistUserLevel.ADMIN
            || distUser.getLevel() == DistUserLevel.PROVINCE_AGENT
            || distUser.getLevel() == DistUserLevel.CITY_AGENT
            || distUser.getLevel() == DistUserLevel.DISTRICT_AGENT) {
            distUser.setStoreId(null);
            distUser.setIsStoreEmployee(false);
        }
        if (distUser.getLevel() == DistUserLevel.SALESMAN && distUser.getParentId() != null) {
            DistUser parent = getById(distUser.getParentId());
            if (parent != null && parent.getLevel() == DistUserLevel.STORE) {
                if (distUser.getStoreId() == null) {
                    distUser.setStoreId(parent.getStoreId());
                }
                inheritRegion(distUser, parent);
            }
        }
        if (distUser.getParentId() != null) {
            DistUser parent = getById(distUser.getParentId());
            if (parent != null) {
                inheritRegion(distUser, parent);
            }
        }
    }

    private void validateUserForManagement(DistUser distUser, Long currentUserId) {
        validateManagedLevel(distUser.getLevel());
        validateRoleLevel(distUser.getRoleType(), distUser.getLevel());
        validateParent(distUser, currentUserId);
        validateStore(distUser);
        validatePermissionRole(distUser);
    }

    private void validateManagedLevel(DistUserLevel level) {
        if (level == null || level == DistUserLevel.OWNER) {
            throw new ServiceException("该页面仅支持六级组织账号管理");
        }
    }

    private void validateRoleLevel(DistUserRoleType roleType, DistUserLevel level) {
        if (roleType == null || level == null) {
            throw new ServiceException("角色类型或组织层级不能为空");
        }
        Map<DistUserRoleType, DistUserLevel> mapping = Map.of(
            DistUserRoleType.SALESMAN, DistUserLevel.SALESMAN,
            DistUserRoleType.STORE, DistUserLevel.STORE,
            DistUserRoleType.DISTRICT_AGENT, DistUserLevel.DISTRICT_AGENT,
            DistUserRoleType.CITY_AGENT, DistUserLevel.CITY_AGENT,
            DistUserRoleType.PROVINCE_AGENT, DistUserLevel.PROVINCE_AGENT,
            DistUserRoleType.ADMIN, DistUserLevel.ADMIN
        );
        if (!Objects.equals(mapping.get(roleType), level)) {
            throw new ServiceException("角色类型与组织层级不匹配");
        }
    }

    private void validateJobStatus(String jobStatus) {
        if (!ALLOWED_JOB_STATUS.contains(jobStatus)) {
            throw new ServiceException("不支持的在岗状态：" + jobStatus);
        }
    }

    private void validateParent(DistUser distUser, Long currentUserId) {
        if (distUser.getLevel() == DistUserLevel.ADMIN) {
            if (distUser.getParentId() != null) {
                throw new ServiceException("总部账号不能绑定上级");
            }
            return;
        }
        if (distUser.getParentId() == null) {
            throw new ServiceException("当前层级必须绑定上级");
        }
        if (Objects.equals(distUser.getId(), distUser.getParentId())) {
            throw new ServiceException("不能将自己设置为上级");
        }
        DistUser parent = getById(distUser.getParentId());
        if (parent == null) {
            throw new ServiceException("上级账号不存在");
        }
        distAccessScopeService.assertUserAccessible(parent.getId(), true);
        validateManagedLevel(parent.getLevel());
        int expectedParentLevel = distUser.getLevel().getCode() + 1;
        if (!Objects.equals(parent.getLevel().getCode(), expectedParentLevel)) {
            throw new ServiceException("上级层级不匹配，应绑定到上一层组织");
        }
        if (currentUserId != null && loadDescendantIds(currentUserId).contains(distUser.getParentId())) {
            throw new ServiceException("不能绑定到自己的下级，避免形成循环");
        }
    }

    private void validateStore(DistUser distUser) {
        if (distUser.getLevel() == DistUserLevel.STORE && distUser.getStoreId() == null) {
            throw new ServiceException("门店账号必须绑定门店");
        }
        if (distUser.getLevel() == DistUserLevel.SALESMAN && distUser.getStoreId() == null) {
            throw new ServiceException("业务员账号必须绑定所属门店");
        }
        if (distUser.getStoreId() != null) {
            DistStore store = distStoreMapper.selectById(distUser.getStoreId());
            if (store == null) {
                throw new ServiceException("绑定的门店不存在");
            }
        }
        if (distUser.getLevel() == DistUserLevel.SALESMAN && distUser.getParentId() != null) {
            DistUser parent = getById(distUser.getParentId());
            if (parent != null && parent.getStoreId() != null && !Objects.equals(parent.getStoreId(), distUser.getStoreId())) {
                throw new ServiceException("业务员门店必须与所属门店账号一致");
            }
        }
    }

    private void validatePermissionRole(DistUser distUser) {
        if (distUser.getPermissionRoleId() == null) {
            return;
        }
        DistPermissionRole role = distPermissionRoleMapper.selectById(distUser.getPermissionRoleId());
        if (role == null || !"0".equals(role.getDelFlag())) {
            throw new ServiceException("缁戝畾鐨勬潈闄愯鑹蹭笉瀛樺湪");
        }
        if (!"0".equals(role.getStatus())) {
            throw new ServiceException("缁戝畾鐨勬潈闄愯鑹茶鍋滅敤锛岃鍏堝惎鐢�");
        }
        if (StringUtils.isNotEmpty(role.getApplicableLevels())
            && Arrays.stream(role.getApplicableLevels().split(","))
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .noneMatch(item -> Objects.equals(item, String.valueOf(distUser.getLevel().getCode())))) {
            throw new ServiceException("褰撳墠鏉冮檺瑙掕壊涓嶉€傜敤浜庤缁勭粐灞傜骇");
        }
        if (StringUtils.isNotEmpty(role.getApplicableRoleTypes())
            && Arrays.stream(role.getApplicableRoleTypes().split(","))
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .noneMatch(item -> Objects.equals(item, distUser.getRoleType().getCode()))) {
            throw new ServiceException("褰撳墠鏉冮檺瑙掕壊涓嶉€傜敤浜庤宀椾綅绫诲瀷");
        }
    }

    private void assertPermissionRoleAssignableIfChanged(Long beforeRoleId, Long afterRoleId) {
        if (Objects.equals(beforeRoleId, afterRoleId)) {
            return;
        }
        assertPermissionRoleAssignable(afterRoleId);
    }

    private void assertPermissionRoleAssignable(Long roleId) {
        if (roleId == null || distAccessScopeService.hasFullAccess()) {
            return;
        }
        Set<Long> allowedMenuIds = distPermissionRuntimeService.getCurrentAllowedDistMenuIds();
        if (!canAssignPermissionRole(roleId, allowedMenuIds)) {
            throw new ServiceException("当前账号不可分配该权限角色，请选择权限范围不超过自身的角色");
        }
    }

    private boolean canAssignPermissionRole(Long roleId, Set<Long> allowedMenuIds) {
        if (roleId == null || allowedMenuIds == null) {
            return true;
        }
        DistPermissionRole role = distPermissionRoleMapper.selectById(roleId);
        if (role == null || !"0".equals(role.getDelFlag()) || !"0".equals(role.getStatus())) {
            return false;
        }
        List<Long> roleMenuIds = distPermissionRoleMapper.selectCheckedMenuIds(roleId);
        if (roleMenuIds == null || roleMenuIds.isEmpty()) {
            return true;
        }
        return allowedMenuIds.containsAll(roleMenuIds);
    }

    private void assertPermissionRoleAdminIfChanged(Long beforeRoleId, Long afterRoleId) {
        if (Objects.equals(beforeRoleId, afterRoleId)) {
            return;
        }
        assertPermissionRoleAdmin();
    }

    private void assertPermissionRoleAdmin() {
        if (!distAccessScopeService.hasFullAccess()) {
            throw new ServiceException("仅总部管理员可配置或重置权限角色");
        }
    }

    private void refreshOrganizationRelations() {
        rebuildOrganizationTree();
        refreshStoreBindings();
    }

    private void rebuildOrganizationTree() {
        List<DistUser> users = listManagedUsers(true);
        Map<Long, DistUser> userMap = users.stream().collect(Collectors.toMap(DistUser::getId, item -> item));
        distOrganizationTreeService.remove(new LambdaQueryWrapper<>());
        List<DistOrganizationTree> relations = new ArrayList<>();
        for (DistUser user : users) {
            List<Long> lineage = buildLineage(user, userMap);
            for (int i = lineage.size() - 1; i >= 0; i--) {
                DistOrganizationTree relation = new DistOrganizationTree();
                relation.setAncestorId(lineage.get(i));
                relation.setDescendantId(user.getId());
                relation.setDepth(lineage.size() - 1 - i);
                relation.setPath(lineage.subList(i, lineage.size()).stream()
                    .map(String::valueOf)
                    .collect(Collectors.joining(",")));
                relations.add(relation);
            }
        }
        if (!relations.isEmpty()) {
            distOrganizationTreeService.saveBatch(relations, 200);
        }
    }

    private List<Long> buildLineage(DistUser user, Map<Long, DistUser> userMap) {
        Deque<Long> stack = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        Long currentId = user.getId();
        int maxDepth = 10;
        while (currentId != null && maxDepth-- > 0) {
            if (!visited.add(currentId)) {
                throw new ServiceException("检测到组织链路循环，请检查上级绑定关系");
            }
            stack.push(currentId);
            DistUser current = userMap.get(currentId);
            currentId = current != null ? current.getParentId() : null;
        }
        return new ArrayList<>(stack);
    }

    private void refreshStoreBindings() {
        List<DistStore> stores = distStoreMapper.selectList(null);
        if (stores.isEmpty()) {
            return;
        }
        Map<Long, DistStore> storeMap = stores.stream().collect(Collectors.toMap(DistStore::getId, item -> item));
        List<DistUser> users = listManagedUsers(true);
        Map<Long, DistUser> userMap = users.stream().collect(Collectors.toMap(DistUser::getId, item -> item));
        Set<Long> boundStoreIds = new HashSet<>();
        for (DistUser user : users) {
            if (user.getLevel() != DistUserLevel.STORE || user.getStoreId() == null) {
                continue;
            }
            DistStore store = storeMap.get(user.getStoreId());
            if (store == null) {
                continue;
            }
            boundStoreIds.add(store.getId());
            store.setUserId(user.getId());
            store.setDistrictAgentId(findAncestorId(userMap, user.getParentId(), DistUserLevel.DISTRICT_AGENT));
            store.setCityAgentId(findAncestorId(userMap, user.getParentId(), DistUserLevel.CITY_AGENT));
            store.setProvinceAgentId(findAncestorId(userMap, user.getParentId(), DistUserLevel.PROVINCE_AGENT));
            store.setUpdateBy(SecurityUtils.getUsername());
            distStoreMapper.updateById(store);
        }
        for (DistStore store : stores) {
            if (!boundStoreIds.contains(store.getId()) && store.getUserId() != null) {
                store.setUserId(null);
                store.setUpdateBy(SecurityUtils.getUsername());
                distStoreMapper.updateById(store);
            }
        }
    }

    private Long findAncestorId(Map<Long, DistUser> userMap, Long startParentId, DistUserLevel targetLevel) {
        Long currentId = startParentId;
        int maxDepth = 10;
        while (currentId != null && maxDepth-- > 0) {
            DistUser current = userMap.get(currentId);
            if (current == null) {
                return null;
            }
            if (current.getLevel() == targetLevel) {
                return current.getId();
            }
            currentId = current.getParentId();
        }
        return null;
    }

    private List<Long> resolveScopeIds(Long treeNodeId) {
        if (treeNodeId == null) {
            return null;
        }
        List<DistOrganizationTree> relations = distOrganizationTreeService.list(
            new LambdaQueryWrapper<DistOrganizationTree>().eq(DistOrganizationTree::getAncestorId, treeNodeId)
        );
        if (relations.isEmpty()) {
            return exists(new LambdaQueryWrapper<DistUser>().eq(DistUser::getId, treeNodeId))
                ? List.of(treeNodeId)
                : Collections.emptyList();
        }
        return relations.stream()
            .map(DistOrganizationTree::getDescendantId)
            .distinct()
            .collect(Collectors.toList());
    }

    private Set<Long> loadDescendantIds(Long userId) {
        List<DistOrganizationTree> relations = distOrganizationTreeService.list(
            new LambdaQueryWrapper<DistOrganizationTree>()
                .eq(DistOrganizationTree::getAncestorId, userId)
                .gt(DistOrganizationTree::getDepth, 0)
        );
        if (!relations.isEmpty()) {
            return relations.stream().map(DistOrganizationTree::getDescendantId).collect(Collectors.toSet());
        }
        Map<Long, List<DistUser>> childrenMap = listManagedUsers(true).stream()
            .filter(user -> user.getParentId() != null)
            .collect(Collectors.groupingBy(DistUser::getParentId));
        Set<Long> descendants = new LinkedHashSet<>();
        collectChildren(userId, childrenMap, descendants);
        return descendants;
    }

    private void collectChildren(Long userId, Map<Long, List<DistUser>> childrenMap, Set<Long> descendants) {
        List<DistUser> children = childrenMap.getOrDefault(userId, Collections.emptyList());
        for (DistUser child : children) {
            if (descendants.add(child.getId())) {
                collectChildren(child.getId(), childrenMap, descendants);
            }
        }
    }

    private List<DistUserOptionVO> buildUpline(DistUser current) {
        List<DistUserOptionVO> options = new ArrayList<>();
        Long parentId = current.getParentId();
        int maxDepth = 10;
        while (parentId != null && maxDepth-- > 0) {
            DistUser parent = getById(parentId);
            if (parent == null) {
                break;
            }
            options.add(0, toOption(parent));
            parentId = parent.getParentId();
        }
        return options;
    }

    private DistUserOptionVO toOption(DistUser user) {
        DistUserOptionVO option = new DistUserOptionVO();
        option.setId(user.getId());
        option.setUsername(user.getUsername());
        option.setRealName(user.getRealName());
        option.setPhone(user.getPhone());
        option.setLevel(user.getLevel() != null ? user.getLevel().getCode() : null);
        option.setStatus(user.getStatus());
        option.setLabel(buildOptionLabel(user));
        return option;
    }

    private String buildOptionLabel(DistUser user) {
        String levelText = user.getLevel() != null ? resolveLevelText(user.getLevel().getCode()) : "未知层级";
        String name = StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername();
        return name + " / " + levelText + " / " + user.getPhone();
    }

    private String resolveLevelText(Integer level) {
        if (Objects.equals(level, 1)) {
            return "业务员";
        }
        if (Objects.equals(level, 2)) {
            return "门店";
        }
        if (Objects.equals(level, 3)) {
            return "区县代";
        }
        if (Objects.equals(level, 4)) {
            return "市代";
        }
        if (Objects.equals(level, 5)) {
            return "省代";
        }
        if (Objects.equals(level, 6)) {
            return "总部";
        }
        return "未知";
    }

    private void sortTreeNodes(List<DistUserTreeNodeVO> nodes) {
        nodes.sort(Comparator
            .comparing(DistUserTreeNodeVO::getLevel, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(DistUserTreeNodeVO::getId));
        for (DistUserTreeNodeVO node : nodes) {
            if (!node.getChildren().isEmpty()) {
                sortTreeNodes(node.getChildren());
            }
        }
    }

    private Map<Long, Integer> buildChildrenCountMap(List<DistUser> users) {
        Map<Long, Integer> result = new HashMap<>();
        for (DistUser user : users) {
            if (user.getParentId() != null) {
                result.merge(user.getParentId(), 1, Integer::sum);
            }
        }
        return result;
    }

    private DistUser getRequiredUser(Long id) {
        DistUser user = getById(id);
        if (user == null) {
            throw new ServiceException("组织成员不存在");
        }
        return user;
    }

    private DistUser copyUser(DistUser source) {
        DistUser target = new DistUser();
        BeanUtils.copyProperties(source, target);
        return target;
    }

    private boolean checkPhoneUnique(DistUser distUser) {
        Long id = distUser.getId() != null ? distUser.getId() : -1L;
        return !exists(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getPhone, distUser.getPhone())
            .ne(id != -1L, DistUser::getId, id));
    }

    private void applyRegion(DistUser user, String provinceName, String cityName, String districtName) {
        if (provinceName != null) {
            user.setProvinceName(normalizeText(provinceName));
        }
        if (cityName != null) {
            user.setCityName(normalizeText(cityName));
        }
        if (districtName != null) {
            user.setDistrictName(normalizeText(districtName));
        }
    }

    private void inheritRegion(DistUser child, DistUser parent) {
        if (StringUtils.isEmpty(child.getProvinceName())) {
            child.setProvinceName(parent.getProvinceName());
        }
        if (StringUtils.isEmpty(child.getCityName())) {
            child.setCityName(parent.getCityName());
        }
        if (StringUtils.isEmpty(child.getDistrictName())) {
            child.setDistrictName(parent.getDistrictName());
        }
    }

    private boolean isHierarchyChanged(DistUser before, DistUser after) {
        return !Objects.equals(before.getParentId(), after.getParentId())
            || before.getLevel() != after.getLevel()
            || !Objects.equals(before.getStoreId(), after.getStoreId());
    }

    private String buildDiffSummary(DistUser before, DistUser after) {
        List<String> changes = new ArrayList<>();
        appendChange(changes, "姓名", before.getRealName(), after.getRealName());
        appendChange(changes, "手机号", before.getPhone(), after.getPhone());
        appendChange(changes, "层级", resolveLevelText(codeOf(before.getLevel())), resolveLevelText(codeOf(after.getLevel())));
        appendChange(changes, "上级", resolveParentLabel(before.getParentId()), resolveParentLabel(after.getParentId()));
        appendChange(changes, "区域", buildRegionText(before), buildRegionText(after));
        appendChange(changes, "在岗状态", before.getJobStatus(), after.getJobStatus());
        appendChange(changes, "账号状态", yesNo(!Boolean.TRUE.equals(before.getStatus())), yesNo(!Boolean.TRUE.equals(after.getStatus())));
        if (changes.isEmpty()) {
            return "更新了组织档案";
        }
        return String.join("；", changes);
    }

    private void appendChange(List<String> changes, String field, String before, String after) {
        String beforeText = defaultText(before);
        String afterText = defaultText(after);
        if (!Objects.equals(beforeText, afterText)) {
            changes.add(field + "：" + beforeText + " -> " + afterText);
        }
    }

    private String buildRegionSummary(DistUser before, DistUser after) {
        return "区域由 " + defaultText(buildRegionText(before)) + " 调整为 " + defaultText(buildRegionText(after));
    }

    private String buildRegionText(DistUser user) {
        List<String> parts = new ArrayList<>();
        if (StringUtils.isNotEmpty(user.getProvinceName())) {
            parts.add(user.getProvinceName());
        }
        if (StringUtils.isNotEmpty(user.getCityName())) {
            parts.add(user.getCityName());
        }
        if (StringUtils.isNotEmpty(user.getDistrictName())) {
            parts.add(user.getDistrictName());
        }
        return parts.isEmpty() ? null : String.join(" / ", parts);
    }

    private String resolveParentLabel(Long parentId) {
        if (parentId == null) {
            return "无";
        }
        DistUser parent = getById(parentId);
        return parent == null ? "无" : buildOptionLabel(parent);
    }

    private String yesNo(Boolean value) {
        return Boolean.TRUE.equals(value) ? "是" : "否";
    }

    private String defaultText(String value) {
        return StringUtils.isEmpty(value) ? "-" : value;
    }

    private Integer codeOf(DistUserLevel level) {
        return level != null ? level.getCode() : null;
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Comparator<DistUser> buildUserComparator() {
        return Comparator
            .comparing((DistUser user) -> StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername())
            .thenComparing(DistUser::getId);
    }

    private List<Long> resolveVisibleUserIds(boolean includeSelf) {
        return distAccessScopeService.resolveScopedUserIds(includeSelf);
    }

    private List<Long> mergeScopeIds(List<Long> baseIds, List<Long> treeScopeIds) {
        if (baseIds == null && treeScopeIds == null) {
            return null;
        }
        if (baseIds == null) {
            return treeScopeIds;
        }
        if (treeScopeIds == null) {
            return baseIds;
        }
        Set<Long> baseSet = new LinkedHashSet<>(baseIds);
        return treeScopeIds.stream()
            .filter(baseSet::contains)
            .distinct()
            .collect(Collectors.toList());
    }

    private void logChange(Long userId, String changeType, String actionName, DistUser before, DistUser after,
                           String summary, String remark) {
        DistUserChangeLog log = new DistUserChangeLog();
        log.setUserId(userId);
        log.setChangeType(changeType);
        log.setActionName(actionName);
        log.setChangeSummary(summary);
        log.setBeforeSnapshot(toSnapshot(before));
        log.setAfterSnapshot(toSnapshot(after));
        log.setOperatorName(SecurityUtils.getUsername());
        log.setOperatorSysUserId(SecurityUtils.getUserId());
        log.setRemark(normalizeText(remark));
        log.setCreateTime(new Date());
        distUserChangeLogMapper.insert(log);
    }

    private String toSnapshot(DistUser user) {
        if (user == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", user.getId());
        snapshot.put("username", user.getUsername());
        snapshot.put("realName", user.getRealName());
        snapshot.put("phone", user.getPhone());
        snapshot.put("roleType", user.getRoleType() != null ? user.getRoleType().getCode() : null);
        snapshot.put("level", user.getLevel() != null ? user.getLevel().getCode() : null);
        snapshot.put("parentId", user.getParentId());
        snapshot.put("storeId", user.getStoreId());
        snapshot.put("status", user.getStatus());
        snapshot.put("jobStatus", user.getJobStatus());
        snapshot.put("provinceName", user.getProvinceName());
        snapshot.put("cityName", user.getCityName());
        snapshot.put("districtName", user.getDistrictName());
        snapshot.put("permissionVersion", user.getPermissionVersion());
        snapshot.put("permissionResetBy", user.getPermissionResetBy());
        snapshot.put("permissionResetTime", user.getPermissionResetTime());
        snapshot.put("lastTransferTime", user.getLastTransferTime());
        snapshot.put("remark", user.getRemark());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            return snapshot.toString();
        }
    }
}
