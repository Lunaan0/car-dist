package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistPromotionEvent;
import com.ruoyi.backend.entity.domain.DistPromotionLink;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.vo.AppPromotionOverviewVO;
import com.ruoyi.backend.config.PromotionProperties;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistPromotionEventMapper;
import com.ruoyi.backend.mapper.DistPromotionLinkMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 推广码渠道统计实现。推荐关系仍由 dist_user.referrer_id 与既有推介记录维护，渠道入口只补充来源维度，
 * 因此同一客户即使多次扫码，也不会改变其已锁定的推广归属。
 */
@Service
public class AppPromotionService {

    private static final List<String> DEFAULT_CHANNELS = Arrays.asList(
        "wechat_scan", "moments", "poster", "sea_share", "other"
    );

    /** 推广绑定全局互斥锁，串行化“读推荐链 + 写归属”，避免并发互绑形成环。 */
    private static final String PROMOTION_BIND_LOCK_KEY = "promotion:bind:lock";
    private static final long PROMOTION_BIND_LOCK_TIMEOUT_SECONDS = 10L;

    private final DistPromotionLinkMapper promotionLinkMapper;
    private final DistPromotionEventMapper promotionEventMapper;
    private final DistReferralRecordMapper referralRecordMapper;
    private final DistUserMapper distUserMapper;
    private final DistOrderMapper distOrderMapper;
    private final IDistUserService distUserService;
    private final RedisCache redisCache;
    private final OwnerSalesmanAttributionService ownerSalesmanAttributionService;
    private final PromotionProperties promotionProperties;

    @Autowired
    private DistributorEligibilityService distributorEligibilityService;

    @Autowired
    public AppPromotionService(DistPromotionLinkMapper promotionLinkMapper,
                               DistPromotionEventMapper promotionEventMapper,
                               DistReferralRecordMapper referralRecordMapper,
                               DistUserMapper distUserMapper,
                               DistOrderMapper distOrderMapper,
                               IDistUserService distUserService,
                               RedisCache redisCache,
                               OwnerSalesmanAttributionService ownerSalesmanAttributionService,
                               PromotionProperties promotionProperties) {
        this.promotionLinkMapper = promotionLinkMapper;
        this.promotionEventMapper = promotionEventMapper;
        this.referralRecordMapper = referralRecordMapper;
        this.distUserMapper = distUserMapper;
        this.distOrderMapper = distOrderMapper;
        this.distUserService = distUserService;
        this.redisCache = redisCache;
        this.ownerSalesmanAttributionService = ownerSalesmanAttributionService;
        this.promotionProperties = promotionProperties;
    }

    /** 兼容旧调用方；未升级的扩展模块不会写归属，但不影响其原有推广绑定。 */
    public AppPromotionService(DistPromotionLinkMapper promotionLinkMapper,
                               DistPromotionEventMapper promotionEventMapper,
                               DistReferralRecordMapper referralRecordMapper,
                               DistUserMapper distUserMapper,
                               DistOrderMapper distOrderMapper,
                               IDistUserService distUserService,
                               RedisCache redisCache,
                               OwnerSalesmanAttributionService ownerSalesmanAttributionService) {
        this(promotionLinkMapper, promotionEventMapper, referralRecordMapper, distUserMapper,
            distOrderMapper, distUserService, redisCache, ownerSalesmanAttributionService,
            new PromotionProperties());
    }

    public AppPromotionService(DistPromotionLinkMapper promotionLinkMapper,
                               DistPromotionEventMapper promotionEventMapper,
                               DistReferralRecordMapper referralRecordMapper,
                               DistUserMapper distUserMapper,
                               DistOrderMapper distOrderMapper,
                               IDistUserService distUserService,
                               RedisCache redisCache) {
        this(promotionLinkMapper, promotionEventMapper, referralRecordMapper, distUserMapper,
            distOrderMapper, distUserService, redisCache, null, new PromotionProperties());
    }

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
        String lockValue = UUID.randomUUID().toString();
        boolean locked = redisCache.setCacheObjectIfAbsent(
            PROMOTION_BIND_LOCK_KEY, lockValue, PROMOTION_BIND_LOCK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!locked) {
            throw new ServiceException("推广绑定操作繁忙，请稍后重试");
        }
        try {
            // 同一推广人重复扫码按幂等成功处理；绑定不同推广人仍会被拒绝。
            distUserService.bindPromoter(distUserId, resolvedPromotionCode);
            DistUser boundOwner = distUserService.getById(distUserId);
            if (ownerSalesmanAttributionService != null && boundOwner != null && boundOwner.getReferrerId() != null) {
                ownerSalesmanAttributionService.bindFromPromoter(distUserId, boundOwner.getReferrerId());
            }
            // 只有推广关系校验通过后才记录转化，失败请求不会制造虚假渠道数据。
            recordBind(linkToken, distUserId);
        } finally {
            redisCache.deleteObjectIfValueMatches(PROMOTION_BIND_LOCK_KEY, lockValue);
        }
    }
    @Transactional(rollbackFor = Exception.class)
    public AppPromotionOverviewVO getOverview(Long promoterId, Integer days) {
        DistUser promoter = distUserMapper.selectById(promoterId);
        if (promoter == null || promoter.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(promoter.getStatus())) {
            throw new ServiceException("当前登录用户不是可用的业务员");
        }
        if (promoter.getPromotionCode() == null || promoter.getPromotionCode().trim().isEmpty()) {
            String generatedCode = distUserService.generatePromotionCode();
            int updated = distUserMapper.update(null, new LambdaUpdateWrapper<DistUser>()
                .eq(DistUser::getId, promoterId)
                .and(wrapper -> wrapper.isNull(DistUser::getPromotionCode)
                    .or().eq(DistUser::getPromotionCode, ""))
                .set(DistUser::getPromotionCode, generatedCode));
            if (updated == 1) {
                promoter.setPromotionCode(generatedCode);
            } else {
                // 并发请求可能已经完成补码，重新读取后继续，避免返回本次未实际落库的候选值。
                promoter = distUserMapper.selectById(promoterId);
                if (promoter == null || promoter.getPromotionCode() == null
                    || promoter.getPromotionCode().trim().isEmpty()) {
                    throw new ServiceException("生成推广码失败，请重试");
                }
            }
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
        // 历史推荐关系可能没有对应的 bind 事件；统计客户和订单时必须以已落库的推荐关系为准，
        // 否则页面虽然成功调用 overview，也会因为事件表为空而长期显示 0。
        Set<Long> referralUserIds = referralRecords.stream()
            .flatMap(record -> java.util.stream.Stream.of(record.getBindUserId(), record.getRefereeUserId()))
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
        allBoundUserIds.addAll(referralUserIds);
        boundCustomerCount = allBoundUserIds.size();
        // 预计佣金与成交数共用同一周期口径：只统计周期内下单、付款或交车的未取消推荐记录，
        // 避免“今日/近7日/近30日”页面混入历史累计佣金。
        List<DistReferralRecord> periodReferralRecords = referralRecords.stream()
            .filter(record -> isRecordInPeriod(record, startTime))
            .filter(record -> !"cancelled".equalsIgnoreCase(record.getStatus()))
            .collect(Collectors.toList());

        long visits = 0L;
        Map<Long, Long> completedOrdersByCustomer = loadCompletedOrderCounts(
            promoterId, allBoundUserIds, startTime);
        long completedOrders = completedOrdersByCustomer.values().stream().mapToLong(Long::longValue).sum();
        long expectedCommissionCents = periodReferralRecords.stream()
            .filter(record -> (record.getBindUserId() != null && allBoundUserIds.contains(record.getBindUserId()))
                || (record.getRefereeUserId() != null && allBoundUserIds.contains(record.getRefereeUserId())))
            .mapToLong(record -> safeLong(record.getTotalBonusCents())).sum();
        List<AppPromotionOverviewVO.ChannelStatVO> channelStats = new ArrayList<>();
        for (DistPromotionLink link : links) {
            List<DistPromotionEvent> linkEvents = eventsByLink.getOrDefault(link.getId(), Collections.emptyList());
            long visitCount = linkEvents.stream().filter(event -> "visit".equals(event.getEventType())).count();
            Set<Long> boundUserIds = bindUsersByLink.getOrDefault(link.getId(), Collections.emptySet());
            List<DistReferralRecord> channelRecords = periodReferralRecords.stream()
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
                .promotionCode(link.getPromotionCode()).shareUrl(buildShareUrl(link)).build()).collect(Collectors.toList()))
            .promotionVisits(visits).completedOrders(completedOrders)
            .boundCustomerCount(boundCustomerCount)
            .expectedCommissionCents(expectedCommissionCents).channels(channelStats).build();
    }

    private String buildShareUrl(DistPromotionLink link) {
        String base = promotionProperties == null ? "https://aiku.car.com" : promotionProperties.normalizedH5BaseUrl();
        return base + "/h5/promote?promotionCode="
            + URLEncoder.encode(link.getPromotionCode(), StandardCharsets.UTF_8)
            + "&token=" + URLEncoder.encode(link.getLinkToken(), StandardCharsets.UTF_8);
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
                    .setEventType("bind").setVisitorUserId(visitorUserId).setEventDate(LocalDate.now()));
            } catch (DuplicateKeyException ignored) {
                // 并发重试由“每入口每用户仅一次绑定”的唯一索引收敛，推广关系已完成时按幂等成功处理。
            }
        }
    }

    public String resolvePromotionCode(String linkToken) {
        return getEnabledLink(linkToken).getPromotionCode();
    }

    private List<DistPromotionLink> ensureDefaultLinks(Long promoterId, String promotionCode) {
        LambdaQueryWrapper<DistPromotionLink> query = new LambdaQueryWrapper<DistPromotionLink>()
            .eq(DistPromotionLink::getPromoterId, promoterId).orderByAsc(DistPromotionLink::getId);
        Set<String> channels = promotionLinkMapper.selectList(query).stream()
            .map(DistPromotionLink::getChannel).collect(Collectors.toSet());
        for (String channel : DEFAULT_CHANNELS) {
            if (!channels.contains(channel)) {
                DistPromotionLink link = new DistPromotionLink().setPromoterId(promoterId).setPromotionCode(promotionCode)
                    .setChannel(channel).setLinkToken(UUID.randomUUID().toString().replace("-", ""))
                    .setStatus(1);
                try {
                    promotionLinkMapper.insert(link);
                } catch (DuplicateKeyException ignored) {
                    // 首次并发访问时另一请求已创建同一渠道入口，统一在下面重新查询兜底。
                }
            }
        }
        return promotionLinkMapper.selectList(query);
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
        if (distributorEligibilityService != null && !distributorEligibilityService.canPromote(link.getPromoterId())) {
            throw new ServiceException("推广人的品牌分销资格已失效，该推广入口不可使用");
        }
        return link;
    }

    private LocalDateTime resolveStartTime(Integer days) {
        if (days == null || days <= 1) {
            return LocalDateTime.now().toLocalDate().atStartOfDay();
        }
        if (days == 7 || days == 30 || days == 365) {
            return LocalDateTime.now().toLocalDate().minusDays(days - 1L).atStartOfDay();
        }
        throw new ServiceException("统计周期只支持 1、7、30、365 天");
    }

    private boolean isRecordInPeriod(DistReferralRecord record, LocalDateTime startTime) {
        return isNotBefore(record.getBindTime(), startTime)
            || isNotBefore(record.getOrderPaidTime(), startTime)
            || isNotBefore(record.getDeliveryTime(), startTime);
    }

    private boolean isNotBefore(LocalDateTime time, LocalDateTime startTime) {
        return time != null && !time.isBefore(startTime);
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
            .ne(CarOrder::getOrderStatus, com.ruoyi.backend.enums.CarOrderStatus.CANCELED)
            .and(wrapper -> wrapper
                .ge(CarOrder::getOrderPaidTime, startTime)
                .or()
                .ge(CarOrder::getDeliveredTime, startTime)));
        return orders.stream()
            .map(CarOrder::getCustomerUserId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.groupingBy(userId -> userId, Collectors.counting()));
    }

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }
}
