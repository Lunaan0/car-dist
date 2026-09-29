package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistUserChangeLogQueryDTO;
import com.ruoyi.server.entity.dto.DistUserEmployeeUpdateDTO;
import com.ruoyi.server.entity.dto.DistUserManageQueryDTO;
import com.ruoyi.server.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.server.entity.dto.DistUserParentBindDTO;
import com.ruoyi.server.entity.dto.DistUserPasswordResetDTO;
import com.ruoyi.server.entity.dto.DistUserRegionUpdateDTO;
import com.ruoyi.server.entity.dto.DistUserStatusUpdateDTO;
import com.ruoyi.server.entity.dto.DistUserTreeChildrenQueryDTO;
import com.ruoyi.server.entity.dto.DistUserTreeSearchQueryDTO;
import com.ruoyi.server.entity.dto.OwnerUserManageQueryDTO;
import com.ruoyi.server.entity.dto.OwnerUserManageSaveDTO;
import com.ruoyi.server.entity.dto.OwnerUserStatusUpdateDTO;
import com.ruoyi.server.entity.vo.DistUserArchiveVO;
import com.ruoyi.server.entity.vo.DistUserChangeLogVO;
import com.ruoyi.server.entity.vo.DistUserDashboardVO;
import com.ruoyi.server.entity.vo.DistUserManageVO;
import com.ruoyi.server.entity.vo.DistUserOptionVO;
import com.ruoyi.server.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.server.entity.vo.DistUserTreeChildCountVO;
import com.ruoyi.server.entity.vo.DistUserTreeLoadVO;
import com.ruoyi.server.entity.vo.DistUserTreeSearchVO;
import com.ruoyi.server.entity.vo.OwnerUserManageVO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistUserChangeLogMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.server.service.DistAccessScopeService;
import com.ruoyi.server.service.IDistOrganizationTreeService;
import com.ruoyi.server.service.DistributorEligibilityService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.AppTokenService;
import com.ruoyi.server.service.AgentActivationService;
import com.ruoyi.server.utils.AppSecurityUtils;
import com.ruoyi.server.service.StoreReferralService;
import com.ruoyi.server.utils.EnumUtils;
import com.ruoyi.server.utils.DistUserDisplayUtils;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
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
    private static final int APP_PASSWORD_MIN_LENGTH = 6;
    private static final int APP_PASSWORD_MAX_LENGTH = 20;
    private static final int ORGANIZATION_TREE_LAZY_THRESHOLD = 500;
    private static final int ORGANIZATION_TREE_SEARCH_MAX = 50;

    private final IDistOrganizationTreeService distOrganizationTreeService;
    private final DistStoreMapper distStoreMapper;
    private final DistCompanyMapper distCompanyMapper;
    private final DistUserChangeLogMapper distUserChangeLogMapper;
    private final DistUserChangeLogService distUserChangeLogService;
    private final DistAccessScopeService distAccessScopeService;
    private final StoreReferralService storeReferralService;
    /** 车主停用后撤销 App 会话；使用字段注入保持既有服务测试构造器兼容。 */
    @Autowired
    private AppTokenService appTokenService;

    @Autowired
    private DistributorEligibilityService distributorEligibilityService;

    /** 后台新增区域代理账号时确保其与 App 创建代理账号使用同一唯一推广码生成入口。 */
    @Autowired
    private com.ruoyi.server.service.PromotionCodeService promotionCodeService;

    /** 代理主体、级别或区域变更后撤销旧合同对应的开通资格，避免旧合同跨区域继续生效。 */
    @Autowired
    private AgentActivationService agentActivationService;

    /** 代理区域上下级变化后的自动重绑；使用懒注入避免与区域服务形成启动期循环依赖。 */
    @Autowired
    @Lazy
    private com.ruoyi.server.service.RegionalAgentOrganizationService regionalAgentOrganizationService;

    /**
     * 将运行时权限范围和组织树节点筛选组合起来，确保管理列表不会越权看到其他组织成员。
     */
    @Override
    public IPage<DistUserManageVO> listManagePage(DistUserManageQueryDTO query) {
        Page<DistUserManageVO> page = new Page<>(
            PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100)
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

    /**
     * 所有看板统计都基于当前可见成员集合计算，保证与管理列表使用同一套可见范围。
     */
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

    /**
     * 把平铺的成员数据重新拼成树结构，供前端直接渲染当前组织层级。
     */
    @Override
    public List<DistUserTreeNodeVO> getOrganizationTree() {
        return distOrganizationTreeService.buildTree(listManagedUsers(true), distStoreMapper.selectList(null));
    }

    /**
     * 组织树入口按当前可见账号数量切换返回模式。旧的全量 tree 接口保持不变，
     * 管理页面通过本入口在大组织下只取根节点和直属省代，避免首屏加载全部账号。
     */
    @Override
    public DistUserTreeLoadVO getOrganizationTreeEntry() {
        List<Long> visibleIds = resolveVisibleUserIds(true);
        long totalCount = countManagedUsers(visibleIds);
        DistUserTreeLoadVO result = new DistUserTreeLoadVO();
        result.setThreshold(ORGANIZATION_TREE_LAZY_THRESHOLD);
        result.setTotalCount(totalCount);
        if (totalCount <= ORGANIZATION_TREE_LAZY_THRESHOLD) {
            result.setMode("FULL");
            result.setNodes(getOrganizationTree());
            return result;
        }

        result.setMode("LAZY");
        List<DistUser> roots = listTreeRoots(visibleIds);
        List<Long> rootIds = roots.stream().map(DistUser::getId).filter(Objects::nonNull).toList();
        // 大数据模式首屏只展示总部及其直属省代，避免把总部下的门店、业务员等全部带回前端。
        List<DistUser> firstLevel = listTreeChildren(rootIds, visibleIds).stream()
            .filter(user -> user.getLevel() == DistUserLevel.PROVINCE_AGENT)
            .toList();
        List<DistUser> loadedUsers = new ArrayList<>(roots);
        loadedUsers.addAll(firstLevel);
        List<DistStore> stores = loadStoresForUsers(loadedUsers);
        List<DistUserTreeNodeVO> nodes = distOrganizationTreeService.buildTree(loadedUsers, stores);
        Map<Long, Integer> counts = loadChildCounts(
            loadedUsers.stream().map(DistUser::getId).filter(Objects::nonNull).toList(), visibleIds);
        distOrganizationTreeService.applyLazyMetadata(nodes, counts);
        markEntryRootsLoaded(nodes, new HashSet<>(rootIds));
        result.setNodes(nodes);
        result.setExpandedNodeIds(rootIds);
        return result;
    }

    @Override
    public List<DistUserTreeNodeVO> getOrganizationTreeChildren(DistUserTreeChildrenQueryDTO query) {
        if (query == null) {
            throw new ServiceException("组织树节点参数不能为空");
        }
        if (Boolean.TRUE.equals(query.getPlaceholder())) {
            return loadPlaceholderChildren(query, resolveVisibleUserIds(true));
        }
        if (query.getParentId() == null) {
            throw new ServiceException("组织树上级节点不能为空");
        }
        distAccessScopeService.assertUserAccessible(query.getParentId(), true);
        List<Long> visibleIds = resolveVisibleUserIds(true);
        DistUser parent = getById(query.getParentId());
        if (parent == null || parent.getLevel() == DistUserLevel.OWNER) {
            throw new ServiceException("组织树上级节点不存在");
        }
        List<DistUser> directChildren = listTreeChildren(List.of(parent.getId()), visibleIds);
        if (directChildren.isEmpty()) {
            return Collections.emptyList();
        }
        List<DistUser> contextUsers = new ArrayList<>();
        contextUsers.addAll(loadUplineUsers(parent, visibleIds));
        contextUsers.addAll(directChildren);
        List<DistStore> stores = loadStoresForUsers(directChildren);
        List<DistUserTreeNodeVO> contextTree = distOrganizationTreeService.buildTree(contextUsers, stores);
        DistUserTreeNodeVO parentNode = findTreeNode(contextTree, parent.getId());
        if (parentNode == null) {
            return Collections.emptyList();
        }
        Map<Long, Integer> counts = loadChildCounts(
            parentNode.getChildren().stream().filter(node -> !Boolean.TRUE.equals(node.getPlaceholder()))
                .map(DistUserTreeNodeVO::getId).filter(Objects::nonNull).toList(), visibleIds);
        distOrganizationTreeService.applyLazyMetadata(parentNode.getChildren(), counts);
        return parentNode.getChildren();
    }

    @Override
    public DistUserTreeSearchVO searchOrganizationTree(DistUserTreeSearchQueryDTO query) {
        String keyword = normalizeText(query == null ? null : query.getKeyword());
        if (keyword == null || keyword.length() < 2) {
            throw new ServiceException("组织树搜索关键词至少需要两个字符");
        }
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
            ? ORGANIZATION_TREE_SEARCH_MAX : Math.min(query.getPageSize(), ORGANIZATION_TREE_SEARCH_MAX);
        List<Long> visibleIds = resolveVisibleUserIds(true);
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER)
            .and(condition -> condition.like(DistUser::getUsername, keyword)
                .or().like(DistUser::getRealName, keyword)
                .or().like(DistUser::getPhone, keyword)
                .or().like(DistUser::getProvinceName, keyword)
                .or().like(DistUser::getCityName, keyword)
                .or().like(DistUser::getDistrictName, keyword));
        if (visibleIds != null) {
            if (visibleIds.isEmpty()) {
                return searchResult(keyword, 0L, false, Collections.emptyList(), Collections.emptySet());
            }
            wrapper.in(DistUser::getId, visibleIds);
        }
        wrapper.orderByDesc(DistUser::getLevel).orderByAsc(DistUser::getId);
        Page<DistUser> page = new Page<>(pageNum, pageSize);
        IPage<DistUser> matchedPage = page(page, wrapper);
        List<DistUser> matches = matchedPage.getRecords();
        List<DistUser> contextUsers = loadSearchContext(matches, visibleIds);
        List<DistStore> stores = loadStoresForUsers(matches);
        List<DistUserTreeNodeVO> nodes = matches.isEmpty()
            ? Collections.emptyList() : distOrganizationTreeService.buildTree(contextUsers, stores);
        Set<Long> matchedIds = matches.stream().map(DistUser::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        return searchResult(keyword, matchedPage.getTotal(), matchedPage.getTotal() > pageNum * (long) pageSize,
            nodes, matchedIds);
    }

    private long countManagedUsers(List<Long> visibleIds) {
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER);
        if (visibleIds != null) {
            if (visibleIds.isEmpty()) {
                return 0L;
            }
            wrapper.in(DistUser::getId, visibleIds);
        }
        return count(wrapper);
    }

    private List<DistUser> listTreeRoots(List<Long> visibleIds) {
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER)
            .and(root -> {
                root.isNull(DistUser::getParentId);
                if (visibleIds != null && !visibleIds.isEmpty()) {
                    root.or().notIn(DistUser::getParentId, visibleIds);
                }
            })
            .orderByDesc(DistUser::getLevel).orderByAsc(DistUser::getId);
        applyVisibleIds(wrapper, visibleIds);
        return list(wrapper);
    }

    private List<DistUser> listTreeChildren(List<Long> parentIds, List<Long> visibleIds) {
        if (parentIds == null || parentIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>()
            .ne(DistUser::getLevel, DistUserLevel.OWNER)
            .in(DistUser::getParentId, parentIds)
            .orderByDesc(DistUser::getLevel).orderByAsc(DistUser::getId);
        applyVisibleIds(wrapper, visibleIds);
        return list(wrapper);
    }

    private void applyVisibleIds(LambdaQueryWrapper<DistUser> wrapper, List<Long> visibleIds) {
        if (visibleIds != null) {
            if (visibleIds.isEmpty()) {
                wrapper.eq(DistUser::getId, -1L);
            } else {
                wrapper.in(DistUser::getId, visibleIds);
            }
        }
    }

    private List<DistUser> loadUplineUsers(DistUser user, List<Long> visibleIds) {
        List<DistUser> result = new ArrayList<>();
        Set<Long> visible = visibleIds == null ? null : new HashSet<>(visibleIds);
        Set<Long> visited = new HashSet<>();
        DistUser current = user;
        int depth = 10;
        while (current != null && current.getId() != null && visited.add(current.getId()) && depth-- > 0) {
            if (visible == null || visible.contains(current.getId())) {
                result.add(current);
            }
            if (current.getParentId() == null) {
                break;
            }
            current = getById(current.getParentId());
        }
        return result;
    }

    private List<DistStore> loadStoresForUsers(Collection<DistUser> users) {
        List<Long> storeIds = users == null ? Collections.emptyList() : users.stream()
            .map(DistUser::getStoreId).filter(Objects::nonNull).distinct().toList();
        return storeIds.isEmpty() ? Collections.emptyList() : distStoreMapper.selectBatchIds(storeIds);
    }

    private Map<Long, Integer> loadChildCounts(List<Long> parentIds, List<Long> visibleIds) {
        if (parentIds == null || parentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return baseMapper.selectTreeChildCounts(parentIds, visibleIds).stream()
            .filter(item -> item.getParentId() != null)
            .collect(Collectors.toMap(DistUserTreeChildCountVO::getParentId,
                item -> item.getChildCount() == null ? 0 : item.getChildCount(), (left, right) -> left,
                LinkedHashMap::new));
    }

    private void markEntryRootsLoaded(List<DistUserTreeNodeVO> nodes, Set<Long> rootIds) {
        if (nodes == null) {
            return;
        }
        for (DistUserTreeNodeVO node : nodes) {
            if (node != null && rootIds.contains(node.getId())) {
                node.setChildrenLoaded(true);
            }
        }
    }

    private DistUserTreeNodeVO findTreeNode(Collection<DistUserTreeNodeVO> nodes, Long id) {
        if (nodes == null || id == null) {
            return null;
        }
        for (DistUserTreeNodeVO node : nodes) {
            if (node == null) {
                continue;
            }
            if (id.equals(node.getId())) {
                return node;
            }
            DistUserTreeNodeVO found = findTreeNode(node.getChildren(), id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private List<DistUserTreeNodeVO> loadPlaceholderChildren(DistUserTreeChildrenQueryDTO query,
                                                               List<Long> visibleIds) {
        if (!"city_agent".equals(query.getPlaceholderType())
            && !"district_agent".equals(query.getPlaceholderType())) {
            throw new ServiceException("组织树临时节点类型无效");
        }
        if (StringUtils.isEmpty(query.getProvinceName()) || StringUtils.isEmpty(query.getCityName())) {
            return Collections.emptyList();
        }
        if (visibleIds != null && visibleIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<DistUser> userWrapper = new LambdaQueryWrapper<DistUser>()
            .in(DistUser::getLevel, DistUserLevel.PROVINCE_AGENT, DistUserLevel.CITY_AGENT,
                DistUserLevel.DISTRICT_AGENT)
            .eq(DistUser::getProvinceName, query.getProvinceName());
        applyVisibleIds(userWrapper, visibleIds);
        List<DistUser> regionalUsers = list(userWrapper).stream()
            .filter(user -> user.getLevel() == DistUserLevel.PROVINCE_AGENT
                || (Objects.equals(normalizeText(user.getCityName()), normalizeText(query.getCityName()))
                    && (user.getLevel() == DistUserLevel.CITY_AGENT
                        || StringUtils.isEmpty(query.getDistrictName())
                        || Objects.equals(normalizeText(user.getDistrictName()), normalizeText(query.getDistrictName())))))
            .collect(Collectors.toCollection(ArrayList::new));
        LambdaQueryWrapper<DistStore> storeWrapper = new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getProvinceName, query.getProvinceName())
            .eq(DistStore::getCityName, query.getCityName());
        if (StringUtils.isNotEmpty(query.getDistrictName())) {
            storeWrapper.eq(DistStore::getDistrictName, query.getDistrictName());
        }
        List<DistStore> stores = distStoreMapper.selectList(storeWrapper);
        List<Long> storeIds = stores.stream().map(DistStore::getId).filter(Objects::nonNull).toList();
        if (!storeIds.isEmpty()) {
            LambdaQueryWrapper<DistUser> storeUserWrapper = new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getLevel, DistUserLevel.STORE).in(DistUser::getStoreId, storeIds);
            applyVisibleIds(storeUserWrapper, visibleIds);
            regionalUsers.addAll(list(storeUserWrapper));
        }
        regionalUsers = regionalUsers.stream().collect(Collectors.toMap(DistUser::getId, item -> item,
            (left, right) -> left, LinkedHashMap::new)).values().stream().toList();
        List<DistUserTreeNodeVO> tree = distOrganizationTreeService.buildTree(regionalUsers, stores);
        DistUserTreeNodeVO placeholder = tree.stream()
            .flatMap(node -> flattenTree(node).stream())
            .filter(node -> Boolean.TRUE.equals(node.getPlaceholder()))
            .filter(node -> Objects.equals(node.getPlaceholderType(), query.getPlaceholderType()))
            .filter(node -> Objects.equals(node.getProvinceName(), query.getProvinceName()))
            .filter(node -> Objects.equals(node.getCityName(), query.getCityName()))
            .filter(node -> Objects.equals(node.getDistrictName(), query.getDistrictName()))
            .findFirst().orElse(null);
        return placeholder == null ? Collections.emptyList() : placeholder.getChildren();
    }

    private List<DistUserTreeNodeVO> flattenTree(DistUserTreeNodeVO root) {
        List<DistUserTreeNodeVO> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        result.add(root);
        for (DistUserTreeNodeVO child : root.getChildren()) {
            result.addAll(flattenTree(child));
        }
        return result;
    }

    private List<DistUser> loadSearchContext(List<DistUser> matches, List<Long> visibleIds) {
        // 仅按匹配节点逐层批量补齐上级，避免搜索大组织时重新读取并组装整棵树。
        Map<Long, DistUser> context = new LinkedHashMap<>();
        if (matches != null) {
            matches.stream().filter(user -> user != null && user.getId() != null)
                .forEach(user -> context.put(user.getId(), user));
        }
        Set<Long> visible = visibleIds == null ? null : new HashSet<>(visibleIds);
        Set<Long> frontier = context.values().stream().map(DistUser::getParentId)
            .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        int depth = 10;
        while (!frontier.isEmpty() && depth-- > 0) {
            List<Long> ids = frontier.stream().filter(id -> !context.containsKey(id)).toList();
            if (ids.isEmpty()) {
                break;
            }
            List<DistUser> parents = baseMapper.selectBatchIds(ids);
            frontier = new LinkedHashSet<>();
            for (DistUser parent : parents) {
                if (parent == null || parent.getId() == null
                    || (visible != null && !visible.contains(parent.getId()))) {
                    continue;
                }
                if (context.putIfAbsent(parent.getId(), parent) == null && parent.getParentId() != null) {
                    frontier.add(parent.getParentId());
                }
            }
        }
        return new ArrayList<>(context.values());
    }

    private DistUserTreeSearchVO searchResult(String keyword, long total, boolean truncated,
                                              List<DistUserTreeNodeVO> nodes, Set<Long> matchedIds) {
        DistUserTreeSearchVO result = new DistUserTreeSearchVO();
        result.setKeyword(keyword);
        result.setTotal(total);
        result.setTruncated(truncated);
        result.setNodes(pruneSearchTree(nodes, matchedIds == null ? Collections.emptySet() : matchedIds));
        return result;
    }

    private List<DistUserTreeNodeVO> pruneSearchTree(List<DistUserTreeNodeVO> nodes, Set<Long> ids) {
        if (nodes == null) {
            return Collections.emptyList();
        }
        List<DistUserTreeNodeVO> result = new ArrayList<>();
        for (DistUserTreeNodeVO node : nodes) {
            List<DistUserTreeNodeVO> children = pruneSearchTree(node.getChildren(), ids);
            boolean keep = node.getId() != null && ids.contains(node.getId());
            if (keep || !children.isEmpty()) {
                node.setChildren(children);
                result.add(node);
            }
        }
        return result;
    }

    @Override
    public DistUserArchiveVO getArchive(Long id) {
        distAccessScopeService.assertUserAccessible(id, true);
        DistUserManageVO profile = baseMapper.selectManageDetail(id);
        if (profile == null) {
            throw new ServiceException("组织成员不存在");
        }
        DistUser current = getById(id);
        applyParentBindingStatus(profile, current);
        DistUserArchiveVO archive = new DistUserArchiveVO();
        archive.setProfile(profile);
        archive.setUpline(buildUpline(current));
        archive.setSubordinates(getSubordinates(id).stream().map(this::toOption).collect(Collectors.toList()));
        archive.setRecentLogs(distUserChangeLogMapper.selectRecentByUserId(id, 20));
        return archive;
    }

    @Override
    public DistUserManageVO getManageInfo(Long id) {
        distAccessScopeService.assertUserAccessible(id, true);
        DistUserManageVO user = baseMapper.selectManageDetail(id);
        if (user == null) {
            throw new ServiceException("组织成员不存在");
        }
        applyParentBindingStatus(user, getById(id));
        return user;
    }

    /** 将区域代理当前实际挂载来源转换为稳定状态码，避免前端根据角色字符串自行推断。 */
    private void applyParentBindingStatus(DistUserManageVO target, DistUser current) {
        if (target == null || current == null || !isRegionalAgentLevel(current.getLevel())) {
            return;
        }
        DistUser parent = current.getParentId() == null ? null : getById(current.getParentId());
        target.setParentAgentId(null);
        target.setParentAgentName(null);
        target.setManualReviewRequired(false);
        target.setFallback(false);
        target.setPendingRebind(false);
        if (parent == null) {
            target.setParentBindingStatus("pending_rebind");
            target.setParentBindingSource("none");
            target.setPendingRebind(true);
            return;
        }
        if (parent.getRoleType() == DistUserRoleType.ADMIN) {
            boolean provinceGroupParent = current.getRoleType() == DistUserRoleType.PROVINCE_AGENT;
            target.setParentBindingStatus(provinceGroupParent ? "regional_parent" : "group_fallback");
            target.setParentBindingSource("group_admin");
            target.setFallback(!provinceGroupParent);
            target.setPendingRebind(!provinceGroupParent);
            return;
        }
        if (parent.getRoleType() == DistUserRoleType.PROVINCE_AGENT
            || parent.getRoleType() == DistUserRoleType.CITY_AGENT) {
            target.setParentAgentId(parent.getId());
            target.setParentAgentName(parent.getRealName() == null ? parent.getUsername() : parent.getRealName());
            boolean districtToProvince = current.getRoleType() == DistUserRoleType.DISTRICT_AGENT
                && parent.getRoleType() == DistUserRoleType.PROVINCE_AGENT;
            target.setParentBindingStatus(districtToProvince ? "province_fallback" : "regional_parent");
            target.setParentBindingSource(parent.getRoleType() == DistUserRoleType.CITY_AGENT
                ? "city_agent" : "province_agent");
            target.setFallback(districtToProvince);
            target.setPendingRebind(districtToProvince);
            return;
        }
        target.setParentBindingStatus("manual_review_required");
        target.setParentBindingSource("invalid_parent");
        target.setManualReviewRequired(true);
    }

    @Override
    public List<DistUserOptionVO> getParentOptions(Integer level, Long excludeUserId) {
        DistUserLevel currentLevel = EnumUtils.getByCode(DistUserLevel.class, level);
        validateManagedLevel(currentLevel);
        if (DistUserLevel.ADMIN == currentLevel) {
            return Collections.emptyList();
        }
        List<DistUser> managedUsers = listManagedUsers(true);
        Set<Long> excludedIds = new HashSet<>();
        if (excludeUserId != null) {
            excludedIds.add(excludeUserId);
            excludedIds.addAll(loadDescendantIds(excludeUserId, managedUsers));
        }
        return managedUsers.stream()
            .filter(user -> isAllowedRegionalParent(currentLevel, user))
            .filter(user -> !Boolean.TRUE.equals(user.getStatus()))
            .filter(user -> !excludedIds.contains(user.getId()))
            .sorted(buildUserComparator())
            .map(this::toOption)
            .collect(Collectors.toList());
    }

    /**
     * 区域代理允许在上级尚未建立时先挂到更高一级或集团管理员，待真实区域上级创建后由
     * RegionalAgentOrganizationService 自动重绑。普通门店、业务员仍沿用严格的上一层规则。
     */
    private boolean isAllowedRegionalParent(DistUserLevel currentLevel, DistUser candidate) {
        if (candidate == null || candidate.getLevel() == null) {
            return false;
        }
        if (currentLevel == DistUserLevel.CITY_AGENT) {
            return candidate.getLevel() == DistUserLevel.PROVINCE_AGENT
                || candidate.getLevel() == DistUserLevel.ADMIN;
        }
        if (currentLevel == DistUserLevel.DISTRICT_AGENT) {
            return candidate.getLevel() == DistUserLevel.CITY_AGENT
                || candidate.getLevel() == DistUserLevel.PROVINCE_AGENT
                || candidate.getLevel() == DistUserLevel.ADMIN;
        }
        int expectedParentLevel = currentLevel.getCode() + 1;
        return Objects.equals(candidate.getLevel().getCode(), expectedParentLevel);
    }

    @Override
    public List<DistUserOptionVO> getStoreReferrerOptions() {
        LambdaQueryWrapper<DistUser> wrapper = new LambdaQueryWrapper<DistUser>()
            .in(DistUser::getRoleType,
                DistUserRoleType.OWNER, DistUserRoleType.SALESMAN, DistUserRoleType.STORE);
        List<Long> visibleIds = resolveVisibleUserIds(true);
        if (visibleIds != null) {
            if (visibleIds.isEmpty()) {
                return Collections.emptyList();
            }
            // 车主不属于后台组织树。非总部账号仍只能选择其组织数据范围内的账号，
            // 因而不会借助候选接口越权枚举全量客户；总部账号可按有效分销资格选择客户。
            wrapper.in(DistUser::getId, visibleIds);
        }
        return list(wrapper).stream()
            .filter(storeReferralService::isEligibleReferrer)
            .sorted(buildUserComparator())
            .map(this::toOption)
            .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addDistUser(DistUserManageSaveDTO dto) {
        distAccessScopeService.assertDirectChildCreation(dto.getParentId());
        storeReferralService.prepareStoreForNewAccount(dto);
        DistUser distUser = new DistUser();
        applySaveDto(distUser, dto, false);
        applyAppPassword(distUser, dto.getPassword());
        ensureAppPasswordPresent(distUser);
        if (!checkPhoneUnique(distUser)) {
            throw new ServiceException("新增账号失败，手机号已存在");
        }
        distUser.setCreateBy(SecurityUtils.getUsername());
        if (!save(distUser)) {
            throw new ServiceException("新增账号失败");
        }
        if (isRegionalAgent(distUser.getRoleType())) {
            promotionCodeService.assignAgentCodeIfMissing(distUser.getId());
        }
        refreshOrganizationRelations();
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        storeReferralService.initializeStoreReferral(distUser, dto.getStoreReferrerUserId());
        distUserChangeLogService.record(distUser.getId(), "CREATE", "新增账号", null, distUser,
            "新增组织账号：" + buildOptionLabel(distUser), dto.getRemark());
    }

    /**
     * 重新应用可编辑字段并校验组织关系；如果层级、上级或门店发生变化，还会记录调动时间。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editDistUser(DistUserManageSaveDTO dto) {
        DistUser existing = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(existing.getId(), false);
        DistUser before = copyUser(existing);
        // 档案编辑不要求重新绑定上级账号。对于按旧规则建立、当前已不符合新层级规则的关系，
        // 只要本次没有修改层级或上级，就允许继续编辑姓名、手机号等档案字段；主动调整组织关系时
        // 仍执行完整的层级、数据权限和防循环校验。
        applySaveDto(existing, dto, true, before);
        // 编辑组织档案允许与其他业务账号复用手机号，兼容同一手机号对应多个登录身份的场景。
        // 新增账号仍在 addDistUser 中执行手机号唯一校验；手机号格式由 DTO 和前端共同校验。
        if (isHierarchyChanged(before, existing)) {
            existing.setLastTransferTime(new Date());
        }
        existing.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(existing)) {
            throw new ServiceException("修改账号失败");
        }
        agentActivationService.invalidateForBindingChange(before, existing);
        refreshOrganizationRelations();
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        distUserChangeLogService.record(existing.getId(), "PROFILE_UPDATE", "编辑档案", before, existing,
            buildDiffSummary(before, existing), dto.getRemark());
    }

    /**
     * 独立重置 App 登录密码。普通档案编辑不处理密码，所有凭据变更都必须经过该入口的数据范围校验和日志记录。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetAppPassword(DistUserPasswordResetDTO dto) {
        DistUser distUser = getRequiredUser(dto.getId());
        distAccessScopeService.assertUserAccessible(distUser.getId(), false);
        if (!Objects.equals(dto.getPassword(), dto.getConfirmPassword())) {
            throw new ServiceException("两次输入的密码不一致");
        }
        String password = normalizeText(dto.getPassword());
        if (password == null) {
            throw new ServiceException("新密码不能为空");
        }
        validateAppPassword(password);
        distUser.setPassword(SecurityUtils.encryptPassword(password));
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("修改App登录密码失败");
        }
        // 密码和密码密文均不得写入变更日志，只记录发生过凭据重置及操作人。
        distUserChangeLogService.record(distUser.getId(), "PASSWORD_RESET", "重置App登录密码", null, null,
            "后台管理员已重置App登录密码", null);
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
        distUserChangeLogService.record(distUser.getId(), "EMPLOYEE_FLAG", "正式员工标记", before, distUser,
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
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        distUserChangeLogService.record(distUser.getId(), "PARENT_BIND", "绑定上下级", before, distUser,
            "上级绑定调整为" + resolveParentLabel(distUser.getParentId()), dto.getRemark());
    }

    /**
     * 调整单个成员的区域信息，并在需要时把同一套区域配置级联同步到下级成员。
     */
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
        agentActivationService.invalidateForBindingChange(before, distUser);
        distUserChangeLogService.record(distUser.getId(), "REGION_UPDATE", "调整区域", before, distUser,
            buildRegionSummary(before, distUser), dto.getRemark());

        if (Boolean.TRUE.equals(dto.getCascadeToChildren())) {
            // 级联同步时，直接取当前节点全部后代成员，统一覆盖区域字段。
            List<DistUser> children = list(
                new LambdaQueryWrapper<DistUser>()
                    .in(DistUser::getId, loadDescendantIds(dto.getId()))
                    .ne(DistUser::getId, dto.getId())
            );
            if (!children.isEmpty()) {
                Date now = new Date();
                for (DistUser child : children) {
                    applyRegion(child, dto.getProvinceName(), dto.getCityName(), dto.getDistrictName());
                    child.setUpdateBy(SecurityUtils.getUsername());
                    child.setUpdateTime(now);
                }
                updateBatchById(children);
                for (DistUser child : children) {
                    agentActivationService.invalidateForBindingChange(null, child);
                    distUserChangeLogService.record(child.getId(), "REGION_CASCADE", "级联区域同步", null, child,
                        "跟随上级同步区域为" + buildRegionText(child), dto.getRemark());
                }
            }
        }
        regionalAgentOrganizationService.refreshRegionalAgentParents();
    }

    private boolean isRegionalAgent(DistUserRoleType roleType) {
        return roleType == DistUserRoleType.DISTRICT_AGENT
            || roleType == DistUserRoleType.CITY_AGENT
            || roleType == DistUserRoleType.PROVINCE_AGENT;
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
        if (Boolean.TRUE.equals(before.getStatus()) && !Boolean.TRUE.equals(distUser.getStatus())
            && distUser.getRoleType() == DistUserRoleType.STORE && distUser.getStoreId() != null) {
            DistStore store = distStoreMapper.selectById(distUser.getStoreId());
            storeReferralService.initializeStoreReferral(
                distUser, store == null ? null : store.getReferrerUserId());
        }
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        distUserChangeLogService.record(distUser.getId(), "STATUS_UPDATE", "冻结启用账号", before, distUser,
            "账号状态切换为" + (Boolean.TRUE.equals(dto.getStatus()) ? "停用" : "启用") + "，在岗状态为" + dto.getJobStatus(), dto.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setInitialAppPassword(Long userId, String password) {
        DistUser user = getRequiredUser(userId);
        if (!Set.of(DistUserRoleType.DISTRICT_AGENT, DistUserRoleType.CITY_AGENT,
            DistUserRoleType.PROVINCE_AGENT).contains(user.getRoleType())) {
            throw new ServiceException("当前账号不是代理账号");
        }
        String normalized = normalizeText(password);
        if (normalized == null) throw new ServiceException("新密码不能为空");
        validateAppPassword(normalized);
        user.setPassword(SecurityUtils.encryptPassword(normalized));
        user.setUpdateBy("app-agent-password-setup");
        if (!updateById(user)) throw new ServiceException("设置App登录密码失败");
        // 门店在 App 内设置密码时记录其真实账号；短信验证入口没有登录态，记录被验证的代理账号。
        // 两种入口都不是后台 sys_user，不能调用只识别后台 LoginUser 的 SecurityUtils.getUsername()。
        Long appOperatorId = AppSecurityUtils.getDistUserId();
        DistUser appOperator = appOperatorId == null ? null : getRequiredUser(appOperatorId);
        String operatorName = appOperator == null ? "短信验证代理:" + user.getUsername() : appOperator.getUsername();
        distUserChangeLogService.record(user.getId(), "PASSWORD_INITIAL_SETUP", "代理首次设置App登录密码",
            null, null, appOperator == null ? "代理账号通过短信完成首次密码设置" : "原申请门店设置代理首次登录密码",
            null, operatorName, null);
    }

    @Override
    public IPage<OwnerUserManageVO> listOwnerManagePage(OwnerUserManageQueryDTO query) {
        Page<OwnerUserManageVO> page = new Page<>(PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100));
        return baseMapper.selectOwnerManagePage(page, normalizeText(query.getKeyword()), normalizeText(query.getPhone()),
            query.getStatus(), normalizeText(query.getProvinceName()), normalizeText(query.getCityName()),
            normalizeText(query.getDistrictName()));
    }

    @Override
    public OwnerUserManageVO getOwnerManageInfo(Long id) {
        if (id == null) throw new ServiceException("车主用户ID不能为空");
        OwnerUserManageVO result = baseMapper.selectOwnerManageDetail(id);
        if (result == null) throw new ServiceException("车主用户不存在");
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editOwnerUser(OwnerUserManageSaveDTO dto) {
        DistUser user = requireOwnerUser(dto.getId());
        DistUser before = copyUser(user);
        user.setUsername(normalizeText(dto.getUsername()));
        user.setRealName(normalizeText(dto.getRealName()));
        user.setIdCardNo(normalizeText(dto.getIdCardNo()));
        user.setEmail(normalizeText(dto.getEmail()));
        user.setPhone(normalizeText(dto.getPhone()));
        user.setAvatar(normalizeText(dto.getAvatar()));
        user.setProvinceName(normalizeText(dto.getProvinceName()));
        user.setCityName(normalizeText(dto.getCityName()));
        user.setDistrictName(normalizeText(dto.getDistrictName()));
        if (dto.getStatus() != null) user.setStatus(dto.getStatus());
        user.setRemark(normalizeText(dto.getRemark()));
        if (!checkPhoneUnique(user)) throw new ServiceException("修改车主资料失败，手机号已存在");
        user.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(user)) throw new ServiceException("修改车主资料失败");
        distUserChangeLogService.record(user.getId(), "OWNER_PROFILE_UPDATE", "编辑车主档案", before, user,
            "后台更新车主基础资料", dto.getRemark());
        if (Boolean.TRUE.equals(user.getStatus())) appTokenService.forceLogout(user.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnerUserStatus(OwnerUserStatusUpdateDTO dto) {
        DistUser user = requireOwnerUser(dto.getId());
        DistUser before = copyUser(user);
        user.setStatus(dto.getStatus());
        user.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(user)) throw new ServiceException("更新车主账号状态失败");
        distUserChangeLogService.record(user.getId(), "OWNER_STATUS_UPDATE", "车主账号状态", before, user,
            "账号状态切换为" + (Boolean.TRUE.equals(dto.getStatus()) ? "停用" : "启用"), dto.getRemark());
        if (Boolean.TRUE.equals(dto.getStatus())) appTokenService.forceLogout(user.getId());
    }

    private DistUser requireOwnerUser(Long id) {
        DistUser user = getById(id);
        if (user == null || user.getRoleType() != DistUserRoleType.OWNER
            || !Objects.equals(user.getLevel(), DistUserLevel.OWNER)) {
            throw new ServiceException("车主用户不存在");
        }
        return user;
    }

    /**
     * 删除前强制检查是否仍有下级成员，避免批量删除后留下断裂的组织树分支。
     */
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
            distUserChangeLogService.record(user.getId(), "DELETE", "删除账号", user, null, "删除组织账号：" + buildOptionLabel(user), null);
        }
        if (!removeByIds(idList)) {
            throw new ServiceException("删除账号失败");
        }
        refreshOrganizationRelations();
    }

    @Override
    public IPage<DistUserChangeLogVO> listChangeLogs(DistUserChangeLogQueryDTO query) {
        Page<DistUserChangeLogVO> page = new Page<>(
            PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100)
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
        // 与 tracePromotionUpline 对齐，使用 visited 集合检测 parentId 成环，
        // 避免脏数据导致链表被重复用户污染、深度预算被环消耗后真实上级被截断。
        Set<Long> visitedIds = new LinkedHashSet<>();
        Long currentId = userId;
        int maxDepth = 10;
        while (currentId != null && visitedIds.add(currentId) && maxDepth-- > 0) {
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
    public List<DistUser> tracePromotionUpline(Long userId) {
        List<DistUser> chain = new ArrayList<>();
        Set<Long> visitedIds = new LinkedHashSet<>();
        Long currentId = userId;
        // 推广链不应受组织树层级限制，使用访问集合终止历史脏数据造成的环路。
        while (currentId != null && visitedIds.add(currentId)) {
            DistUser user = getById(currentId);
            if (user == null) {
                break;
            }
            chain.add(user);
            currentId = user.getReferrerId();
        }
        return chain;
    }

    @Override
    public boolean countByPromotionCode(String code) {
        return count(new LambdaQueryWrapper<DistUser>().eq(DistUser::getPromotionCode, code)) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean bindPromoter(Long distUserId, String promotionCode) {
        DistUser currentUser = selectUserForUpdate(distUserId);
        if (currentUser == null) {
            throw new ServiceException("用户不存在");
        }
        if (currentUser.getReferrerId() != null) {
            DistUser alreadyBound = getById(currentUser.getReferrerId());
            // 同一推广人重复扫码属于幂等成功，调用方仍可补记渠道事件；换绑其他推广人必须拒绝。
            if (alreadyBound != null && promotionCode != null
                && promotionCode.equals(alreadyBound.getPromotionCode())) {
                return false;
            }
            throw new ServiceException("您已绑定推广人，无法重复绑定");
        }

        DistUser referrerUser = getByPromotionCode(promotionCode);
        if (referrerUser == null) {
            throw new ServiceException("推广码不存在");
        }
        if (Boolean.TRUE.equals(referrerUser.getStatus())) {
            throw new ServiceException("推荐人已停用");
        }
        if (distributorEligibilityService != null) {
            distributorEligibilityService.assertCanPromote(referrerUser);
        }
        assertNoPromotionCycle(currentUser.getId(), referrerUser);

        // 推荐人一经绑定不可变更。条件更新将“尚未绑定”的校验和写入合并，防止并发请求相互覆盖。
        int updated = this.baseMapper.update(null, new LambdaUpdateWrapper<DistUser>()
            .eq(DistUser::getId, currentUser.getId())
            .isNull(DistUser::getReferrerId)
            .set(DistUser::getReferrerId, referrerUser.getId()));
        if (updated != 1) {
            throw new ServiceException("您已绑定推广人，请勿重复操作");
        }
        return true;
    }

    @Override
    public DistUser getByPromotionCode(String promotionCode) {
        return getOne(new LambdaQueryWrapper<DistUser>().eq(DistUser::getPromotionCode, promotionCode));
    }

    private DistUser selectUserForUpdate(Long userId) {
        if (userId == null) {
            return null;
        }
        return getOne(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getId, userId)
            .last("FOR UPDATE"));
    }

    /**
     * 候选推广人的上级链中只要回到了当前用户，就会形成直接或多级循环。
     * 同时检测历史数据本身的环，避免在损坏的推荐关系上继续挂接新成员。
     */
    private void assertNoPromotionCycle(Long currentUserId, DistUser referrerUser) {
        Set<Long> visitedIds = new LinkedHashSet<>();
        DistUser cursor = referrerUser;
        while (cursor != null) {
            Long cursorId = cursor.getId();
            if (cursorId == null || !visitedIds.add(cursorId)) {
                throw new ServiceException("推荐关系数据异常，无法完成绑定");
            }
            if (Objects.equals(cursorId, currentUserId)) {
                throw new ServiceException("不能形成循环推荐");
            }
            Long parentId = cursor.getReferrerId();
            if (parentId == null) {
                return;
            }
            cursor = selectUserForUpdate(parentId);
            if (cursor == null) {
                throw new ServiceException("推荐关系数据异常，无法完成绑定");
            }
        }
    }

    private long countByLevel(List<DistUser> users, DistUserLevel level) {
        return users.stream()
            .filter(user -> user.getLevel() == level)
            .count();
    }

    /**
     * 组织管理类查询统一从这里取数：排除车主账号，并自动套用当前操作者的可见范围。
     */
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
        applySaveDto(distUser, dto, false, null);
    }

    /**
     * 将后台账号表单映射到实体。
     *
     * @param allowEmptyParent 是否允许编辑已有账号时暂不绑定上级；新增账号仍必须按组织规则绑定
     */
    private void applySaveDto(DistUser distUser, DistUserManageSaveDTO dto, boolean allowEmptyParent) {
        applySaveDto(distUser, dto, allowEmptyParent, null);
    }

    private void applySaveDto(DistUser distUser, DistUserManageSaveDTO dto, boolean allowEmptyParent,
                              DistUser original) {
        DistUserRoleType roleType = EnumUtils.getByCode(DistUserRoleType.class, dto.getRoleType());
        DistUserLevel level = EnumUtils.getByCode(DistUserLevel.class, dto.getLevel());
        validateManagedLevel(level);
        validateRoleLevel(roleType, level);
        validateJobStatus(dto.getJobStatus());

        // 先把 DTO 的基础字段全部映射回实体，后面再统一处理门店继承和组织校验。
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
        // 所有组织账号在每次保存时都必须明确提交代表主体，不能让历史兼容逻辑长期保留无主体账号。
        distUser.setCompanyId(dto.getCompanyId());
        distUser.setIsStoreEmployee(Boolean.TRUE.equals(dto.getIsStoreEmployee()));
        distUser.setStatus(Boolean.TRUE.equals(dto.getStatus()));
        distUser.setSysUserId(dto.getSysUserId());
        distUser.setProvinceName(normalizeText(dto.getProvinceName()));
        distUser.setCityName(normalizeText(dto.getCityName()));
        distUser.setDistrictName(normalizeText(dto.getDistrictName()));
        distUser.setJobStatus(normalizeText(dto.getJobStatus()));
        distUser.setRemark(normalizeText(dto.getRemark()));

        // 门店、区域和上级关系会互相影响，所以放到字段映射完成后再集中修正和校验。
        normalizeStoreBinding(distUser);
        normalizeCompanyBinding(distUser);
        validateUserForManagement(distUser, distUser.getId(), allowEmptyParent, original);
    }

    /**
     * 按组织层级修正门店和区域绑定，尤其处理业务员继承上级门店信息的常见场景。
     */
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
                    // 业务员没有显式指定门店时，默认继承上级门店账号的门店绑定。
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

    /**
     * 把组织管理专用校验集中在这里，保证新增、编辑、重绑上级三条链路遵循同一套规则。
     */
    private void validateUserForManagement(DistUser distUser, Long currentUserId) {
        validateUserForManagement(distUser, currentUserId, false);
    }

    private void validateUserForManagement(DistUser distUser, Long currentUserId, boolean allowEmptyParent) {
        validateUserForManagement(distUser, currentUserId, allowEmptyParent, null);
    }

    private void validateUserForManagement(DistUser distUser, Long currentUserId, boolean allowEmptyParent,
                                           DistUser original) {
        validateManagedLevel(distUser.getLevel());
        validateRoleLevel(distUser.getRoleType(), distUser.getLevel());
        boolean organizationBindingChanged = isOrganizationBindingChanged(original, distUser);
        if (isParentBindingChanged(original, distUser)) {
            validateParent(distUser, currentUserId, allowEmptyParent);
        }
        validateStore(distUser);
        // 仅编辑姓名、电话等档案字段时，不重新校验历史主体关系；新增或主动调整组织绑定时仍严格校验。
        if (organizationBindingChanged) {
            validateCompanyHierarchy(distUser, allowEmptyParent);
        }
    }

    /**
     * 新增、独立绑定上下级以及实际修改层级/上级时必须重新校验组织关系；普通档案编辑则兼容
     * 历史上已经存在的缺级挂载，避免旧数据导致姓名、手机号等无关字段永远无法保存。
     */
    private boolean isParentBindingChanged(DistUser original, DistUser current) {
        return original == null
            || original.getLevel() != current.getLevel()
            || !Objects.equals(original.getParentId(), current.getParentId());
    }

    private boolean isOrganizationBindingChanged(DistUser original, DistUser current) {
        return isParentBindingChanged(original, current)
            || !Objects.equals(original.getCompanyId(), current.getCompanyId())
            || !Objects.equals(original.getStoreId(), current.getStoreId());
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

    /**
     * 校验上级节点的层级、有效性和循环关系；新增账号要求上级存在，编辑档案允许暂不绑定上级。
     */
    private void validateParent(DistUser distUser, Long currentUserId) {
        validateParent(distUser, currentUserId, false);
    }

    private void validateParent(DistUser distUser, Long currentUserId, boolean allowEmptyParent) {
        if (distUser.getLevel() == DistUserLevel.ADMIN) {
            if (distUser.getParentId() != null) {
                throw new ServiceException("总部账号不能绑定上级");
            }
            return;
        }
        // 新增门店允许暂时没有区域代理，先作为未分配门店创建；编辑档案也允许暂不绑定上级。
        if (distUser.getParentId() == null) {
            if (distUser.getLevel() == DistUserLevel.STORE || allowEmptyParent) {
                return;
            }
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
        if (!isAllowedRegionalParent(distUser.getLevel(), parent)) {
            throw new ServiceException("上级层级不匹配，请选择有效的区域上级");
        }
        // 编辑已有成员时，还要防止把父节点改成自己的后代，导致整棵组织树成环。
        if (currentUserId != null && loadDescendantIds(currentUserId).contains(distUser.getParentId())) {
            throw new ServiceException("不能绑定到自己的下级，避免形成循环");
        }
    }

    /**
     * 校验门店和业务员节点的门店绑定必填规则，并保证业务员门店与所属门店账号一致。
     */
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

    /**
     */
    /**
     * 账号组织树和公司主体树必须表达同一条归属链。否则虽然账号类型和主体类型分别合法，
     * 仍可能出现“市代账号挂在甲省代下，却代表乙省下属公司”的越权签章问题。
     */
    private void validateCompanyHierarchy(DistUser distUser) {
        validateCompanyHierarchy(distUser, false);
    }

    private void validateCompanyHierarchy(DistUser distUser, boolean allowEmptyParent) {
        if (distUser.getCompanyId() == null) {
            return;
        }
        DistCompany company = distCompanyMapper.selectById(distUser.getCompanyId());
        if (company == null) {
            throw new ServiceException("绑定的分公司主体不存在");
        }
        if (distUser.getLevel() == DistUserLevel.ADMIN) {
            if (company.getParentId() != null) {
                throw new ServiceException("总部账号只能代表集团根主体");
            }
            return;
        }
        DistUser parent = distUser.getParentId() == null ? null : getById(distUser.getParentId());
        if (parent == null && (distUser.getLevel() == DistUserLevel.STORE || allowEmptyParent)) {
            // 无代理门店的公司主体由 StoreReferralService 挂到集团根主体，账号本身保持无上级状态。
            return;
        }
        if (parent == null || parent.getCompanyId() == null) {
            throw new ServiceException("请先为上级账号绑定其代表的公司主体");
        }
        if (distUser.getLevel() == DistUserLevel.SALESMAN) {
            if (!Objects.equals(company.getId(), parent.getCompanyId())) {
                throw new ServiceException("业务员必须与所属门店账号代表同一公司主体");
            }
            return;
        }
        if (isRegionalAgentLevel(distUser.getLevel())) {
            if (!isCompanyAncestor(parent.getCompanyId(), company.getId())) {
                throw new ServiceException("账号上下级与公司主体区域链不一致");
            }
            return;
        }
        if (!Objects.equals(company.getParentId(), parent.getCompanyId())) {
            throw new ServiceException("账号上下级与公司主体上下级不一致");
        }
    }

    private boolean isRegionalAgentLevel(DistUserLevel level) {
        return level == DistUserLevel.PROVINCE_AGENT || level == DistUserLevel.CITY_AGENT
            || level == DistUserLevel.DISTRICT_AGENT;
    }

    /** 上级主体可以是当前主体的直接父级或更高层祖先，支持区域代理缺级暂挂。 */
    private boolean isCompanyAncestor(Long ancestorId, Long companyId) {
        if (ancestorId == null || companyId == null) {
            return false;
        }
        Long currentId = companyId;
        int maxDepth = 10;
        while (currentId != null && maxDepth-- > 0) {
            if (Objects.equals(currentId, ancestorId)) {
                return true;
            }
            DistCompany current = distCompanyMapper.selectById(currentId);
            currentId = current == null ? null : current.getParentId();
        }
        return false;
    }

    @Override
    public void refreshOrganizationRelations() {
        List<DistUser> managedUsers = listManagedUsers(true);
        distOrganizationTreeService.rebuildRelations(managedUsers);
        refreshStoreBindings(managedUsers);
    }

    /**
     * 把组织树中的区代、市代、省代祖先关系反写回门店表，保证门店归属链路始终同步。
     */
    private void refreshStoreBindings(List<DistUser> users) {
        List<DistStore> stores = distStoreMapper.selectList(null);
        if (stores.isEmpty()) {
            return;
        }
        Map<Long, DistStore> storeMap = stores.stream().collect(Collectors.toMap(DistStore::getId, item -> item));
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
            // 门店账号的父链上天然挂着区代/市代/省代，顺着父链回溯即可把代理归属反写到门店表。
            store.setDistrictAgentId(findAncestorId(userMap, user.getParentId(), DistUserLevel.DISTRICT_AGENT));
            store.setCityAgentId(findAncestorId(userMap, user.getParentId(), DistUserLevel.CITY_AGENT));
            store.setProvinceAgentId(findAncestorId(userMap, user.getParentId(), DistUserLevel.PROVINCE_AGENT));
            store.setUpdateBy(SecurityUtils.getUsername());
            distStoreMapper.updateById(store);
        }
        for (DistStore store : stores) {
            // 门店如果已经没有任何组织账号绑定，也要把旧的绑定人清掉，避免门店归属脏数据残留。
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
        boolean treeNodeExists = exists(new LambdaQueryWrapper<DistUser>().eq(DistUser::getId, treeNodeId));
        return distOrganizationTreeService.listSubtreeIds(treeNodeId, treeNodeExists);
    }

    private Set<Long> loadDescendantIds(Long userId) {
        return distOrganizationTreeService.listDescendantIds(userId, listManagedUsers(true));
    }

    private Set<Long> loadDescendantIds(Long userId, Collection<DistUser> fallbackUsers) {
        return distOrganizationTreeService.listDescendantIds(userId, fallbackUsers);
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
        option.setRoleType(user.getRoleType() != null ? user.getRoleType().getCode() : null);
        option.setCompanyId(user.getCompanyId());
        option.setStatus(user.getStatus());
        option.setLabel(buildOptionLabel(user));
        return option;
    }

    private String buildOptionLabel(DistUser user) {
        return DistUserDisplayUtils.optionLabel(user);
    }

    /**
     * 将组织账号绑定到工商主体，并校验主体层级与账号层级一致。
     * 门店、业务员可以从 store_id 反查门店主体；省/市/区代必须在后台选择已维护的公司主体，
     * 防止合同签署时误用平台默认主体。历史账号暂不强制补录，直到下一次显式绑定或发起合同时再拦截。
     */
    private void normalizeCompanyBinding(DistUser distUser) {
        if (distUser.getLevel() == null || distUser.getLevel() == DistUserLevel.OWNER) {
            return;
        }
        if (distUser.getCompanyId() == null
            && (distUser.getLevel() == DistUserLevel.STORE || distUser.getLevel() == DistUserLevel.SALESMAN)
            && distUser.getStoreId() != null) {
            DistCompany storeCompany = distCompanyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, distUser.getStoreId())
                .last("LIMIT 1"));
            if (storeCompany != null) {
                distUser.setCompanyId(storeCompany.getId());
            }
        }
        if (distUser.getCompanyId() == null) {
            throw new ServiceException("请先维护并绑定该账号代表的分公司主体");
        }
        DistCompany company = distCompanyMapper.selectById(distUser.getCompanyId());
        if (company == null || !"0".equals(company.getStatus())) {
            throw new ServiceException("绑定的分公司主体不存在或已停用");
        }
        String expectedType = switch (distUser.getLevel()) {
            case ADMIN -> "group";
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            case STORE, SALESMAN -> "store";
            default -> null;
        };
        if (expectedType != null && !expectedType.equals(company.getCompanyType())) {
            throw new ServiceException("账号层级与代表主体类型不匹配");
        }
        if ("store".equals(expectedType) && !Objects.equals(company.getStoreId(), distUser.getStoreId())) {
            throw new ServiceException("门店或业务员账号必须绑定所属门店主体");
        }
    }

    private String resolveLevelText(Integer level) {
        return DistUserDisplayUtils.levelText(level);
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
        // 这里只记录管理侧最关心的核心字段，生成的摘要会直接写入组织变更日志。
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

    private void applyAppPassword(DistUser distUser, String rawPassword) {
        String normalizedPassword = normalizeText(rawPassword);
        if (normalizedPassword == null) {
            return;
        }
        validateAppPassword(normalizedPassword);
        distUser.setPassword(SecurityUtils.encryptPassword(normalizedPassword));
    }

    private void ensureAppPasswordPresent(DistUser distUser) {
        if (StringUtils.isEmpty(distUser.getPassword())) {
            throw new ServiceException("App登录密码不能为空");
        }
    }

    private void validateAppPassword(String rawPassword) {
        if (rawPassword.length() < APP_PASSWORD_MIN_LENGTH || rawPassword.length() > APP_PASSWORD_MAX_LENGTH) {
            throw new ServiceException("App登录密码长度必须在6到20位之间");
        }
    }

    private Comparator<DistUser> buildUserComparator() {
        return Comparator
            .comparing((DistUser user) -> StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername())
            .thenComparing(DistUser::getId);
    }

    private List<Long> resolveVisibleUserIds(boolean includeSelf) {
        return distAccessScopeService.resolveScopedUserIds(includeSelf);
    }

    /**
     * 将运行时权限范围与树节点筛选范围取交集，后续查询直接使用最终作用域即可。
     */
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

}
