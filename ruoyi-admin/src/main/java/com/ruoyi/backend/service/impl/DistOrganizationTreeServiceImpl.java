package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistOrganizationTree;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistOrganizationTreeMapper;
import com.ruoyi.backend.service.IDistOrganizationTreeService;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DistOrganizationTreeServiceImpl extends ServiceImpl<DistOrganizationTreeMapper, DistOrganizationTree>
    implements IDistOrganizationTreeService {

    @Override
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

    @Override
    public Set<Long> listDescendantIds(Long ancestorId, Collection<DistUser> fallbackUsers) {
        List<DistOrganizationTree> relations = list(new LambdaQueryWrapper<DistOrganizationTree>()
            .eq(DistOrganizationTree::getAncestorId, ancestorId)
            .gt(DistOrganizationTree::getDepth, 0));
        if (!relations.isEmpty()) {
            return relations.stream()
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

    private void collectChildren(Long userId, Map<Long, List<DistUser>> childrenMap, Set<Long> descendants) {
        List<DistUser> children = childrenMap.getOrDefault(userId, Collections.emptyList());
        for (DistUser child : children) {
            if (child.getId() != null && descendants.add(child.getId())) {
                collectChildren(child.getId(), childrenMap, descendants);
            }
        }
    }
}
