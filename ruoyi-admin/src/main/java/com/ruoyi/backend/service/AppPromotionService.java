package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistPromotionEvent;
import com.ruoyi.backend.entity.domain.DistPromotionLink;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.vo.AppPromotionOverviewVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistPromotionEventMapper;
import com.ruoyi.backend.mapper.DistPromotionLinkMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 推广码渠道统计实现。推荐关系仍由 dist_user.referrer_id 与既有推介记录维护，渠道入口只补充来源维度，
 * 因此同一客户即使多次扫码，也不会改变其已锁定的推广归属。
 */
@Service
@RequiredArgsConstructor
public class AppPromotionService {

    private static final List<String> DEFAULT_CHANNELS = Arrays.asList(
        "wechat_scan", "moments", "poster", "sea_share", "other"
    );

    private final DistPromotionLinkMapper promotionLinkMapper;
    private final DistPromotionEventMapper promotionEventMapper;
    private final DistReferralRecordMapper referralRecordMapper;
    private final DistUserMapper distUserMapper;
    private final DistOrderMapper distOrderMapper;
    private final IDistUserService distUserService;

    /**
     * 推广归属与渠道转化事件必须在同一事务内完成，避免用户已绑定但渠道事件缺失。
     * 渠道 token 存在时以服务端冻结的推广码为准，不能信任客户端同时提交的 promotionCode。
     */
    @Transactional(rollbackFor = Exception.class)
    public void bindPromoter(Long distUserId, String promotionCode, String linkToken) {
        if (distUserId == null) {
            throw new ServiceException("推广人不存在");
        }
        String resolvedPromotionCode = linkToken == null || linkToken.trim().isEmpty()
            ? promotionCode : resolvePromotionCode(linkToken);
        if (resolvedPromotionCode == null || resolvedPromotionCode.trim().isEmpty()) {
            throw new ServiceException("推广码不能为空");
        }
        distUserService.bindPromoter(distUserId, resolvedPromotionCode);
        // 只有推广关系落库成功后才记录转化，失败请求不会制造虚假渠道数据。
        recordBind(linkToken, distUserId);
    }
    @Transactional(rollbackFor = Exception.class)
    public AppPromotionOverviewVO getOverview(Long promoterId, Integer days) {
        DistUser promoter = distUserMapper.selectById(promoterId);
        if (promoter == null || promoter.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(promoter.getStatus())) {
            throw new ServiceException("当前登录用户不是可用的业务员");
        }
        if (promoter.getPromotionCode() == null || promoter.getPromotionCode().trim().isEmpty()) {
            throw new ServiceException("当前用户尚未生成推广码");
        }

        List<DistPromotionLink> links = ensureDefaultLinks(promoterId, promoter.getPromotionCode());
        LocalDateTime startTime = resolveStartTime(days);
        Map<Long, List<DistPromotionEvent>> eventsByLink = loadEvents(links, startTime);
        // 渠道归因一经绑定永久生效；统计周期只限制访问和订单发生时间，不能把早期绑定的客户排除在本期成交之外。
        Map<Long, Set<Long>> bindUsersByLink = buildBindUsers(loadEvents(links, null));
        // 留资绑定是推广归属关系，不随统计区间重置；同一客户跨渠道不会重复计数。
        Set<Long> allBoundUserIds = bindUsersByLink.values().stream()
            .flatMap(Set::stream).collect(Collectors.toSet());
        long boundCustomerCount = allBoundUserIds.size();
        List<DistReferralRecord> referralRecords = referralRecordMapper.selectList(
            new LambdaQueryWrapper<DistReferralRecord>().eq(DistReferralRecord::getReferrerId, promoterId)
        );

        long visits = 0L;
        Map<Long, Long> completedOrdersByCustomer = loadCompletedOrderCounts(
            promoterId, allBoundUserIds, startTime);
        long completedOrders = completedOrdersByCustomer.values().stream().mapToLong(Long::longValue).sum();
        long expectedCommissionCents = referralRecords.stream()
            .filter(record -> (record.getBindUserId() != null && allBoundUserIds.contains(record.getBindUserId()))
                || (record.getRefereeUserId() != null && allBoundUserIds.contains(record.getRefereeUserId())))
            .mapToLong(record -> safeLong(record.getTotalBonusCents())).sum();
        List<AppPromotionOverviewVO.ChannelStatVO> channelStats = new ArrayList<>();
        for (DistPromotionLink link : links) {
            List<DistPromotionEvent> linkEvents = eventsByLink.getOrDefault(link.getId(), Collections.emptyList());
            long visitCount = linkEvents.stream().filter(event -> "visit".equals(event.getEventType())).count();
            Set<Long> boundUserIds = bindUsersByLink.getOrDefault(link.getId(), Collections.emptySet());
            List<DistReferralRecord> channelRecords = referralRecords.stream()
                .filter(record -> (record.getBindUserId() != null && boundUserIds.contains(record.getBindUserId()))
                    || (record.getRefereeUserId() != null && boundUserIds.contains(record.getRefereeUserId())))
                .collect(Collectors.toList());
            long orderCount = boundUserIds.stream()
                .mapToLong(userId -> completedOrdersByCustomer.getOrDefault(userId, 0L))
                .sum();
            long commission = channelRecords.stream().mapToLong(record -> safeLong(record.getTotalBonusCents())).sum();

            visits += visitCount;
            channelStats.add(AppPromotionOverviewVO.ChannelStatVO.builder()
                .channel(link.getChannel()).visitCount(visitCount).completedOrderCount(orderCount)
                .expectedCommissionCents(commission).build());
        }

        return AppPromotionOverviewVO.builder()
            .promotionCode(promoter.getPromotionCode())
            .links(links.stream().map(link -> AppPromotionOverviewVO.PromotionLinkVO.builder()
                .id(link.getId()).channel(link.getChannel()).linkToken(link.getLinkToken())
                .promotionCode(link.getPromotionCode()).build()).collect(Collectors.toList()))
            .promotionVisits(visits).completedOrders(completedOrders)
            .boundCustomerCount(boundCustomerCount)
            .expectedCommissionCents(expectedCommissionCents).channels(channelStats).build();
    }

    public void recordVisit(String linkToken, Long visitorUserId) {
        if (visitorUserId == null) {
            throw new ServiceException("登录后才能记录推广访问");
        }
        DistPromotionLink link = getEnabledLink(linkToken);
        try {
            promotionEventMapper.insert(new DistPromotionEvent().setPromotionLinkId(link.getId())
                .setEventType("visit").setVisitorUserId(visitorUserId).setEventDate(LocalDate.now()));
        } catch (DuplicateKeyException ignored) {
            // 同一用户同一渠道当天重复打开属于正常幂等请求。
        }
    }

    public void recordBind(String linkToken, Long visitorUserId) {
        if (linkToken == null || linkToken.trim().isEmpty() || visitorUserId == null) {
            return;
        }
        DistPromotionLink link = getEnabledLink(linkToken);
        Long exists = promotionEventMapper.selectCount(new LambdaQueryWrapper<DistPromotionEvent>()
            .eq(DistPromotionEvent::getPromotionLinkId, link.getId())
            .eq(DistPromotionEvent::getEventType, "bind")
            .eq(DistPromotionEvent::getVisitorUserId, visitorUserId));
        if (exists == 0) {
            try {
                promotionEventMapper.insert(new DistPromotionEvent().setPromotionLinkId(link.getId())
                    .setEventType("bind").setVisitorUserId(visitorUserId).setEventDate(LocalDate.of(1970, 1, 1)));
            } catch (DuplicateKeyException ignored) {
                // 并发重试由唯一索引收敛为一条绑定事件，推广关系已完成时应按幂等成功处理。
            }
        }
    }

    public String resolvePromotionCode(String linkToken) {
        return getEnabledLink(linkToken).getPromotionCode();
    }

    private List<DistPromotionLink> ensureDefaultLinks(Long promoterId, String promotionCode) {
        List<DistPromotionLink> links = promotionLinkMapper.selectList(new LambdaQueryWrapper<DistPromotionLink>()
            .eq(DistPromotionLink::getPromoterId, promoterId).orderByAsc(DistPromotionLink::getId));
        Set<String> channels = links.stream().map(DistPromotionLink::getChannel).collect(Collectors.toSet());
        for (String channel : DEFAULT_CHANNELS) {
            if (!channels.contains(channel)) {
                DistPromotionLink link = new DistPromotionLink().setPromoterId(promoterId).setPromotionCode(promotionCode)
                    .setChannel(channel).setLinkToken(UUID.randomUUID().toString().replace("-", ""))
                    .setStatus(1);
                promotionLinkMapper.insert(link);
                links.add(link);
            }
        }
        return links;
    }

    private Map<Long, List<DistPromotionEvent>> loadEvents(List<DistPromotionLink> links, LocalDateTime startTime) {
        if (links.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> linkIds = links.stream().map(DistPromotionLink::getId).collect(Collectors.toList());
        LambdaQueryWrapper<DistPromotionEvent> query = new LambdaQueryWrapper<DistPromotionEvent>()
            .in(DistPromotionEvent::getPromotionLinkId, linkIds);
        if (startTime != null) {
            query.ge(DistPromotionEvent::getCreateTime, startTime);
        }
        return promotionEventMapper.selectList(query).stream()
            .collect(Collectors.groupingBy(DistPromotionEvent::getPromotionLinkId));
    }

    private Map<Long, Set<Long>> buildBindUsers(Map<Long, List<DistPromotionEvent>> eventsByLink) {
        Map<Long, Set<Long>> result = new HashMap<>();
        eventsByLink.forEach((linkId, events) -> result.put(linkId, events.stream()
            .filter(event -> "bind".equals(event.getEventType()) && event.getVisitorUserId() != null)
            .map(DistPromotionEvent::getVisitorUserId).collect(Collectors.toCollection(HashSet::new))));
        return result;
    }

    private DistPromotionLink getEnabledLink(String linkToken) {
        if (linkToken == null || linkToken.trim().isEmpty()) {
            throw new ServiceException("推广入口不能为空");
        }
        DistPromotionLink link = promotionLinkMapper.selectOne(new LambdaQueryWrapper<DistPromotionLink>()
            .eq(DistPromotionLink::getLinkToken, linkToken.trim()).eq(DistPromotionLink::getStatus, 1));
        if (link == null) {
            throw new ServiceException("推广入口不存在或已停用");
        }
        return link;
    }

    private LocalDateTime resolveStartTime(Integer days) {
        if (days == null || days <= 1) {
            return LocalDateTime.now().toLocalDate().atStartOfDay();
        }
        if (days == 7 || days == 30) {
            return LocalDateTime.now().toLocalDate().minusDays(days - 1L).atStartOfDay();
        }
        throw new ServiceException("统计周期只支持 1、7、30 天");
    }

    private Map<Long, Long> loadCompletedOrderCounts(Long promoterId, Set<Long> customerUserIds,
                                                     LocalDateTime startTime) {
        if (customerUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CarOrder> orders = distOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getCustomerUserId)
            .eq(CarOrder::getReferrerUserId, promoterId)
            .in(CarOrder::getCustomerUserId, customerUserIds)
            .isNotNull(CarOrder::getDeliveredTime)
            .ge(CarOrder::getDeliveredTime, startTime));
        return orders.stream()
            .map(CarOrder::getCustomerUserId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.groupingBy(userId -> userId, Collectors.counting()));
    }

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }
}
