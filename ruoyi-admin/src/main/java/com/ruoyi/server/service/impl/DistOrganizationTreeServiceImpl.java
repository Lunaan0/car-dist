package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistOrganizationTreeService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistOrganizationTree;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistOrganizationTreeMapper;
import com.ruoyi.server.utils.DistUserDisplayUtils;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 分销组织闭包表维护实现。
 *
 * <p>每位成员会写入本人到自己的深度为零关系，以及每个上级到该成员的关系。
 * 构建过程检测循环引用并限制最大向上深度，避免异常组织数据造成无限遍历或权限范围失控。</p>
 */
@Service
public class DistOrganizationTreeServiceImpl extends ServiceImpl<DistOrganizationTreeMapper, DistOrganizationTree> implements IDistOrganizationTreeService {

    /**
     * 以全量重建方式保持闭包表与成员父子关系一致。删除旧关系后才批量写入新关系，
     * 因此调用方应在合适的事务或维护窗口内执行，避免并发查询读取到短暂空表。
     */
    public void rebuildRelations(Collection<DistUser> users) {
        List<DistUser> userList = users == null ? Collections.emptyList() : new ArrayList<>(users);
        Map<Long, DistUser> userMap = userList.stream()
            .filter(user -> user.getId() != null)
            .collect(Collectors.toMap(DistUser::getId, item -> item, (left, right) -> left, HashMap::new));

        remove(new LambdaQueryWrapper<>());
        List<DistOrganizationTree> relations = new ArrayList<>();
        for (DistUser user : userList) {
            if (user.getId() == null) {
                continue;
            }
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
            saveBatch(relations, 200);
        }
    }

    /**
     * 优先读取闭包表；当闭包表尚未建立时，退化为在调用方提供的成员集合中递归查找后代。
     * 闭包表存在记录即视为权威来源，即便结果为空也不再使用兜底集合，避免混合两套组织视图。
     */
    public Set<Long> listDescendantIds(Long ancestorId, Collection<DistUser> fallbackUsers) {
        List<DistOrganizationTree> relations = list(new LambdaQueryWrapper<DistOrganizationTree>()
            .eq(DistOrganizationTree::getAncestorId, ancestorId));
        if (!relations.isEmpty()) {
            return relations.stream()
                .filter(item -> item.getDepth() != null && item.getDepth() > 0)
                .map(DistOrganizationTree::getDescendantId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        if (fallbackUsers == null || fallbackUsers.isEmpty()) {
            return Collections.emptySet();
        }
        Map<Long, List<DistUser>> childrenMap = fallbackUsers.stream()
            .filter(user -> user.getParentId() != null)
            .collect(Collectors.groupingBy(DistUser::getParentId));
        Set<Long> descendants = new LinkedHashSet<>();
        collectChildren(ancestorId, childrenMap, descendants);
        return descendants;
    }

    /** 返回树节点本人及全部后代；闭包表尚未建立时由调用方提供的存在性结果兜底。 */
    public List<Long> listSubtreeIds(Long ancestorId, boolean ancestorExists) {
        List<DistOrganizationTree> relations = list(new LambdaQueryWrapper<DistOrganizationTree>()
            .eq(DistOrganizationTree::getAncestorId, ancestorId));
        if (relations.isEmpty()) {
            return ancestorExists ? List.of(ancestorId) : Collections.emptyList();
        }
        return relations.stream()
            .map(DistOrganizationTree::getDescendantId)
            .distinct()
            .collect(Collectors.toList());
    }

    /** 将当前权限范围内的平铺成员组装成前端组织树。 */
    public List<DistUserTreeNodeVO> buildTree(Collection<DistUser> users) {
        return buildTree(users, Collections.emptyList());
    }

    /**
     * 将成员组装成组织树，并根据代理及门店的结构化区域补齐只读的省、市、区代展示层。
     *
     * <p>占位节点只改变本次响应的 children 结构，不写入账号、主体或闭包表。真实权限关系始终以
     * parent_id 为准；后续补建真实代理并刷新组织后，占位节点会自然消失。</p>
     */
    public List<DistUserTreeNodeVO> buildTree(Collection<DistUser> users, Collection<DistStore> stores) {
        List<DistUser> userList = users == null ? Collections.emptyList() : new ArrayList<>(users);
        Map<Long, DistUser> userMap = userList.stream()
            .filter(user -> user.getId() != null)
            .collect(Collectors.toMap(DistUser::getId, item -> item, (left, right) -> left, LinkedHashMap::new));
        Map<Long, DistStore> storeMap = stores == null ? Collections.emptyMap() : stores.stream()
            .filter(store -> store.getId() != null)
            .collect(Collectors.toMap(DistStore::getId, item -> item, (left, right) -> left, LinkedHashMap::new));
        Map<Long, Integer> realChildrenCount = new HashMap<>();
        userList.stream().filter(user -> user.getParentId() != null)
            .forEach(user -> realChildrenCount.merge(user.getParentId(), 1, Integer::sum));

        Map<Long, DistUserTreeNodeVO> nodeMap = new HashMap<>();
        for (DistUser user : userList) {
            if (user.getId() == null) {
                continue;
            }
            DistUserTreeNodeVO node = new DistUserTreeNodeVO();
            node.setId(user.getId());
            node.setUsername(user.getUsername());
            node.setRealName(user.getRealName());
            node.setPhone(user.getPhone());
            node.setRoleType(user.getRoleType() == null ? null : user.getRoleType().getCode());
            node.setLevel(user.getLevel() == null ? null : user.getLevel().getCode());
            node.setStatus(user.getStatus());
            node.setJobStatus(user.getJobStatus());
            // 人数仍按真实 parent_id 的直属账号统计，临时展示节点不能计入组织人数。
            node.setChildrenCount(realChildrenCount.getOrDefault(user.getId(), 0));
            node.setHasChildren(node.getChildrenCount() > 0);
            node.setLeaf(node.getChildrenCount() == 0);
            node.setChildrenLoaded(true);
            node.setPlaceholder(false);
            node.setLabel(DistUserDisplayUtils.organizationTreeLabel(user));
            nodeMap.put(user.getId(), node);
        }

        // 根节点的 parent_id 合法为空，Collectors.toMap 不接受 null value，必须显式写入映射。
        Map<Long, Long> visualParents = new LinkedHashMap<>();
        userList.stream().filter(user -> user.getId() != null)
            .forEach(user -> visualParents.putIfAbsent(user.getId(), user.getParentId()));
        Map<String, PlaceholderSpec> placeholders = new LinkedHashMap<>();
        // 区代即使暂时真实挂在省代或集团下，视觉链也必须先经过同市市代占位；
        // 市代缺少省代时采用同一规则。这里只改响应树，不改变权限使用的真实 parent_id。
        userList.stream()
            .filter(this::isActiveRegionalAgent)
            .sorted(Comparator.comparing(DistUser::getId))
            .forEach(agent -> addMissingAgentLayers(agent, userMap, visualParents, placeholders));
        userList.stream()
            .filter(user -> user.getLevel() == DistUserLevel.STORE && user.getStoreId() != null)
            .sorted(Comparator.comparing(DistUser::getId))
            .forEach(storeUser -> addMissingRegionalLayers(storeUser, storeMap.get(storeUser.getStoreId()),
                userMap, visualParents, placeholders));
        placeholders.values().forEach(spec -> nodeMap.put(spec.id(), toPlaceholderNode(spec)));

        List<DistUserTreeNodeVO> roots = new ArrayList<>();
        for (Map.Entry<Long, DistUserTreeNodeVO> entry : nodeMap.entrySet()) {
            DistUserTreeNodeVO current = entry.getValue();
            if (current == null) {
                continue;
            }
            Long parentId = visualParents.get(entry.getKey());
            DistUserTreeNodeVO parent = nodeMap.get(parentId);
            if (parent == null) {
                roots.add(current);
            } else {
                parent.getChildren().add(current);
            }
        }
        placeholders.values().forEach(spec -> {
            DistUserTreeNodeVO node = nodeMap.get(spec.id());
            if (node != null) {
                node.setChildrenCount((int) node.getChildren().stream()
                    .filter(child -> !Boolean.TRUE.equals(child.getPlaceholder()))
                    .count());
                node.setHasChildren(!node.getChildren().isEmpty());
                node.setLeaf(node.getChildren().isEmpty());
                node.setChildrenLoaded(true);
            }
        });
        sortTreeNodes(roots);
        return roots;
    }

    private void addMissingAgentLayers(DistUser agent, Map<Long, DistUser> userMap,
                                       Map<Long, Long> visualParents,
                                       Map<String, PlaceholderSpec> placeholders) {
        if (agent.getLevel() == DistUserLevel.DISTRICT_AGENT
            && hasText(agent.getProvinceName()) && hasText(agent.getCityName())) {
            DistUser city = findUniqueRegionalAgent(agent, userMap.values(), DistUserLevel.CITY_AGENT);
            if (city != null) {
                visualParents.put(agent.getId(), city.getId());
                return;
            }
            Long actualParentId = visualParents.get(agent.getId());
            DistUser province = findUniqueRegionalAgent(agent, userMap.values(), DistUserLevel.PROVINCE_AGENT);
            Long cityVisualParentId = province == null ? null : province.getId();
            if (province == null) {
                PlaceholderSpec provincePlaceholder = placeholder(placeholders, "province", agent.getProvinceName(),
                    null, null, actualParentId);
                visualParents.put(provincePlaceholder.id(), actualParentId);
                cityVisualParentId = provincePlaceholder.id();
            }
            PlaceholderSpec cityPlaceholder = placeholder(placeholders, "city", agent.getProvinceName(),
                agent.getCityName(), null, cityVisualParentId);
            visualParents.put(cityPlaceholder.id(), cityVisualParentId);
            visualParents.put(agent.getId(), cityPlaceholder.id());
            return;
        }
        if (agent.getLevel() == DistUserLevel.CITY_AGENT && hasText(agent.getProvinceName())) {
            DistUser province = findUniqueRegionalAgent(agent, userMap.values(), DistUserLevel.PROVINCE_AGENT);
            if (province != null) {
                visualParents.put(agent.getId(), province.getId());
                return;
            }
            Long actualParentId = visualParents.get(agent.getId());
            PlaceholderSpec provincePlaceholder = placeholder(placeholders, "province", agent.getProvinceName(),
                null, null, actualParentId);
            visualParents.put(provincePlaceholder.id(), actualParentId);
            visualParents.put(agent.getId(), provincePlaceholder.id());
        }
    }

    private boolean isActiveRegionalAgent(DistUser user) {
        return user != null && !Boolean.TRUE.equals(user.getStatus()) && "active".equalsIgnoreCase(user.getJobStatus())
            && (user.getLevel() == DistUserLevel.PROVINCE_AGENT || user.getLevel() == DistUserLevel.CITY_AGENT
                || user.getLevel() == DistUserLevel.DISTRICT_AGENT);
    }

    private DistUser findUniqueRegionalAgent(DistUser child, Collection<DistUser> users, DistUserLevel level) {
        List<DistUser> matches = users.stream()
            .filter(this::isActiveRegionalAgent)
            .filter(user -> user.getLevel() == level)
            .filter(user -> normalize(child.getProvinceName()).equals(normalize(user.getProvinceName())))
            .filter(user -> level == DistUserLevel.PROVINCE_AGENT
                || normalize(child.getCityName()).equals(normalize(user.getCityName())))
            .toList();
        return matches.size() == 1 ? matches.get(0) : null;
    }

    /**
     * 为懒加载入口或直属子节点补充批量统计结果。children 为空不等于叶子节点，
     * 因为下级可能尚未加载；调用方应传入数据库统计出的直属人数。
     */
    public void applyLazyMetadata(Collection<DistUserTreeNodeVO> nodes, Map<Long, Integer> childCounts) {
        if (nodes == null) {
            return;
        }
        for (DistUserTreeNodeVO node : nodes) {
            if (node == null || Boolean.TRUE.equals(node.getPlaceholder())) {
                continue;
            }
            int count = childCounts == null ? 0 : childCounts.getOrDefault(node.getId(), 0);
            node.setChildrenCount(count);
            node.setHasChildren(count > 0 || (node.getChildren() != null && !node.getChildren().isEmpty()));
            node.setLeaf(!Boolean.TRUE.equals(node.getHasChildren()));
            node.setChildrenLoaded(false);
            applyLazyMetadata(node.getChildren(), childCounts);
        }
    }

    private void addMissingRegionalLayers(DistUser storeUser, DistStore store, Map<Long, DistUser> userMap,
                                          Map<Long, Long> visualParents,
                                          Map<String, PlaceholderSpec> placeholders) {
        if (store == null || !hasText(store.getProvinceName()) || !hasText(store.getCityName())
            || !hasText(store.getDistrictName())) {
            return;
        }
        Map<DistUserLevel, DistUser> regionalAncestors = findRegionalAncestors(storeUser, store, userMap);
        // 存量门店可能尚未执行组织刷新，parent_id 为空时不能继续把它作为根节点展示。
        // 树侧仅使用门店档案区域寻找唯一真实代理作为展示兜底；数据库正式关系仍由刷新服务落库。
        DistUser district = regionalAncestors.getOrDefault(DistUserLevel.DISTRICT_AGENT,
            findUniqueRegionalAgent(store, userMap.values(), DistUserLevel.DISTRICT_AGENT));
        DistUser city = regionalAncestors.getOrDefault(DistUserLevel.CITY_AGENT,
            findUniqueRegionalAgent(store, userMap.values(), DistUserLevel.CITY_AGENT));
        DistUser province = regionalAncestors.getOrDefault(DistUserLevel.PROVINCE_AGENT,
            findUniqueRegionalAgent(store, userMap.values(), DistUserLevel.PROVINCE_AGENT));

        if (district != null) {
            visualParents.put(storeUser.getId(), district.getId());
            if (city == null) {
                Long originalParentId = province == null ? visualParents.get(district.getId()) : province.getId();
                PlaceholderSpec cityPlaceholder = placeholder(placeholders, "city", store, originalParentId);
                visualParents.put(cityPlaceholder.id(), originalParentId);
                visualParents.put(district.getId(), cityPlaceholder.id());
            } else {
                visualParents.put(district.getId(), city.getId());
            }
            return;
        }
        if (city != null) {
            if (province != null) {
                visualParents.put(city.getId(), province.getId());
            }
            PlaceholderSpec districtPlaceholder = placeholder(placeholders, "district", store, city.getId());
            visualParents.put(districtPlaceholder.id(), city.getId());
            visualParents.put(storeUser.getId(), districtPlaceholder.id());
            return;
        }
        if (province != null) {
            PlaceholderSpec cityPlaceholder = placeholder(placeholders, "city", store, province.getId());
            visualParents.put(cityPlaceholder.id(), province.getId());
            PlaceholderSpec districtPlaceholder = placeholder(placeholders, "district", store, cityPlaceholder.id());
            visualParents.put(districtPlaceholder.id(), cityPlaceholder.id());
            visualParents.put(storeUser.getId(), districtPlaceholder.id());
            return;
        }
        Long actualParentId = visualParents.get(storeUser.getId());
        PlaceholderSpec provincePlaceholder = placeholder(placeholders, "province", store.getProvinceName(),
            null, null, actualParentId);
        PlaceholderSpec cityPlaceholder = placeholder(placeholders, "city", store.getProvinceName(),
            store.getCityName(), null, provincePlaceholder.id());
        PlaceholderSpec districtPlaceholder = placeholder(placeholders, "district", store,
            cityPlaceholder.id());
        visualParents.put(provincePlaceholder.id(), actualParentId);
        visualParents.put(cityPlaceholder.id(), provincePlaceholder.id());
        visualParents.put(districtPlaceholder.id(), cityPlaceholder.id());
        visualParents.put(storeUser.getId(), districtPlaceholder.id());
    }

    private DistUser findUniqueRegionalAgent(DistStore store, Collection<DistUser> users, DistUserLevel level) {
        List<DistUser> matches = users.stream()
            .filter(user -> user.getLevel() == level)
            .filter(user -> !Boolean.TRUE.equals(user.getStatus()))
            .filter(user -> "active".equalsIgnoreCase(user.getJobStatus()))
            .filter(user -> sameRegion(store, user, level))
            .toList();
        // 重复代理属于待治理数据，树接口不能随机选择；刷新接口会给出明确业务异常。
        return matches.size() == 1 ? matches.get(0) : null;
    }

    private boolean sameRegion(DistStore store, DistUser user, DistUserLevel level) {
        if (!normalize(store.getProvinceName()).equals(normalize(user.getProvinceName()))) {
            return false;
        }
        if (level == DistUserLevel.PROVINCE_AGENT) {
            return true;
        }
        if (!normalize(store.getCityName()).equals(normalize(user.getCityName()))) {
            return false;
        }
        return level == DistUserLevel.CITY_AGENT
            || normalize(store.getDistrictName()).equals(normalize(user.getDistrictName()));
    }

    private Map<DistUserLevel, DistUser> findRegionalAncestors(DistUser storeUser, DistStore store,
                                                                Map<Long, DistUser> userMap) {
        Map<DistUserLevel, DistUser> result = new HashMap<>();
        Long currentId = storeUser.getParentId();
        int maxDepth = 10;
        while (currentId != null && maxDepth-- > 0) {
            DistUser current = userMap.get(currentId);
            if (current == null) {
                break;
            }
            if ((current.getLevel() == DistUserLevel.DISTRICT_AGENT
                || current.getLevel() == DistUserLevel.CITY_AGENT
                || current.getLevel() == DistUserLevel.PROVINCE_AGENT)
                && !Boolean.TRUE.equals(current.getStatus())
                && "active".equalsIgnoreCase(current.getJobStatus())
                && sameRegion(store, current, current.getLevel())) {
                result.putIfAbsent(current.getLevel(), current);
            }
            currentId = current.getParentId();
        }
        return result;
    }

    private PlaceholderSpec placeholder(Map<String, PlaceholderSpec> placeholders, String type,
                                        DistStore store, Long parentId) {
        return placeholder(placeholders, type, store.getProvinceName(), store.getCityName(),
            "district".equals(type) ? store.getDistrictName() : null, parentId);
    }

    private PlaceholderSpec placeholder(Map<String, PlaceholderSpec> placeholders, String type,
                                        String provinceName, String cityName, String districtName,
                                        Long parentId) {
        String key = type + "|" + normalize(provinceName) + "|" + normalize(cityName)
            + ("district".equals(type) ? "|" + normalize(districtName) : "");
        return placeholders.computeIfAbsent(key, ignored -> new PlaceholderSpec(
            stableNegativeId(key), type, provinceName, cityName, districtName, parentId));
    }

    private DistUserTreeNodeVO toPlaceholderNode(PlaceholderSpec spec) {
        DistUserTreeNodeVO node = new DistUserTreeNodeVO();
        node.setId(spec.id());
        node.setPlaceholder(true);
        node.setPlaceholderType(switch (spec.type()) {
            case "province" -> DistUserRoleType.PROVINCE_AGENT.getCode();
            case "city" -> DistUserRoleType.CITY_AGENT.getCode();
            default -> DistUserRoleType.DISTRICT_AGENT.getCode();
        });
        node.setRoleType(node.getPlaceholderType());
        node.setLevel(switch (spec.type()) {
            case "province" -> DistUserLevel.PROVINCE_AGENT.getCode();
            case "city" -> DistUserLevel.CITY_AGENT.getCode();
            default -> DistUserLevel.DISTRICT_AGENT.getCode();
        });
        node.setProvinceName(spec.provinceName());
        node.setCityName(spec.cityName());
        node.setDistrictName(spec.districtName());
        node.setState("account_missing");
        node.setLabel(switch (spec.type()) {
            case "province" -> spec.provinceName() + " / 待配置省代";
            case "city" -> spec.cityName() + " / 待配置市代";
            default -> spec.districtName() + " / 待配置区代";
        });
        node.setChildrenCount(0);
        node.setHasChildren(false);
        node.setLeaf(true);
        node.setChildrenLoaded(true);
        return node;
    }

    private long stableNegativeId(String key) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < key.length(); i++) {
            hash ^= key.charAt(i);
            hash *= 0x100000001b3L;
        }
        if (hash == Long.MIN_VALUE) {
            return Long.MIN_VALUE + 1;
        }
        long positive = Math.abs(hash);
        return positive == 0 ? -1L : -positive;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private record PlaceholderSpec(Long id, String type, String provinceName, String cityName,
                                   String districtName, Long parentId) {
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
        if (currentId != null) {
            throw new ServiceException("组织链路超过最大深度10级，请检查上级绑定关系");
        }
        return new ArrayList<>(stack);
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

    private void collectChildren(Long userId, Map<Long, List<DistUser>> childrenMap, Set<Long> descendants) {
        List<DistUser> children = childrenMap.getOrDefault(userId, Collections.emptyList());
        for (DistUser child : children) {
            if (child.getId() != null && descendants.add(child.getId())) {
                collectChildren(child.getId(), childrenMap, descendants);
            }
        }
    }
}
