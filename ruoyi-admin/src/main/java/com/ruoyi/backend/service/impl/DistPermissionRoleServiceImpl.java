package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistPermissionRole;
import com.ruoyi.backend.entity.domain.DistPermissionRoleMenu;
import com.ruoyi.backend.entity.domain.DistPermissionRoleScopeUser;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistPermissionRegionDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleQueryDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleSaveDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleStatusDTO;
import com.ruoyi.backend.entity.vo.DistPermissionMenuTreeNodeVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleDetailVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleVO;
import com.ruoyi.backend.enums.DistPermissionDataScope;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistPermissionRoleMapper;
import com.ruoyi.backend.mapper.DistPermissionRoleMenuMapper;
import com.ruoyi.backend.mapper.DistPermissionRoleScopeUserMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.IDistPermissionRoleService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistPermissionRoleServiceImpl implements IDistPermissionRoleService {

    private final DistPermissionRoleMapper distPermissionRoleMapper;
    private final DistPermissionRoleMenuMapper distPermissionRoleMenuMapper;
    private final DistPermissionRoleScopeUserMapper distPermissionRoleScopeUserMapper;
    private final DistUserMapper distUserMapper;
    private final DistAccessScopeService distAccessScopeService;
    private final ObjectMapper objectMapper;

    @Override
    public IPage<DistPermissionRoleVO> listPage(DistPermissionRoleQueryDTO query) {
        assertFullAccess();
        Page<DistPermissionRoleVO> page = new Page<>(
            query.getPageNum() != null ? query.getPageNum() : 1,
            query.getPageSize() != null ? query.getPageSize() : 10
        );
        return distPermissionRoleMapper.selectPageList(
            page,
            normalizeText(query.getKeyword()),
            normalizeText(query.getStatus()),
            query.getLevel(),
            normalizeText(query.getRoleType()),
            normalizeText(query.getDataScope())
        );
    }

    @Override
    public DistPermissionRoleDetailVO getDetail(Long id) {
        assertFullAccess();
        DistPermissionRoleDetailVO detail = distPermissionRoleMapper.selectDetail(id);
        if (detail == null) {
            throw new ServiceException("权限角色不存在");
        }
        detail.setApplicableLevelList(parseIntegerList(detail.getApplicableLevels()));
        detail.setApplicableRoleTypeList(parseStringList(detail.getApplicableRoleTypes()));
        detail.setMenuIds(distPermissionRoleMapper.selectCheckedMenuIds(id).toArray(new Long[0]));
        detail.setScopeUserIds(distPermissionRoleMapper.selectScopeUserIds(id).toArray(new Long[0]));
        detail.setScopeRegions(parseRegions(loadRole(id)));
        return detail;
    }

    @Override
    public List<DistPermissionRoleOptionVO> listEnabledOptions() {
        assertFullAccess();
        return distPermissionRoleMapper.selectEnabledOptions();
    }

    @Override
    public List<DistPermissionMenuTreeNodeVO> getMenuTree() {
        assertFullAccess();
        List<DistPermissionMenuTreeNodeVO> nodes = distPermissionRoleMapper.selectDistMenuNodes();
        Map<Long, DistPermissionMenuTreeNodeVO> nodeMap = new LinkedHashMap<>();
        for (DistPermissionMenuTreeNodeVO node : nodes) {
            nodeMap.put(node.getId(), node);
        }
        List<DistPermissionMenuTreeNodeVO> roots = new ArrayList<>();
        for (DistPermissionMenuTreeNodeVO node : nodes) {
            if (node.getParentId() != null && nodeMap.containsKey(node.getParentId())) {
                nodeMap.get(node.getParentId()).getChildren().add(node);
            } else {
                roots.add(node);
            }
        }
        return roots;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addRole(DistPermissionRoleSaveDTO dto) {
        assertFullAccess();
        normalizeAndValidateDto(dto, false);
        validateUnique(dto.getRoleName(), dto.getRoleKey(), null);
        DistPermissionRole role = new DistPermissionRole();
        applyDto(role, dto);
        role.setCreateBy(SecurityUtils.getUsername());
        role.setDelFlag("0");
        if (distPermissionRoleMapper.insert(role) != 1) {
            throw new ServiceException("新增权限角色失败");
        }
        saveRelations(role.getId(), dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRole(DistPermissionRoleSaveDTO dto) {
        assertFullAccess();
        normalizeAndValidateDto(dto, true);
        DistPermissionRole role = loadRole(dto.getId());
        validateUnique(dto.getRoleName(), dto.getRoleKey(), role.getId());
        applyDto(role, dto);
        role.setUpdateBy(SecurityUtils.getUsername());
        if (distPermissionRoleMapper.updateById(role) != 1) {
            throw new ServiceException("修改权限角色失败");
        }
        clearRelations(role.getId());
        saveRelations(role.getId(), dto);
    }

    @Override
    public void changeStatus(DistPermissionRoleStatusDTO dto) {
        assertFullAccess();
        validateStatus(dto.getStatus());
        DistPermissionRole role = loadRole(dto.getId());
        role.setStatus(dto.getStatus());
        role.setUpdateBy(SecurityUtils.getUsername());
        if (distPermissionRoleMapper.updateById(role) != 1) {
            throw new ServiceException("更新权限角色状态失败");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeRoles(Long[] ids) {
        assertFullAccess();
        if (ids == null || ids.length == 0) {
            return;
        }
        for (Long id : ids) {
            DistPermissionRole role = loadRole(id);
            Long boundUserCount = distPermissionRoleMapper.countBoundUsers(id);
            if (boundUserCount != null && boundUserCount > 0) {
                throw new ServiceException("权限角色【" + role.getRoleName() + "】已绑定成员，不能删除");
            }
        }
        for (Long id : ids) {
            clearRelations(id);
            distPermissionRoleMapper.deleteById(id);
        }
    }

    private void applyDto(DistPermissionRole role, DistPermissionRoleSaveDTO dto) {
        role.setRoleName(normalizeText(dto.getRoleName()));
        role.setRoleKey(normalizeText(dto.getRoleKey()));
        role.setRoleSort(dto.getRoleSort());
        role.setStatus(normalizeText(dto.getStatus()));
        role.setApplicableLevels(joinIntegerList(dto.getApplicableLevels()));
        role.setApplicableRoleTypes(joinStringList(dto.getApplicableRoleTypes()));
        role.setDataScope(normalizeText(dto.getDataScope()));
        role.setStrictLevel(!Boolean.FALSE.equals(dto.getStrictLevel()));
        role.setStrictRegion(!Boolean.FALSE.equals(dto.getStrictRegion()));
        role.setMenuCheckStrictly(!Boolean.FALSE.equals(dto.getMenuCheckStrictly()));
        role.setScopeCheckStrictly(!Boolean.FALSE.equals(dto.getScopeCheckStrictly()));
        role.setScopeRegionJson(toRegionJson(dto.getScopeRegions()));
        role.setRemark(normalizeText(dto.getRemark()));
    }

    private void normalizeAndValidateDto(DistPermissionRoleSaveDTO dto, boolean update) {
        if (update && dto.getId() == null) {
            throw new ServiceException("修改权限角色时缺少角色ID");
        }
        dto.setRoleName(normalizeText(dto.getRoleName()));
        dto.setRoleKey(normalizeText(dto.getRoleKey()));
        dto.setStatus(normalizeText(dto.getStatus()));
        dto.setDataScope(normalizeText(dto.getDataScope()));
        dto.setRemark(normalizeText(dto.getRemark()));
        dto.setApplicableLevels(normalizeApplicableLevels(dto.getApplicableLevels()));
        dto.setApplicableRoleTypes(normalizeApplicableRoleTypes(dto.getApplicableRoleTypes()));
        dto.setMenuIds(normalizeLongArray(dto.getMenuIds()));
        dto.setScopeUserIds(normalizeLongArray(dto.getScopeUserIds()));
        dto.setScopeRegions(normalizeRegions(dto.getScopeRegions()));

        validateStatus(dto.getStatus());
        DistPermissionDataScope dataScope = parseDataScope(dto.getDataScope());
        validateApplicableLevels(dto.getApplicableLevels());
        validateApplicableRoleTypes(dto.getApplicableRoleTypes());
        validateMenuIds(dto.getMenuIds());
        normalizeScopePayload(dto, dataScope);
    }

    private void normalizeScopePayload(DistPermissionRoleSaveDTO dto, DistPermissionDataScope dataScope) {
        switch (dataScope) {
            case CUSTOM_ORG:
                if (dto.getScopeUserIds() == null || dto.getScopeUserIds().length == 0) {
                    throw new ServiceException("自定义组织范围至少需要选择一个组织成员");
                }
                validateScopeUsers(dto.getScopeUserIds());
                dto.setScopeRegions(Collections.emptyList());
                break;
            case CUSTOM_REGION:
                if (dto.getScopeRegions() == null || dto.getScopeRegions().isEmpty()) {
                    throw new ServiceException("自定义区域范围至少需要配置一条区域");
                }
                dto.setScopeUserIds(new Long[0]);
                break;
            default:
                dto.setScopeUserIds(new Long[0]);
                dto.setScopeRegions(Collections.emptyList());
                break;
        }
    }

    private void saveRelations(Long roleId, DistPermissionRoleSaveDTO dto) {
        if (dto.getMenuIds() != null) {
            for (Long menuId : dto.getMenuIds()) {
                if (menuId == null) {
                    continue;
                }
                DistPermissionRoleMenu relation = new DistPermissionRoleMenu();
                relation.setRoleId(roleId);
                relation.setMenuId(menuId);
                distPermissionRoleMenuMapper.insert(relation);
            }
        }
        if (dto.getScopeUserIds() != null) {
            for (Long targetUserId : dto.getScopeUserIds()) {
                if (targetUserId == null) {
                    continue;
                }
                DistPermissionRoleScopeUser relation = new DistPermissionRoleScopeUser();
                relation.setRoleId(roleId);
                relation.setTargetUserId(targetUserId);
                distPermissionRoleScopeUserMapper.insert(relation);
            }
        }
    }

    private void clearRelations(Long roleId) {
        distPermissionRoleMenuMapper.delete(new LambdaQueryWrapper<DistPermissionRoleMenu>()
            .eq(DistPermissionRoleMenu::getRoleId, roleId));
        distPermissionRoleScopeUserMapper.delete(new LambdaQueryWrapper<DistPermissionRoleScopeUser>()
            .eq(DistPermissionRoleScopeUser::getRoleId, roleId));
    }

    private void validateUnique(String roleName, String roleKey, Long excludeId) {
        DistPermissionRole sameName = distPermissionRoleMapper.selectOne(new LambdaQueryWrapper<DistPermissionRole>()
            .eq(DistPermissionRole::getRoleName, roleName)
            .last("limit 1"));
        if (sameName != null && !Objects.equals(sameName.getId(), excludeId)) {
            throw new ServiceException("权限角色名称已存在");
        }
        DistPermissionRole sameKey = distPermissionRoleMapper.selectOne(new LambdaQueryWrapper<DistPermissionRole>()
            .eq(DistPermissionRole::getRoleKey, roleKey)
            .last("limit 1"));
        if (sameKey != null && !Objects.equals(sameKey.getId(), excludeId)) {
            throw new ServiceException("权限角色标识已存在");
        }
    }

    private void assertFullAccess() {
        if (!distAccessScopeService.hasFullAccess()) {
            throw new ServiceException("仅总部管理员可管理分销权限角色");
        }
    }

    private void validateStatus(String status) {
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("权限角色状态仅支持0启用或1停用");
        }
    }

    private DistPermissionDataScope parseDataScope(String dataScope) {
        for (DistPermissionDataScope item : DistPermissionDataScope.values()) {
            if (Objects.equals(item.getCode(), dataScope)) {
                return item;
            }
        }
        throw new ServiceException("数据范围配置不合法");
    }

    private void validateApplicableLevels(List<Integer> levels) {
        if (levels == null || levels.isEmpty()) {
            return;
        }
        Set<Integer> validCodes = Arrays.stream(DistUserLevel.values())
            .filter(item -> item != DistUserLevel.OWNER)
            .map(DistUserLevel::getCode)
            .collect(Collectors.toSet());
        for (Integer level : levels) {
            if (level == null || !validCodes.contains(level)) {
                throw new ServiceException("适用层级配置不合法");
            }
        }
    }

    private void validateApplicableRoleTypes(List<String> roleTypes) {
        if (roleTypes == null || roleTypes.isEmpty()) {
            return;
        }
        Set<String> validCodes = Arrays.stream(DistUserRoleType.values())
            .filter(item -> item != DistUserRoleType.OWNER)
            .map(DistUserRoleType::getCode)
            .collect(Collectors.toSet());
        for (String roleType : roleTypes) {
            if (StringUtils.isEmpty(roleType) || !validCodes.contains(roleType)) {
                throw new ServiceException("适用岗位配置不合法");
            }
        }
    }

    private void validateMenuIds(Long[] menuIds) {
        if (menuIds == null || menuIds.length == 0) {
            return;
        }
        Set<Long> allowedMenuIds = distPermissionRoleMapper.selectDistMenuNodes().stream()
            .map(DistPermissionMenuTreeNodeVO::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        for (Long menuId : menuIds) {
            if (menuId == null || !allowedMenuIds.contains(menuId)) {
                throw new ServiceException("菜单权限中包含非分销权限菜单，保存失败");
            }
        }
    }

    private void validateScopeUsers(Long[] scopeUserIds) {
        List<Long> userIds = Arrays.stream(scopeUserIds)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
        if (userIds.isEmpty()) {
            throw new ServiceException("自定义组织范围不能为空");
        }
        List<DistUser> users = distUserMapper.selectBatchIds(userIds);
        if (users.size() != userIds.size()) {
            throw new ServiceException("自定义组织范围中包含不存在的组织成员");
        }
        boolean hasOwner = users.stream().anyMatch(item -> item.getLevel() == DistUserLevel.OWNER);
        if (hasOwner) {
            throw new ServiceException("自定义组织范围不能包含车主层级");
        }
    }

    private DistPermissionRole loadRole(Long id) {
        DistPermissionRole role = distPermissionRoleMapper.selectById(id);
        if (role == null) {
            throw new ServiceException("权限角色不存在");
        }
        return role;
    }

    private List<Integer> parseIntegerList(String text) {
        if (StringUtils.isEmpty(text)) {
            return Collections.emptyList();
        }
        return Arrays.stream(text.split(","))
            .filter(StringUtils::isNotEmpty)
            .map(String::trim)
            .map(Integer::valueOf)
            .collect(Collectors.toList());
    }

    private List<String> parseStringList(String text) {
        if (StringUtils.isEmpty(text)) {
            return Collections.emptyList();
        }
        return Arrays.stream(text.split(","))
            .filter(StringUtils::isNotEmpty)
            .map(String::trim)
            .collect(Collectors.toList());
    }

    private List<DistPermissionRegionDTO> parseRegions(DistPermissionRole role) {
        if (role == null || StringUtils.isEmpty(role.getScopeRegionJson())) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readerForListOf(DistPermissionRegionDTO.class).readValue(role.getScopeRegionJson());
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    private String toRegionJson(List<DistPermissionRegionDTO> regions) {
        if (regions == null || regions.isEmpty()) {
            return null;
        }
        List<DistPermissionRegionDTO> normalized = regions.stream()
            .filter(Objects::nonNull)
            .map(item -> {
                DistPermissionRegionDTO dto = new DistPermissionRegionDTO();
                BeanUtils.copyProperties(item, dto);
                dto.setProvinceName(normalizeText(dto.getProvinceName()));
                dto.setCityName(normalizeText(dto.getCityName()));
                dto.setDistrictName(normalizeText(dto.getDistrictName()));
                return dto;
            })
            .filter(item -> StringUtils.isNotEmpty(item.getProvinceName())
                || StringUtils.isNotEmpty(item.getCityName())
                || StringUtils.isNotEmpty(item.getDistrictName()))
            .collect(Collectors.toList());
        if (normalized.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (JsonProcessingException e) {
            throw new ServiceException("序列化自定义区域失败");
        }
    }

    private String joinIntegerList(List<Integer> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.stream().filter(Objects::nonNull).map(String::valueOf).collect(Collectors.joining(","));
    }

    private String joinStringList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.stream().map(this::normalizeText).filter(StringUtils::isNotEmpty).collect(Collectors.joining(","));
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<Integer> normalizeApplicableLevels(List<Integer> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }
        return values.stream()
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
    }

    private List<String> normalizeApplicableRoleTypes(List<String> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }
        return values.stream()
            .map(this::normalizeText)
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .collect(Collectors.toList());
    }

    private Long[] normalizeLongArray(Long[] values) {
        if (values == null || values.length == 0) {
            return new Long[0];
        }
        List<Long> normalized = Arrays.stream(values)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
        return normalized.toArray(new Long[0]);
    }

    private List<DistPermissionRegionDTO> normalizeRegions(List<DistPermissionRegionDTO> regions) {
        if (regions == null || regions.isEmpty()) {
            return Collections.emptyList();
        }
        List<DistPermissionRegionDTO> normalized = new ArrayList<>();
        Set<String> uniqueKeys = new LinkedHashSet<>();
        for (DistPermissionRegionDTO item : regions) {
            if (item == null) {
                continue;
            }
            DistPermissionRegionDTO dto = new DistPermissionRegionDTO();
            dto.setProvinceName(normalizeText(item.getProvinceName()));
            dto.setCityName(normalizeText(item.getCityName()));
            dto.setDistrictName(normalizeText(item.getDistrictName()));
            if (StringUtils.isEmpty(dto.getProvinceName())
                && StringUtils.isEmpty(dto.getCityName())
                && StringUtils.isEmpty(dto.getDistrictName())) {
                continue;
            }
            String uniqueKey = String.join("|",
                StringUtils.nvl(dto.getProvinceName(), ""),
                StringUtils.nvl(dto.getCityName(), ""),
                StringUtils.nvl(dto.getDistrictName(), ""));
            if (uniqueKeys.add(uniqueKey)) {
                normalized.add(dto);
            }
        }
        return normalized;
    }
}
