package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistOwnerSalesmanAttribution;
import com.ruoyi.backend.entity.vo.AppReferralRelationshipVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.AccessoryOrderStatus;
import com.ruoyi.backend.enums.MaintenanceOrderStatus;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PayStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.enums.RescueOrderStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistOwnerSalesmanAttributionMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * App 推荐关系只读查询。关系只沿 referrer_id 展开，不能混入 parent_id 组织树或业务员归属表。
 */
@Service
@RequiredArgsConstructor
public class ReferralRelationshipService {

    private static final int MAX_DEPTH = 20;
    private static final int MAX_MEMBERS = 200;
    private static final int QUERY_LIMIT = MAX_MEMBERS + 1;

    private final IDistUserService distUserService;
    private final DistOwnerSalesmanAttributionMapper ownerSalesmanAttributionMapper;
    private final DistOrderMapper distOrderMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistChargingOrderMapper chargingOrderMapper;

    public AppReferralRelationshipVO getRelationship(Long rootUserId, Long focusUserId) {
        return getRelationship(rootUserId, focusUserId, null);
    }

    public AppReferralRelationshipVO getRelationship(Long rootUserId, Long focusUserId, String appRole) {
        // 车主从自身开始查看；业务员则从其直接推荐的车主开始查看。
        // 两种场景均只依据 referrer_id，还原推荐来源，不使用 parent_id 组织关系。
        DistUser root = requireRelationshipRoot(rootUserId);
        boolean ownerIdentity = com.ruoyi.backend.utils.DistUserIdentitySupport.hasOwnerIdentity(root);
        // 晋升后的同一账号同时具备车主与业务员身份：微信（owner）会话看车主推荐链，
        // 手机号密码（salesman）会话看门店客户范围。旧 token 没有 appRole 时优先保留车主视图。
        boolean salesmanSession = "salesman".equalsIgnoreCase(appRole);
        boolean ownerView = root.getRoleType() == DistUserRoleType.OWNER
            || (ownerIdentity && !salesmanSession);
        Set<Long> scopedOwnerIds = DistUserRoleType.SALESMAN.equals(root.getRoleType()) && !ownerView
            ? loadAttributedOwnerIds(root.getId()) : null;
        DistUser focus = focusUserId == null ? root : requireOwner(focusUserId);
        if (!root.getId().equals(focus.getId())) {
            boolean allowed = DistUserRoleType.SALESMAN.equals(root.getRoleType()) && !ownerView
                ? isWithinSalesmanReferralScope(focus, scopedOwnerIds)
                : isDescendant(root.getId(), focus);
            if (!allowed) throw new ServiceException("无权查看该推荐关系");
        }

        // 根页面的直接列表按当前业务员归属合并；进入某个车主后，必须按 referrer_id 展开其真实直接推荐，
        // 不能因为新下级尚未完成归属物化而把推荐链截断。
        ReferralMembers directResult = listDirectReferrals(focus.getId(), focusUserId == null ? scopedOwnerIds : null);
        List<DistUser> direct = directResult.members();
        if (focusUserId == null && DistUserRoleType.SALESMAN.equals(root.getRoleType()) && !ownerView) {
            // 根页面同时展示直接推荐和当前服务归属，避免已改派但仍产生业务分佣的车主被漏掉。
            directResult = mergeAttributedOwners(directResult, scopedOwnerIds);
            direct = directResult.members();
        }
        ReferralMembers extendedResult = collectExtended(direct);
        List<MemberDepth> extended = extendedResult.members().stream().map(MemberDepth::new).toList();
        Set<Long> memberIds = new LinkedHashSet<>();
        direct.forEach(user -> memberIds.add(user.getId()));
        extended.forEach(item -> memberIds.add(item.user().getId()));
        Map<Long, DistUser> users = loadUsersForDisplay(direct, extended);
        Map<Long, Integer> directCounts = countDirectReferrals(memberIds);
        // 订单金额属于业务员服务客户数据，车主查看推荐来源时不应获取其他车主的消费金额。
        boolean orderSummaryVisible = DistUserRoleType.SALESMAN.equals(root.getRoleType()) && !ownerView;
        Map<Long, OwnerOrderSummary> orderSummaries = orderSummaryVisible
            ? loadOwnerOrderSummaries(memberIds) : Map.of();
        return AppReferralRelationshipVO.builder()
            .rootUserId(root.getId())
            .focusUserId(focus.getId())
            .focusUserName(displayName(focus))
            .focusAvatar(focus.getAvatar())
            .orderSummaryVisible(orderSummaryVisible)
            .directCount(direct.size())
            .extendedCount(extended.size())
            .directTruncated(directResult.truncated())
            .truncated(extendedResult.truncated())
            .directMembers(direct.stream()
                .map(user -> toMember(user, users, directCounts, orderSummaries, "direct",
                    relationshipText(user, root, scopedOwnerIds)))
                .toList())
            .extendedMembers(extended.stream()
                .map(item -> toMember(item.user(), users, directCounts, orderSummaries, "extended", "延伸推荐"))
                .toList())
            .build();
    }

    private DistUser requireOwner(Long userId) {
        DistUser user = distUserService.getById(userId);
        if (!com.ruoyi.backend.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) {
            throw new ServiceException("车主用户不存在");
        }
        return user;
    }

    private DistUser requireRelationshipRoot(Long userId) {
        DistUser user = distUserService.getById(userId);
        if (user == null || (!com.ruoyi.backend.utils.DistUserIdentitySupport.hasOwnerIdentity(user)
            && !DistUserRoleType.SALESMAN.equals(user.getRoleType()))) {
            throw new ServiceException("当前用户不支持查看推荐关系");
        }
        return user;
    }

    private boolean isDescendant(Long rootUserId, DistUser candidate) {
        Set<Long> visited = new HashSet<>();
        Long currentId = candidate.getId();
        int remaining = MAX_DEPTH;
        while (currentId != null && visited.add(currentId) && remaining-- > 0) {
            DistUser current = currentId.equals(candidate.getId()) ? candidate : distUserService.getById(currentId);
            if (current == null) {
                return false;
            }
            if (rootUserId.equals(current.getReferrerId())) {
                return true;
            }
            currentId = current.getReferrerId();
        }
        return false;
    }

    /**
     * 业务员可查看当前归属车主及其真实推荐后代。下级归属可能尚未物化，
     * 因此权限必须沿 referrer_id 向上回溯到一个已归属车主，不能要求每一层都有归属记录。
     */
    private boolean isWithinSalesmanReferralScope(DistUser candidate, Set<Long> scopedOwnerIds) {
        if (scopedOwnerIds == null || scopedOwnerIds.isEmpty()) return false;
        Set<Long> visited = new HashSet<>();
        Long currentId = candidate.getId();
        int remaining = MAX_DEPTH;
        while (currentId != null && visited.add(currentId) && remaining-- > 0) {
            if (scopedOwnerIds.contains(currentId)) return true;
            DistUser current = currentId.equals(candidate.getId()) ? candidate : distUserService.getById(currentId);
            if (current == null) return false;
            currentId = current.getReferrerId();
        }
        return false;
    }

    private ReferralMembers listDirectReferrals(Long referrerUserId, Set<Long> scopedOwnerIds) {
        LambdaQueryWrapper<DistUser> query = new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getReferrerId, referrerUserId)
            .and(identity -> identity.eq(DistUser::getRoleType, DistUserRoleType.OWNER)
                .or().eq(DistUser::getOwnerWechatEnabled, true))
            .orderByDesc(DistUser::getCreateTime)
            .orderByDesc(DistUser::getId)
            .last("LIMIT " + QUERY_LIMIT);
        if (scopedOwnerIds != null) {
            if (scopedOwnerIds.isEmpty()) {
                return new ReferralMembers(List.of(), false);
            }
            query.in(DistUser::getId, scopedOwnerIds);
        }
        return limitMembers(distUserService.list(query));
    }

    private ReferralMembers mergeAttributedOwners(ReferralMembers referrals, Set<Long> scopedOwnerIds) {
        if (scopedOwnerIds == null || scopedOwnerIds.isEmpty()) {
            return referrals;
        }
        Set<Long> existingIds = referrals.members().stream().map(DistUser::getId)
            .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        List<DistUser> merged = new ArrayList<>(referrals.members());
        List<Long> missingIds = scopedOwnerIds.stream().filter(id -> !existingIds.contains(id)).toList();
        if (!missingIds.isEmpty()) {
            distUserService.listByIds(missingIds).stream()
                .filter(com.ruoyi.backend.utils.DistUserIdentitySupport::hasOwnerIdentity)
                .sorted(java.util.Comparator.comparing(DistUser::getCreateTime,
                    java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))
                    .thenComparing(DistUser::getId,
                        java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
                .forEach(merged::add);
        }
        return limitMembers(merged);
    }

    private String relationshipText(DistUser user, DistUser root, Set<Long> scopedOwnerIds) {
        if (DistUserRoleType.SALESMAN.equals(root.getRoleType())
            && scopedOwnerIds != null && scopedOwnerIds.contains(user.getId())
            && !root.getId().equals(user.getReferrerId())) {
            return "当前服务客户";
        }
        return "直接推荐";
    }

    private ReferralMembers collectExtended(List<DistUser> direct) {
        List<MemberDepth> result = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        direct.forEach(user -> visited.add(user.getId()));
        List<DistUser> frontier = direct;
        int depth = 2;
        boolean truncated = false;
        while (!frontier.isEmpty() && depth <= MAX_DEPTH && result.size() < MAX_MEMBERS) {
            Set<Long> referrerIds = frontier.stream().map(DistUser::getId).collect(java.util.stream.Collectors.toSet());
            List<DistUser> children = distUserService.list(new LambdaQueryWrapper<DistUser>()
                .in(DistUser::getReferrerId, referrerIds)
                .and(identity -> identity.eq(DistUser::getRoleType, DistUserRoleType.OWNER)
                    .or().eq(DistUser::getOwnerWechatEnabled, true))
                .orderByDesc(DistUser::getCreateTime)
                .orderByDesc(DistUser::getId)
                .last("LIMIT " + QUERY_LIMIT));
            List<DistUser> next = new ArrayList<>();
            for (DistUser child : children) {
                if (child.getId() != null && visited.add(child.getId())) {
                    result.add(new MemberDepth(child));
                    next.add(child);
                    if (result.size() >= MAX_MEMBERS) {
                        truncated = true;
                        break;
                    }
                }
            }
            frontier = next;
            depth++;
        }
        if (depth > MAX_DEPTH && !frontier.isEmpty()) {
            truncated = true;
        }
        return new ReferralMembers(result.stream().map(MemberDepth::user).toList(), truncated);
    }

    private ReferralMembers limitMembers(List<DistUser> members) {
        boolean truncated = members.size() > MAX_MEMBERS;
        return new ReferralMembers(truncated ? members.subList(0, MAX_MEMBERS) : members, truncated);
    }

    private Set<Long> loadAttributedOwnerIds(Long salesmanUserId) {
        return ownerSalesmanAttributionMapper.selectList(new LambdaQueryWrapper<DistOwnerSalesmanAttribution>()
                .select(DistOwnerSalesmanAttribution::getOwnerUserId)
                .eq(DistOwnerSalesmanAttribution::getSalesmanUserId, salesmanUserId))
            .stream().map(DistOwnerSalesmanAttribution::getOwnerUserId)
            .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
    }

    private Map<Long, DistUser> loadUsersForDisplay(List<DistUser> direct, List<MemberDepth> extended) {
        Map<Long, DistUser> users = new HashMap<>();
        direct.forEach(user -> users.put(user.getId(), user));
        extended.forEach(item -> users.put(item.user().getId(), item.user()));
        Set<Long> referrerIds = users.values().stream().map(DistUser::getReferrerId)
            .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        if (!referrerIds.isEmpty()) {
            distUserService.listByIds(referrerIds).forEach(user -> users.put(user.getId(), user));
        }
        return users;
    }

    private Map<Long, Integer> countDirectReferrals(Set<Long> memberIds) {
        Map<Long, Integer> counts = new HashMap<>();
        if (memberIds.isEmpty()) {
            return counts;
        }
        List<DistUser> children = distUserService.list(new LambdaQueryWrapper<DistUser>()
            .select(DistUser::getId, DistUser::getReferrerId)
            .in(DistUser::getReferrerId, memberIds)
            .and(identity -> identity.eq(DistUser::getRoleType, DistUserRoleType.OWNER)
                .or().eq(DistUser::getOwnerWechatEnabled, true)));
        children.forEach(child -> counts.merge(child.getReferrerId(), 1, Integer::sum));
        return counts;
    }

    /**
     * 按车主聚合各类有效订单。购车订单金额存储为分，其余订单金额存储为元，
     * 统一转换为分后再汇总，避免不同订单表的金额单位相加错误。
     */
    private Map<Long, OwnerOrderSummary> loadOwnerOrderSummaries(Set<Long> ownerUserIds) {
        if (ownerUserIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, OwnerOrderSummary> summaries = new HashMap<>();
        List<CarOrder> carOrders = distOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getCustomerUserId, CarOrder::getTotalAmount)
            .in(CarOrder::getCustomerUserId, ownerUserIds)
            .and(wrapper -> wrapper
                .and(full -> full.eq(CarOrder::getPaymentType, PaymentType.FULL)
                    .eq(CarOrder::getOrderStatus, CarOrderStatus.COMPLETED))
                .or(loan -> loan.eq(CarOrder::getPaymentType, PaymentType.LOAN)
                    .isNotNull(CarOrder::getDepositPaidTime))));
        for (CarOrder order : carOrders) {
            if (order.getCustomerUserId() == null) {
                continue;
            }
            OwnerOrderSummary summary = summaries.computeIfAbsent(order.getCustomerUserId(), ignored -> new OwnerOrderSummary());
            summary.addCents(order.getTotalAmount());
        }
        appendYuanOrders(summaries, accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
            .select(DistAccessoryOrder::getUserId, DistAccessoryOrder::getTotalAmount)
            .in(DistAccessoryOrder::getUserId, ownerUserIds)
            .and(wrapper -> wrapper.isNull(DistAccessoryOrder::getOrderStatus)
                .or().ne(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.CANCELED.getCode()))),
            DistAccessoryOrder::getUserId, DistAccessoryOrder::getTotalAmount);
        appendYuanOrders(summaries, maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .select(DistMaintenanceOrder::getUserId, DistMaintenanceOrder::getTotalAmount)
            .in(DistMaintenanceOrder::getUserId, ownerUserIds)
            .and(wrapper -> wrapper.isNull(DistMaintenanceOrder::getOrderStatus)
                .or().ne(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.CANCELLED.getCode()))),
            DistMaintenanceOrder::getUserId, DistMaintenanceOrder::getTotalAmount);
        appendYuanOrders(summaries, rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
            .select(DistRescueOrder::getUserId, DistRescueOrder::getTotalAmount)
            .in(DistRescueOrder::getUserId, ownerUserIds)
            .and(wrapper -> wrapper.isNull(DistRescueOrder::getOrderStatus)
                .or().ne(DistRescueOrder::getOrderStatus, RescueOrderStatus.CANCELLED.getCode()))),
            DistRescueOrder::getUserId, DistRescueOrder::getTotalAmount);
        appendYuanOrders(summaries, chargingOrderMapper.selectList(new LambdaQueryWrapper<DistChargingOrder>()
            .select(DistChargingOrder::getUserId, DistChargingOrder::getTotalAmount)
            .in(DistChargingOrder::getUserId, ownerUserIds)
            .eq(DistChargingOrder::getOrderStatus, OrderStatus.COMPLETED)
            .eq(DistChargingOrder::getPayStatus, PayStatus.PAID)),
            DistChargingOrder::getUserId, DistChargingOrder::getTotalAmount);
        return summaries;
    }

    private <T> void appendYuanOrders(Map<Long, OwnerOrderSummary> summaries, List<T> orders,
                                      java.util.function.Function<T, Long> userIdExtractor,
                                      java.util.function.Function<T, BigDecimal> amountExtractor) {
        for (T order : orders) {
            Long userId = userIdExtractor.apply(order);
            if (userId != null) {
                summaries.computeIfAbsent(userId, ignored -> new OwnerOrderSummary()).addYuan(amountExtractor.apply(order));
            }
        }
    }

    private AppReferralRelationshipVO.MemberVO toMember(DistUser user, Map<Long, DistUser> users,
                                                          Map<Long, Integer> directCounts,
                                                          Map<Long, OwnerOrderSummary> orderSummaries,
                                                          String relationshipType, String relationshipText) {
        DistUser referrer = users.get(user.getReferrerId());
        OwnerOrderSummary orderSummary = orderSummaries.get(user.getId());
        return AppReferralRelationshipVO.MemberVO.builder()
            .userId(user.getId())
            .displayName(displayName(user))
            .avatar(user.getAvatar())
            .referrerUserId(user.getReferrerId())
            .referrerName(displayName(referrer))
            .relationshipType(relationshipType)
            .relationshipText(relationshipText)
            .directReferralCount(directCounts.getOrDefault(user.getId(), 0))
            .orderTotalAmountCents(orderSummary == null ? null : orderSummary.totalAmountCents)
            .validOrderCount(orderSummary == null ? null : orderSummary.orderCount)
            .relationshipTime(user.getCreateTime())
            .build();
    }

    private String displayName(DistUser user) {
        if (user == null) {
            return "--";
        }
        if (user.getRealName() != null && !user.getRealName().isBlank()) {
            return user.getRealName().trim();
        }
        if (user.getUsername() != null && !user.getUsername().isBlank()) {
            return user.getUsername().trim();
        }
        // 推荐关系页展示推荐来源，姓名与用户名均缺失时才使用角色默认名称兜底。
        return "车主";
    }

    private record MemberDepth(DistUser user) {
    }

    private record ReferralMembers(List<DistUser> members, boolean truncated) {
    }

    private static class OwnerOrderSummary {
        private long totalAmountCents;
        private int orderCount;

        private void addCents(Long amountCents) {
            totalAmountCents += amountCents == null ? 0L : Math.max(amountCents, 0L);
            orderCount++;
        }

        private void addYuan(BigDecimal amountYuan) {
            long amountCents = amountYuan == null ? 0L : amountYuan.max(BigDecimal.ZERO)
                .movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
            totalAmountCents += amountCents;
            orderCount++;
        }
    }

}
