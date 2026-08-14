package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistPromotionEvent;
import com.ruoyi.backend.entity.domain.DistPromotionLink;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.vo.AppPromotionOverviewVO;
import com.ruoyi.backend.config.PromotionProperties;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistPromotionEventMapper;
import com.ruoyi.backend.mapper.DistPromotionLinkMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.IDistStoreService;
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
import java.util.Objects;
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
    private final IDistStoreService distStoreService;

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
                                PromotionProperties promotionProperties,
                                IDistStoreService distStoreService) {
        this.promotionLinkMapper = promotionLinkMapper;
        this.promotionEventMapper = promotionEventMapper;
        this.referralRecordMapper = referralRecordMapper;
        this.distUserMapper = distUserMapper;
        this.distOrderMapper = distOrderMapper;
        this.distUserService = distUserService;
        this.redisCache = redisCache;
        this.ownerSalesmanAttributionService = ownerSalesmanAttributionService;
        this.promotionProperties = promotionProperties;
        this.distStoreService = distStoreService;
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
            new PromotionProperties(), null);
    }

    public AppPromotionService(DistPromotionLinkMapper promotionLinkMapper,
                               DistPromotionEventMapper promotionEventMapper,
                               DistReferralRecordMapper referralRecordMapper,
                               DistUserMapper distUserMapper,
                               DistOrderMapper distOrderMapper,
                               IDistUserService distUserService,
                               RedisCache redisCache) {
        this(promotionLinkMapper, promotionEventMapper, referralRecordMapper, distUserMapper,
            distOrderMapper, distUserService, redisCache, null, new PromotionProperties(), null);
    }

    /**
     * 查询门店店长自己的推广概览。门店推广入口与业务员共用推广链路表，但统计必须额外限定当前门店，
     * 避免店长账号看到其他门店的订单或佣金数据。
     */
    @Transactional(rollbackFor = Exception.class)
    public AppPromotionOverviewVO getStoreOverview(Long managerId, Integer days) {
        DistUser manager = distUserMapper.selectById(managerId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(manager.getStatus()) || manager.getStoreId() == null) {
            throw new ServiceException("当前登录用户不是有效的门店店长");
        }
        DistStore store = distStoreService == null ? null : distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        String promotionCode = manager.getPromotionCode();
        if (promotionCode == null || promotionCode.trim().isEmpty()) {
            promotionCode = distUserService.generatePromotionCode();
            int updated = distUserMapper.update(null, new LambdaUpdateWrapper<DistUser>()
                .eq(DistUser::getId, managerId)
                .and(wrapper -> wrapper.isNull(DistUser::getPromotionCode).or().eq(DistUser::getPromotionCode, ""))
                .set(DistUser::getPromotionCode, promotionCode));
            if (updated != 1) {
                DistUser refreshed = distUserMapper.selectById(managerId);
                promotionCode = refreshed == null ? null : refreshed.getPromotionCode();
            }
        }
        if (promotionCode == null || promotionCode.trim().isEmpty()) {
            throw new ServiceException("生成推广码失败，请重试");
        }

        List<DistPromotionLink> links = ensureDefaultLinks(managerId, promotionCode);
        LocalDateTime startTime = resolveStartTime(days);
        Map<Long, List<DistPromotionEvent>> eventsByLink = loadEvents(links, startTime);
        Map<Long, Set<Long>> bindUsersByLink = buildBindUsers(loadEvents(links, null));
        Set<Long> allBoundUserIds = bindUsersByLink.values().stream().flatMap(Set::stream).collect(Collectors.toSet());
        List<DistReferralRecord> records = referralRecordMapper.selectList(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, managerId)).stream()
            // 门店推荐记录带有被推荐门店快照；历史上店长账号被重新绑定门店时，不能把旧门店数据带到当前页面。
            .filter(record -> isStoreReferralInScope(record, manager.getStoreId()))
            .collect(Collectors.toList());
        records.stream().flatMap(record -> java.util.stream.Stream.of(record.getBindUserId(), record.getRefereeUserId()))
            .filter(java.util.Objects::nonNull).forEach(allBoundUserIds::add);
        List<DistReferralRecord> activeRecords = records.stream()
            .filter(record -> !"cancelled".equalsIgnoreCase(record.getStatus()))
            .collect(Collectors.toList());
        // 顶部累计指标复用门店工作台的整店订单与佣金台账口径；渠道明细仍按推广入口的客户归因统计。
        /*
         * 推广页的时间标签必须同时约束访客、成交和预计佣金。此前顶部指标复用了门店工作台的全量统计，
         * 导致“今日”仍显示历史订单；同时工作台的收益明细只代表已生成的实际收入，不能作为推广奖励的预计值。
         * 这里以推广成交订单为唯一事实来源，再通过订单 ID 关联推荐记录，确保订单数和佣金来自同一时间范围。
         */
        LocalDateTime endTime = LocalDate.now().plusDays(1).atStartOfDay();
        List<CarOrder> periodCompletedOrders = listPromotionCompletedOrders(
            managerId, manager.getStoreId(), allBoundUserIds, startTime, endTime);
        Map<Long, Long> orderCounts = countPromotionOrdersByCustomer(periodCompletedOrders);
        Set<Long> completedOrderIds = periodCompletedOrders.stream().map(CarOrder::getId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        long completedOrders = periodCompletedOrders.size();
        long commission = sumExpectedCommission(activeRecords, allBoundUserIds, completedOrderIds, startTime, endTime);
        long visits = 0L;
        List<AppPromotionOverviewVO.ChannelStatVO> channels = new ArrayList<>();
        for (DistPromotionLink link : links) {
            List<DistPromotionEvent> linkEvents = eventsByLink.getOrDefault(link.getId(), Collections.emptyList());
            long visitCount = linkEvents.stream().filter(event -> "visit".equals(event.getEventType())).count();
            Set<Long> boundUsers = bindUsersByLink.getOrDefault(link.getId(), Collections.emptySet());
            long orderCount = boundUsers.stream().mapToLong(id -> orderCounts.getOrDefault(id, 0L)).sum();
            long channelCommission = sumExpectedCommission(activeRecords, boundUsers, completedOrderIds, startTime, endTime);
            visits += visitCount;
            channels.add(AppPromotionOverviewVO.ChannelStatVO.builder().channel(link.getChannel())
                .visitCount(visitCount).completedOrderCount(orderCount)
                .expectedCommissionCents(channelCommission).build());
        }
        return AppPromotionOverviewVO.builder().promotionCode(promotionCode).promotionVisits(visits)
            .boundCustomerCount((long) allBoundUserIds.size()).completedOrders(completedOrders)
            .expectedCommissionCents(commission)
            .links(links.stream().map(link -> AppPromotionOverviewVO.PromotionLinkVO.builder()
                .id(link.getId()).channel(link.getChannel()).linkToken(link.getLinkToken())
                .promotionCode(link.getPromotionCode()).shareUrl(buildShareUrl(link)).build()).collect(Collectors.toList()))
            .channels(channels).build();
    }

    /**
     * 推广页的成交订单和预计佣金展示累计结果；周期切换仅用于比较访客活跃度，不能截断历史已成交订单或已冻结奖励。
     * storeId 为 null 时供业务员端复用，否则额外限制为当前门店，避免店长调店后读到其他门店订单。
     */
    private Map<Long, Long> loadPromotionOrderCounts(Long promoterId, Long storeId, Set<Long> customerIds) {
        if (customerIds.isEmpty()) return Collections.emptyMap();
        LambdaQueryWrapper<CarOrder> query = new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getCustomerUserId)
                .eq(CarOrder::getReferrerUserId, promoterId)
                .in(CarOrder::getCustomerUserId, customerIds)
                .ne(CarOrder::getOrderStatus, com.ruoyi.backend.enums.CarOrderStatus.CANCELED)
                // 累计口径不以 days 截断，但“成交”仍要求订单已经付款或完成交付，待付款单不能提前计入。
                .and(wrapper -> wrapper.isNotNull(CarOrder::getOrderPaidTime)
                    .or().isNotNull(CarOrder::getDeliveredTime));
        if (storeId != null) {
            query.eq(CarOrder::getStoreId, storeId);
        }
        return distOrderMapper.selectList(query).stream()
            .map(CarOrder::getCustomerUserId).filter(java.util.Objects::nonNull)
            .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
    }

    /**
     * 查询推广归因下已成交的购车订单。订单确认下单时间和实际交付时间任一落入区间即计入；
     * 两个时间字段均可能承载成交事实，因此不能只按创建时间过滤，也不能要求二者同时存在。
     */
    private List<CarOrder> listPromotionCompletedOrders(Long promoterId, Long storeId, Set<Long> customerIds,
                                                         LocalDateTime startTime, LocalDateTime endTime) {
        if (customerIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<CarOrder> query = new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, promoterId)
            .in(CarOrder::getCustomerUserId, customerIds)
            .ne(CarOrder::getOrderStatus, com.ruoyi.backend.enums.CarOrderStatus.CANCELED)
            .and(wrapper -> wrapper.isNotNull(CarOrder::getOrderPaidTime)
                .or().isNotNull(CarOrder::getDeliveredTime));
        if (storeId != null) {
            query.eq(CarOrder::getStoreId, storeId);
        }
        query.and(wrapper -> wrapper.ge(CarOrder::getOrderPaidTime, startTime)
            .lt(CarOrder::getOrderPaidTime, endTime)
            .or(group -> group.ge(CarOrder::getDeliveredTime, startTime)
                .lt(CarOrder::getDeliveredTime, endTime)));
        List<CarOrder> orders = distOrderMapper.selectList(query);
        return orders == null ? Collections.emptyList() : orders;
    }

    private Map<Long, Long> countPromotionOrdersByCustomer(List<CarOrder> orders) {
        return orders.stream().map(CarOrder::getCustomerUserId).filter(Objects::nonNull)
            .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
    }

    private long sumExpectedCommission(List<DistReferralRecord> records, Set<Long> customerIds) {
        return sumExpectedCommission(records, customerIds, null);
    }

    /**
     * 预计佣金以推荐记录中已冻结的奖励总额为准。传入成交订单 ID 时只汇总该周期内实际成交订单对应的记录，
     * 避免历史推荐奖励在“今日”或“近 7 日”切换时继续累加到当前统计结果。
     */
    private long sumExpectedCommission(List<DistReferralRecord> records, Set<Long> customerIds, Set<Long> orderIds) {
        return sumExpectedCommission(records, customerIds, orderIds, null, null);
    }

    /**
     * 预计佣金以推荐记录中已冻结的奖励总额为准。购车推荐按关联成交订单过滤；推荐门店没有购车订单，
     * 则按门店签约时间过滤。对历史缺少订单 ID 的购车记录，使用记录中冻结的付款或交付时间兼容统计。
     */
    private long sumExpectedCommission(List<DistReferralRecord> records, Set<Long> customerIds, Set<Long> orderIds,
                                       LocalDateTime startTime, LocalDateTime endTime) {
        return records.stream()
            .filter(record -> (record.getBindUserId() != null && customerIds.contains(record.getBindUserId()))
                || (record.getRefereeUserId() != null && customerIds.contains(record.getRefereeUserId())))
            .filter(record -> isExpectedCommissionInPeriod(record, orderIds, startTime, endTime))
            .mapToLong(record -> safeLong(record.getTotalBonusCents())).sum();
    }

    private boolean isExpectedCommissionInPeriod(DistReferralRecord record, Set<Long> orderIds,
                                                 LocalDateTime startTime, LocalDateTime endTime) {
        if (orderIds == null) {
            return true;
        }
        if (record.getOrderId() != null) {
            return orderIds.contains(record.getOrderId());
        }
        LocalDateTime occurredTime = "store".equalsIgnoreCase(record.getReferralType())
            ? record.getStoreSignedTime()
            : (record.getOrderPaidTime() != null ? record.getOrderPaidTime() : record.getDeliveryTime());
        return occurredTime != null && !occurredTime.isBefore(startTime) && occurredTime.isBefore(endTime);
    }

    private boolean isStoreReferralInScope(DistReferralRecord record, Long storeId) {
        if (record == null || !"store".equalsIgnoreCase(record.getReferralType())) {
            return true;
        }
        return Objects.equals(record.getRefereeStoreId(), storeId);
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
        // 推广关系一经成立，成交订单和奖励均按累计口径展示；周期切换只影响访客，不会让历史成交在不同 Tab 中消失。
        List<DistReferralRecord> activeReferralRecords = referralRecords.stream()
            .filter(record -> !"cancelled".equalsIgnoreCase(record.getStatus()))
            .collect(Collectors.toList());

        long visits = 0L;
        Map<Long, Long> completedOrdersByCustomer = loadPromotionOrderCounts(
            promoterId, null, allBoundUserIds);
        long completedOrders = completedOrdersByCustomer.values().stream().mapToLong(Long::longValue).sum();
        long expectedCommissionCents = sumExpectedCommission(activeReferralRecords, allBoundUserIds);
        List<AppPromotionOverviewVO.ChannelStatVO> channelStats = new ArrayList<>();
        for (DistPromotionLink link : links) {
            List<DistPromotionEvent> linkEvents = eventsByLink.getOrDefault(link.getId(), Collections.emptyList());
            long visitCount = linkEvents.stream().filter(event -> "visit".equals(event.getEventType())).count();
            Set<Long> boundUserIds = bindUsersByLink.getOrDefault(link.getId(), Collections.emptySet());
            long orderCount = boundUserIds.stream()
                .mapToLong(userId -> completedOrdersByCustomer.getOrDefault(userId, 0L))
                .sum();
            long commission = sumExpectedCommission(activeReferralRecords, boundUserIds);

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

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }
}
