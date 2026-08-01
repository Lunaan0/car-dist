package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistOrganizationTree;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.backend.mapper.DistOrganizationTreeMapper;
import com.ruoyi.backend.utils.DistUserDisplayUtils;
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
public class DistOrganizationTreeService extends ServiceImpl<DistOrganizationTreeMapper, DistOrganizationTree> {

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
        List<DistUser> userList = users == null ? Collections.emptyList() : new ArrayList<>(users);
        Map<Long, Integer> childrenCountMap = new HashMap<>();
        for (DistUser user : userList) {
            if (user.getParentId() != null) {
                childrenCountMap.merge(user.getParentId(), 1, Integer::sum);
            }
        }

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
            node.setChildrenCount(childrenCountMap.getOrDefault(user.getId(), 0));
            node.setLabel(DistUserDisplayUtils.optionLabel(user));
            nodeMap.put(user.getId(), node);
        }

        List<DistUserTreeNodeVO> roots = new ArrayList<>();
        for (DistUser user : userList) {
            DistUserTreeNodeVO current = nodeMap.get(user.getId());
            if (current == null) {
                continue;
            }
            DistUserTreeNodeVO parent = nodeMap.get(user.getParentId());
            if (parent == null) {
                roots.add(current);
            } else {
                parent.getChildren().add(current);
            }
        }
        sortTreeNodes(roots);
        return roots;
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
