package com.ruoyi.server.service;

import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 营销主管团队归属规则。
 *
 * <p>管理奖只能沿推广关系向上寻找最近一名已经签约并建立有效门店任职关系的营销主管。
 * 找到主管后立即停止继续向上，既保证“最近主管优先”，也落实同级主管的截流规则。</p>
 */
@Service
@RequiredArgsConstructor
public class MarketingManagerTeamRuleService {

    private static final int MAX_REFERRER_DEPTH = 256;

    private final IDistUserService distUserService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistStoreEmploymentService storeEmploymentService;

    /**
     * 从订单直接推广人开始向上查找最近的生效营销主管。
     *
     * <p>visited 和最大深度共同防御历史脏数据中的自引用、循环引用和异常深链，
     * 任何异常链都宁可不自动计奖，也不能把收益错误发给更上级人员。</p>
     */
    public Long resolveNearestEffectiveManager(Long promoterUserId) {
        Long currentUserId = promoterUserId;
        Set<Long> visited = new HashSet<>();
        for (int depth = 0; currentUserId != null && depth < MAX_REFERRER_DEPTH; depth++) {
            if (!visited.add(currentUserId)) {
                return null;
            }
            DistUser currentUser = distUserService.getById(currentUserId);
            if (currentUser == null) {
                return null;
            }
            DistUserRole currentRole = distUserRoleService.getById(currentUserId);
            if (isEffectiveManager(currentUser, currentRole)) {
                return currentUserId;
            }
            currentUserId = currentUser.getReferrerId();
        }
        return null;
    }

    /**
     * 营销主管有效性只取决于主管标记、审核生效状态、账号和门店任职。
     * contractSigned 是旧流程遗留字段，不得再作为计奖或团队权限门禁。
     */
    public boolean isEffectiveManager(DistUser user, DistUserRole role) {
        return user != null
            && user.getId() != null
            && user.getStoreId() != null
            && !Boolean.TRUE.equals(user.getStatus())
            && role != null
            && Boolean.TRUE.equals(role.getIsMarketingMgr())
            && "effective".equals(role.getMgrStatus())
            && storeEmploymentService.isEffectiveManager(user.getId(), user.getStoreId());
    }

    /**
     * 统计主管当前可计奖团队人数。普通成员持续向下穿透；遇到生效的同级主管时，
     * 主管本人计入一次，但不再遍历其下级。visited 与深度限制同时防御异常团队关系。
     */
    public int countRewardEligibleMembers(Long managerUserId,
                                          Map<Long, DistUser> teamUserMap,
                                          Map<Long, List<DistUser>> childrenMap,
                                          Map<Long, DistUserRole> roleMap) {
        if (managerUserId == null || teamUserMap == null || childrenMap == null || roleMap == null) {
            return 0;
        }
        ArrayDeque<TeamNode> queue = new ArrayDeque<>();
        for (DistUser directMember : childrenMap.getOrDefault(managerUserId, List.of())) {
            queue.add(new TeamNode(directMember, 1));
        }
        Set<Long> visited = new HashSet<>();
        int count = 0;
        while (!queue.isEmpty()) {
            TeamNode node = queue.poll();
            DistUser user = node.user();
            if (user == null || user.getId() == null || node.depth() > MAX_REFERRER_DEPTH
                || !visited.add(user.getId())) {
                continue;
            }
            count++;
            if (isEffectiveManager(user, roleMap.get(user.getId()))) {
                continue;
            }
            for (DistUser child : childrenMap.getOrDefault(user.getId(), List.of())) {
                queue.add(new TeamNode(child, node.depth() + 1));
            }
        }
        return count;
    }

    /** 从收益来源推广人向上回溯，定位该笔管理奖所属的主管直属分支。 */
    public Long resolveDirectBranchUserId(Long sourceUserId, Long managerUserId,
                                          Map<Long, DistUser> teamUserMap) {
        Long currentUserId = sourceUserId;
        Set<Long> visited = new HashSet<>();
        for (int depth = 0; currentUserId != null && depth < MAX_REFERRER_DEPTH; depth++) {
            if (!visited.add(currentUserId)) {
                return null;
            }
            DistUser currentUser = teamUserMap.get(currentUserId);
            if (currentUser == null) {
                return null;
            }
            if (managerUserId.equals(currentUser.getReferrerId())) {
                return currentUserId;
            }
            currentUserId = currentUser.getReferrerId();
        }
        return null;
    }

    private record TeamNode(DistUser user, int depth) {
    }
}
