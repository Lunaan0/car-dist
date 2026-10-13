package com.ruoyi.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.ai.entity.po.AgentConversation;
import com.ruoyi.ai.entity.po.AgentMessage;
import com.ruoyi.ai.entity.po.HumanCustomerMessage;
import com.ruoyi.ai.entity.po.HumanCustomerSession;
import com.ruoyi.ai.mapper.AgentConversationMapper;
import com.ruoyi.ai.mapper.AgentMessageMapper;
import com.ruoyi.ai.mapper.HumanCustomerMessageMapper;
import com.ruoyi.ai.mapper.HumanCustomerOwnerReadMapper;
import com.ruoyi.ai.mapper.HumanCustomerSessionMapper;
import com.ruoyi.ai.mapper.HumanCustomerSessionReadMapper;
import com.ruoyi.ai.entity.event.HumanCustomerSessionEvent;
import com.ruoyi.ai.entity.vo.AgentMessageVO;
import com.ruoyi.ai.entity.vo.HumanCustomerMessageVO;
import com.ruoyi.ai.entity.vo.HumanCustomerSessionVO;
import com.ruoyi.ai.entity.vo.HumanCustomerUnreadCountVO;
import com.ruoyi.ai.entity.vo.HumanCustomerWsTicketVO;
import com.ruoyi.ai.service.IHumanCustomerService;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.OwnerSalesmanAttributionService;
import com.ruoyi.server.utils.DistUserIdentitySupport;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 人工客服会话服务。
 *
 * <p>数据库保存会话和消息最终事实，Redis 只用于一次性 WebSocket 握手票据。这样业务员或车主
 * 临时离线时，下一次拉取历史消息即可恢复，不能因为实时连接断开丢失客户咨询。</p>
 */
@Service
public class HumanCustomerServiceImpl implements IHumanCustomerService {

    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final int WS_TICKET_EXPIRE_SECONDS = 300;
    private static final String WS_TICKET_PREFIX = "agent:human:ws-ticket:";
    private static final List<String> OPEN_STATUSES = List.of("waiting", "assigned", "chatting");
    private static final Set<String> VALID_SESSION_FILTER_STATUSES =
        Set.of("waiting", "assigned", "chatting", "closed", "timeout");

    private final HumanCustomerSessionMapper sessionMapper;
    private final HumanCustomerMessageMapper messageMapper;
    private final HumanCustomerSessionReadMapper sessionReadMapper;
    private final HumanCustomerOwnerReadMapper ownerReadMapper;
    private final AgentConversationMapper agentConversationMapper;
    private final AgentMessageMapper agentMessageMapper;
    private final OwnerSalesmanAttributionService attributionService;
    private final IDistUserService distUserService;
    private final RedisCache redisCache;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${customer-service.session-idle-timeout-hours:24}")
    private int idleSessionTimeoutHours = 24;

    @Value("${customer-service.assigned-wait-timeout-minutes:3}")
    private int assignedWaitTimeoutMinutes = 3;

    public HumanCustomerServiceImpl(HumanCustomerSessionMapper sessionMapper,
                                    HumanCustomerMessageMapper messageMapper,
                                    HumanCustomerSessionReadMapper sessionReadMapper,
                                    HumanCustomerOwnerReadMapper ownerReadMapper,
                                    AgentConversationMapper agentConversationMapper,
                                    AgentMessageMapper agentMessageMapper,
                                    OwnerSalesmanAttributionService attributionService,
                                    IDistUserService distUserService,
                                    RedisCache redisCache,
                                    ApplicationEventPublisher eventPublisher) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.sessionReadMapper = sessionReadMapper;
        this.ownerReadMapper = ownerReadMapper;
        this.agentConversationMapper = agentConversationMapper;
        this.agentMessageMapper = agentMessageMapper;
        this.attributionService = attributionService;
        this.distUserService = distUserService;
        this.redisCache = redisCache;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerSessionVO createOrReuseForOwner(Long ownerUserId, String aiConversationId, String content,
                                                        String clientMessageId) {
        requireOwner(ownerUserId);
        String normalizedContent = optionalContent(content);
        HumanCustomerSession existing = findOpenSessionByOwner(ownerUserId);
        if (existing != null) {
            // 同一个车主仍在等待或沟通中时继续当前会话，避免 AI 多次建议转人工造成客服队列膨胀。
            if (normalizedContent != null) {
                saveMessage(existing, "owner", ownerUserId, normalizedContent, "text", clientMessageId);
            }
            HumanCustomerSessionVO result = toVo(requireSession(existing.getId()), 0L);
            publish(HumanCustomerSessionEvent.Type.UPDATED, result, null);
            return result;
        }

        HumanCustomerSession session = new HumanCustomerSession();
        session.setId(UUID.randomUUID().toString());
        session.setAiConversationId(blankToNull(aiConversationId));
        session.setOwnerUserId(ownerUserId);
        session.setStatus("waiting");
        session.setLastMessageAt(LocalDateTime.now());

        /*
         * 归属服务已经统一处理推荐、购车订单和人工归属三种口径。人工客服不能自行猜测门店员工，
         * 因此无法解析时保留空业务员，交由客户管理中的公共待接入池处理。
         */
        OwnerSalesmanAttributionService.ResolvedAttribution attribution = attributionService.resolveOptional(ownerUserId);
        if (attribution != null) {
            session.setSalesmanUserId(attribution.salesmanUserId());
            session.setOriginalSalesmanUserId(attribution.salesmanUserId());
            session.setStoreId(attribution.storeId());
            session.setStatus("assigned");
            session.setAssignedAt(LocalDateTime.now());
        }
        sessionMapper.insert(session);
        // 车主可以不填写问题直接排队；空内容不伪造消息，业务员列表由前端展示主动转接兜底文案。
        if (normalizedContent != null) {
            saveMessage(session, "owner", ownerUserId, normalizedContent, "text", clientMessageId);
        }
        HumanCustomerMessage systemMessage = saveSystemMessage(session, "已为您转接人工客服，请稍候。");
        HumanCustomerSessionVO result = toVo(requireSession(session.getId()), 0L);
        publish(HumanCustomerSessionEvent.Type.CREATED, result, toMessageVo(systemMessage));
        return result;
    }

    @Override
    public HumanCustomerSessionVO getCurrentForOwner(Long ownerUserId) {
        requireOwner(ownerUserId);
        HumanCustomerSession session = findOpenSessionByOwner(ownerUserId);
        return session == null ? null : toVo(session, 0L);
    }

    @Override
    public HumanCustomerSessionVO getForOwner(Long ownerUserId, String sessionId) {
        requireOwner(ownerUserId);
        HumanCustomerSession session = requireSession(sessionId);
        if (!ownerUserId.equals(session.getOwnerUserId())) {
            throw new ServiceException("无权访问该人工客服会话");
        }
        return toVo(session, 0L);
    }

    @Override
    public HumanCustomerSessionVO getForSalesman(Long salesmanUserId, String sessionId) {
        requireSalesman(salesmanUserId);
        HumanCustomerSession session = requireSession(sessionId);
        requireSalesmanSessionAccess(salesmanUserId, session);
        return toVo(session, unreadForSalesman(salesmanUserId, session));
    }

    @Override
    public List<HumanCustomerSessionVO> listForSalesman(Long salesmanUserId, String status) {
        requireSalesman(salesmanUserId);
        LocalDateTime now = LocalDateTime.now();
        LambdaQueryWrapper<HumanCustomerSession> query = new LambdaQueryWrapper<HumanCustomerSession>()
            .and(wrapper -> addSalesmanVisibilityCondition(wrapper, salesmanUserId, now))
            .orderByDesc(HumanCustomerSession::getLastMessageAt);
        String normalizedStatus = status == null ? "" : status.trim();
        // 兼容旧版 uni-app 将空参数序列化成字符串的情况，避免“全部”被错误过滤为空列表。
        if ("undefined".equalsIgnoreCase(normalizedStatus) || "null".equalsIgnoreCase(normalizedStatus)) {
            normalizedStatus = "";
        }
        if (!normalizedStatus.isBlank()) {
            if (!VALID_SESSION_FILTER_STATUSES.contains(normalizedStatus)) {
                throw new ServiceException("人工客服会话筛选状态无效");
            }
            /*
             * 前端“待接入”是业务处理状态，不是数据库单一枚举值：公共队列为 waiting，
             * 已匹配专属业务员但尚未确认接待的会话为 assigned，两者都必须展示在同一标签下。
             */
            if ("waiting".equals(normalizedStatus)) {
                query.in(HumanCustomerSession::getStatus, "waiting", "assigned");
            } else {
                query.eq(HumanCustomerSession::getStatus, normalizedStatus);
            }
        }
        return sessionMapper.selectList(query).stream()
            .map(session -> toVo(session, unreadForSalesman(salesmanUserId, session)))
            .toList();
    }

    @Override
    public HumanCustomerUnreadCountVO unreadCountForSalesman(Long salesmanUserId) {
        requireSalesman(salesmanUserId);
        LocalDateTime timeoutAt = LocalDateTime.now().minusMinutes(assignedWaitTimeoutMinutes);
        Long unreadCount = sessionReadMapper.countUnreadOwnerMessagesForSalesman(salesmanUserId, timeoutAt);
        Long pendingCustomerCount = sessionReadMapper.countPendingCustomersForSalesman(salesmanUserId, timeoutAt);
        return new HumanCustomerUnreadCountVO(unreadCount == null ? 0L : unreadCount,
            pendingCustomerCount == null ? 0L : pendingCustomerCount);
    }

    @Override
    public HumanCustomerUnreadCountVO unreadCountForOwner(Long ownerUserId) {
        requireOwner(ownerUserId);
        Long unreadCount = ownerReadMapper.countUnreadSalesmanMessagesForOwner(ownerUserId);
        return new HumanCustomerUnreadCountVO(unreadCount == null ? 0L : unreadCount, 0L);
    }

    @Override
    public List<HumanCustomerMessageVO> listMessagesForOwner(Long ownerUserId, String sessionId, Long afterMessageId) {
        getForOwner(ownerUserId, sessionId);
        return listMessages(sessionId, afterMessageId);
    }

    @Override
    public List<HumanCustomerMessageVO> listMessagesForSalesman(Long salesmanUserId, String sessionId, Long afterMessageId) {
        getForSalesman(salesmanUserId, sessionId);
        return listMessages(sessionId, afterMessageId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerSessionVO markSalesmanMessagesRead(Long salesmanUserId, String sessionId) {
        requireSalesman(salesmanUserId);
        HumanCustomerSession session = requireSession(sessionId);
        requireSalesmanSessionAccess(salesmanUserId, session);
        HumanCustomerMessage latest = messageMapper.selectOne(new LambdaQueryWrapper<HumanCustomerMessage>()
            .eq(HumanCustomerMessage::getSessionId, sessionId)
            .orderByDesc(HumanCustomerMessage::getId)
            .last("LIMIT 1"), false);
        long latestMessageId = latest == null || latest.getId() == null ? 0L : latest.getId();
        sessionReadMapper.upsertReadCursor(sessionId, salesmanUserId, latestMessageId);
        return getForSalesman(salesmanUserId, sessionId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerUnreadCountVO markOwnerMessagesRead(Long ownerUserId, String sessionId) {
        requireOwner(ownerUserId);
        HumanCustomerSession session = requireSession(sessionId);
        if (!ownerUserId.equals(session.getOwnerUserId())) {
            throw new ServiceException("无权标记该人工客服会话已读");
        }
        /*
         * 车主角标只统计业务员真实回复，因此游标只推进到最新业务员消息。
         * 系统接入提示和车主自己的补充说明不会让角标消失，也不会改变未读口径。
         */
        HumanCustomerMessage latestSalesmanMessage = messageMapper.selectOne(
            new LambdaQueryWrapper<HumanCustomerMessage>()
                .eq(HumanCustomerMessage::getSessionId, sessionId)
                .eq(HumanCustomerMessage::getSenderType, "salesman")
                .orderByDesc(HumanCustomerMessage::getId)
                .last("LIMIT 1"), false);
        long latestMessageId = latestSalesmanMessage == null || latestSalesmanMessage.getId() == null
            ? 0L : latestSalesmanMessage.getId();
        ownerReadMapper.upsertReadCursor(sessionId, ownerUserId, latestMessageId);
        return unreadCountForOwner(ownerUserId);
    }

    @Override
    public List<AgentMessageVO> listAiHistoryForOwner(Long ownerUserId, String sessionId) {
        getForOwner(ownerUserId, sessionId);
        return listAiHistory(requireSession(sessionId));
    }

    @Override
    public List<AgentMessageVO> listAiHistoryForSalesman(Long salesmanUserId, String sessionId) {
        getForSalesman(salesmanUserId, sessionId);
        return listAiHistory(requireSession(sessionId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerSessionVO accept(Long salesmanUserId, String sessionId) {
        requireSalesman(salesmanUserId);
        HumanCustomerSession session = requireSession(sessionId);
        if (!OPEN_STATUSES.contains(session.getStatus())) {
            throw new ServiceException("该人工客服会话已结束");
        }
        if (session.getSalesmanUserId() != null && !salesmanUserId.equals(session.getSalesmanUserId())
            && !isAssignedTimeout(session, LocalDateTime.now())) {
            throw new ServiceException("该会话已分配给其他业务员");
        }
        if ("chatting".equals(session.getStatus())) {
            // 已接入会话对归属业务员保持幂等，避免双击或网络重试写入重复的“已接入”系统消息。
            return toVo(session, unreadForSalesman(salesmanUserId, session));
        }

        boolean accepted = false;
        boolean publicPoolChanged = false;
        if (session.getSalesmanUserId() == null) {
            DistUser salesman = requireSalesman(salesmanUserId);
            int updated = sessionMapper.update(null, new LambdaUpdateWrapper<HumanCustomerSession>()
                .eq(HumanCustomerSession::getId, sessionId)
                .isNull(HumanCustomerSession::getSalesmanUserId)
                .eq(HumanCustomerSession::getStatus, "waiting")
                .set(HumanCustomerSession::getSalesmanUserId, salesmanUserId)
                .set(HumanCustomerSession::getStoreId, salesman.getStoreId())
                .set(HumanCustomerSession::getStatus, "chatting")
                .set(HumanCustomerSession::getAssignedAt, LocalDateTime.now()));
            if (updated == 0) {
                HumanCustomerSession latest = requireSession(sessionId);
                if (salesmanUserId.equals(latest.getSalesmanUserId()) && "chatting".equals(latest.getStatus())) {
                    return toVo(latest, unreadForSalesman(salesmanUserId, latest));
                }
                throw new ServiceException("会话已被其他业务员接入，请刷新后重试");
            }
            session = requireSession(sessionId);
            accepted = true;
            publicPoolChanged = true;
        } else if ("assigned".equals(session.getStatus())) {
            Long originallyAssignedSalesmanId = session.getSalesmanUserId();
            LambdaUpdateWrapper<HumanCustomerSession> update = new LambdaUpdateWrapper<HumanCustomerSession>()
                .eq(HumanCustomerSession::getId, sessionId)
                .eq(HumanCustomerSession::getStatus, "assigned")
                .and(wrapper -> {
                    if (salesmanUserId.equals(originallyAssignedSalesmanId)) {
                        wrapper.eq(HumanCustomerSession::getSalesmanUserId, salesmanUserId);
                    } else {
                        addAssignedTimeoutCondition(wrapper, LocalDateTime.now());
                    }
                })
                .set(HumanCustomerSession::getSalesmanUserId, salesmanUserId)
                .set(HumanCustomerSession::getStoreId, requireSalesman(salesmanUserId).getStoreId())
                .set(HumanCustomerSession::getStatus, "chatting");
            int updated = sessionMapper.update(null, update);
            if (updated == 0) {
                HumanCustomerSession latest = requireSession(sessionId);
                if (salesmanUserId.equals(latest.getSalesmanUserId()) && "chatting".equals(latest.getStatus())) {
                    return toVo(latest, unreadForSalesman(salesmanUserId, latest));
                }
                throw new ServiceException("会话状态已变化，请刷新后重试");
            }
            session = requireSession(sessionId);
            accepted = true;
        } else {
            throw new ServiceException("该人工客服会话暂不可接入");
        }
        if (!accepted) {
            return toVo(session, unreadForSalesman(salesmanUserId, session));
        }
        DistUser salesman = requireSalesman(salesmanUserId);
        HumanCustomerMessage systemMessage = saveSystemMessage(session,
            "客服" + displayName(salesman) + "已接入，正在与您对话。");
        HumanCustomerSession latest = requireSession(sessionId);
        HumanCustomerSessionVO result = toVo(latest, unreadForSalesman(salesmanUserId, latest));
        publish(HumanCustomerSessionEvent.Type.ACCEPTED, result, toMessageVo(systemMessage));
        if (publicPoolChanged) {
            publish(HumanCustomerSessionEvent.Type.POOL_CHANGED, result, null);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerSessionVO closeForOwner(Long ownerUserId, String sessionId) {
        HumanCustomerSession session = requireSession(sessionId);
        if (!ownerUserId.equals(session.getOwnerUserId())) {
            throw new ServiceException("无权结束该人工客服会话");
        }
        return close(session, "车主已结束人工客服会话");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerSessionVO closeForSalesman(Long salesmanUserId, String sessionId) {
        HumanCustomerSession session = requireSession(sessionId);
        requireSalesmanSessionAccess(salesmanUserId, session);
        return close(session, "业务员已结束人工客服会话");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerMessageVO sendOwnerMessage(Long ownerUserId, String sessionId, String content, String clientMessageId) {
        HumanCustomerSession session = requireSession(sessionId);
        if (!ownerUserId.equals(session.getOwnerUserId())) {
            throw new ServiceException("无权向该人工客服会话发送消息");
        }
        requireOpen(session);
        reserveOpenSessionForMessage(sessionId);
        HumanCustomerMessageVO result = toMessageVo(saveMessage(session, "owner", ownerUserId,
            requireContent(content), "text", clientMessageId));
        publish(HumanCustomerSessionEvent.Type.MESSAGE_CREATED, toVo(requireSession(sessionId), 0L), result);
        publish(HumanCustomerSessionEvent.Type.UPDATED, toVo(requireSession(sessionId), 0L), null);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HumanCustomerMessageVO sendSalesmanMessage(Long salesmanUserId, String sessionId, String content, String clientMessageId) {
        HumanCustomerSession session = requireSession(sessionId);
        requireSalesmanSessionAccess(salesmanUserId, session);
        requireOpen(session);
        if (!"chatting".equals(session.getStatus())) {
            accept(salesmanUserId, sessionId);
            session = requireSession(sessionId);
        }
        reserveOpenSessionForMessage(sessionId);
        HumanCustomerMessageVO result = toMessageVo(saveMessage(session, "salesman", salesmanUserId,
            requireContent(content), "text", clientMessageId));
        HumanCustomerSession latest = requireSession(sessionId);
        publish(HumanCustomerSessionEvent.Type.MESSAGE_CREATED,
            toVo(latest, unreadForSalesman(salesmanUserId, latest)), result);
        publish(HumanCustomerSessionEvent.Type.UPDATED,
            toVo(latest, unreadForSalesman(salesmanUserId, latest)), null);
        return result;
    }

    @Override
    public HumanCustomerWsTicketVO createWsTicket(Long userId, String participantType) {
        if ("owner".equals(participantType)) {
            requireOwner(userId);
        } else if ("salesman".equals(participantType)) {
            requireSalesman(userId);
        } else {
            throw new ServiceException("人工客服连接身份不正确");
        }
        String ticket = UUID.randomUUID().toString().replace("-", "");
        redisCache.setCacheObject(WS_TICKET_PREFIX + ticket, new WsPrincipal(userId, participantType),
            WS_TICKET_EXPIRE_SECONDS, TimeUnit.SECONDS);
        return new HumanCustomerWsTicketVO(ticket, WS_TICKET_EXPIRE_SECONDS);
    }

    @Override
    public WsPrincipal consumeWsTicket(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return null;
        }
        String key = WS_TICKET_PREFIX + ticket;
        WsPrincipal principal = redisCache.getCacheObject(key);
        // 票据只允许完成一次握手，避免泄漏后被重复建立监听连接。
        redisCache.deleteObject(key);
        return principal;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void expireIdleSessions() {
        if (idleSessionTimeoutHours <= 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        /*
         * waiting/assigned 是业务员尚未接入的待办，必须持续保留到接入或明确关闭，不能因
         * 临时离线而从所有业务员的待处理列表消失。只有已经接入的 chatting 会话才按空闲期关闭。
         */
        List<HumanCustomerSession> idleSessions = sessionMapper.selectList(new LambdaQueryWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getStatus, "chatting")
            .lt(HumanCustomerSession::getLastMessageAt, now.minusHours(idleSessionTimeoutHours)));
        idleSessions.forEach(session -> closeIdleChattingSession(session, now.minusHours(idleSessionTimeoutHours)));
    }

    @Override
    public void notifyExpiredAssignedSessions() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime lowerBound = now.minusMinutes(assignedWaitTimeoutMinutes + 1L);
        LocalDateTime upperBound = now.minusMinutes(assignedWaitTimeoutMinutes);
        LambdaQueryWrapper<HumanCustomerSession> query = new LambdaQueryWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getStatus, "assigned")
            .isNotNull(HumanCustomerSession::getSalesmanUserId)
            .and(wrapper -> {
                wrapper.and(nested -> nested.isNotNull(HumanCustomerSession::getAssignedAt)
                    .ge(HumanCustomerSession::getAssignedAt, lowerBound)
                    .lt(HumanCustomerSession::getAssignedAt, upperBound));
                wrapper.or(nested -> nested.isNull(HumanCustomerSession::getAssignedAt)
                    .ge(HumanCustomerSession::getCreateTime, java.sql.Timestamp.valueOf(lowerBound))
                    .lt(HumanCustomerSession::getCreateTime, java.sql.Timestamp.valueOf(upperBound)));
            });
        sessionMapper.selectList(query).forEach(session ->
            publish(HumanCustomerSessionEvent.Type.POOL_CHANGED,
                toVo(session, unreadForSalesman(session.getSalesmanUserId(), session)), null));
    }

    private HumanCustomerSessionVO close(HumanCustomerSession session, String systemContent) {
        if ("closed".equals(session.getStatus()) || "timeout".equals(session.getStatus())) {
            return toVo(session, 0L);
        }
        boolean publicWaitingSession = session.getSalesmanUserId() == null && "waiting".equals(session.getStatus());
        LocalDateTime closedAt = LocalDateTime.now();
        int updated = sessionMapper.update(null, new LambdaUpdateWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getId, session.getId())
            .in(HumanCustomerSession::getStatus, OPEN_STATUSES)
            .set(HumanCustomerSession::getStatus, "closed")
            .set(HumanCustomerSession::getClosedAt, closedAt)
            .set(HumanCustomerSession::getLastMessageAt, closedAt));
        if (updated == 0) {
            // 并发关闭时以已提交的最终状态为准，不能重复写系统消息或重复广播关闭事件。
            return toVo(requireSession(session.getId()), 0L);
        }
        session.setStatus("closed");
        session.setClosedAt(closedAt);
        session.setLastMessageAt(closedAt);
        HumanCustomerMessage systemMessage = saveSystemMessage(session, systemContent);
        HumanCustomerSessionVO result = toVo(requireSession(session.getId()), 0L);
        publish(HumanCustomerSessionEvent.Type.CLOSED, result, toMessageVo(systemMessage));
        if (publicWaitingSession) {
            // 公共队列没有归属业务员，关闭后必须通知所有在线业务员移除这条待办。
            publish(HumanCustomerSessionEvent.Type.POOL_CHANGED, result, null);
        }
        return result;
    }

    private void closeIdleChattingSession(HumanCustomerSession session, LocalDateTime threshold) {
        if (!"chatting".equals(session.getStatus())) {
            return;
        }
        LocalDateTime closedAt = LocalDateTime.now();
        int updated = sessionMapper.update(null, new LambdaUpdateWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getId, session.getId())
            .eq(HumanCustomerSession::getStatus, "chatting")
            .lt(HumanCustomerSession::getLastMessageAt, threshold)
            .set(HumanCustomerSession::getStatus, "closed")
            .set(HumanCustomerSession::getClosedAt, closedAt)
            .set(HumanCustomerSession::getLastMessageAt, closedAt));
        if (updated == 0) {
            // 条件更新失败表示发送事务已刷新活动时间或会话已被人工关闭，不能再补写关闭消息。
            return;
        }
        session.setStatus("closed");
        session.setClosedAt(closedAt);
        session.setLastMessageAt(closedAt);
        HumanCustomerMessage systemMessage = saveSystemMessage(session, "人工客服会话因长时间无消息已自动结束");
        HumanCustomerSessionVO result = toVo(session, 0L);
        publish(HumanCustomerSessionEvent.Type.CLOSED, result, toMessageVo(systemMessage));
    }

    private HumanCustomerSession findOpenSessionByOwner(Long ownerUserId) {
        return sessionMapper.selectOne(new LambdaQueryWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getOwnerUserId, ownerUserId)
            .in(HumanCustomerSession::getStatus, OPEN_STATUSES)
            .orderByDesc(HumanCustomerSession::getLastMessageAt)
            .last("LIMIT 1"), false);
    }

    private HumanCustomerSession requireSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new ServiceException("人工客服会话标识不能为空");
        }
        HumanCustomerSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new ServiceException("人工客服会话不存在或已失效");
        }
        return session;
    }

    private List<HumanCustomerMessageVO> listMessages(String sessionId, Long afterMessageId) {
        LambdaQueryWrapper<HumanCustomerMessage> query = new LambdaQueryWrapper<HumanCustomerMessage>()
            .eq(HumanCustomerMessage::getSessionId, sessionId)
            .orderByAsc(HumanCustomerMessage::getId);
        if (afterMessageId != null && afterMessageId > 0) {
            query.gt(HumanCustomerMessage::getId, afterMessageId);
        }
        return messageMapper.selectList(query).stream().map(this::toMessageVo).toList();
    }

    private List<AgentMessageVO> listAiHistory(HumanCustomerSession session) {
        String conversationId = blankToNull(session.getAiConversationId());
        if (conversationId == null) {
            return List.of();
        }
        AgentConversation conversation = agentConversationMapper.selectById(conversationId);
        if (conversation == null) {
            return List.of();
        }
        if (!session.getOwnerUserId().equals(conversation.getUserId())) {
            // 即使历史脏数据错误关联到了其他车主，也不能把对方的 AI 对话暴露给当前会话参与者。
            throw new ServiceException("关联的 AI 会话归属异常");
        }
        return agentMessageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getConversationId, conversationId)
                .eq(AgentMessage::getUserId, session.getOwnerUserId())
                .and(wrapper -> wrapper
                    .eq(AgentMessage::getRole, "user")
                    .in(AgentMessage::getMessageStatus, List.of("completed", "cancelled"))
                    .or()
                    .eq(AgentMessage::getRole, "assistant")
                    .in(AgentMessage::getMessageStatus, List.of("completed", "cancelled")))
                .orderByAsc(AgentMessage::getId))
            .stream()
            .map(message -> new AgentMessageVO(message.getId(), message.getRole(), message.getContent(),
                message.getMessageStatus(), message.getCreateTime()))
            .toList();
    }

    private HumanCustomerMessage saveMessage(HumanCustomerSession session, String senderType, Long senderUserId,
                                             String content, String messageType, String clientMessageId) {
        String normalizedClientId = blankToNull(clientMessageId);
        if (normalizedClientId != null) {
            HumanCustomerMessage duplicate = messageMapper.selectOne(new LambdaQueryWrapper<HumanCustomerMessage>()
                .eq(HumanCustomerMessage::getSessionId, session.getId())
                .eq(HumanCustomerMessage::getClientMessageId, normalizedClientId)
                .last("LIMIT 1"), false);
            if (duplicate != null) {
                return duplicate;
            }
        }
        HumanCustomerMessage message = new HumanCustomerMessage();
        message.setSessionId(session.getId());
        message.setSenderType(senderType);
        message.setSenderUserId(senderUserId);
        message.setContent(content);
        message.setMessageType(messageType);
        message.setClientMessageId(normalizedClientId);
        try {
            messageMapper.insert(message);
        } catch (DuplicateKeyException exception) {
            // 两个重试请求并发抵达时，唯一索引是最终幂等屏障，读取已写入的消息直接返回即可。
            HumanCustomerMessage duplicate = messageMapper.selectOne(new LambdaQueryWrapper<HumanCustomerMessage>()
                .eq(HumanCustomerMessage::getSessionId, session.getId())
                .eq(HumanCustomerMessage::getClientMessageId, normalizedClientId)
                .last("LIMIT 1"), false);
            if (duplicate != null) {
                return duplicate;
            }
            throw exception;
        }
        // 只更新活动时间，不能把发送前读取到的旧 status 写回数据库覆盖并发关闭结果。
        sessionMapper.update(null, new LambdaUpdateWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getId, session.getId())
            .set(HumanCustomerSession::getLastMessageAt, LocalDateTime.now()));
        return message;
    }

    private void reserveOpenSessionForMessage(String sessionId) {
        int updated = sessionMapper.update(null, new LambdaUpdateWrapper<HumanCustomerSession>()
            .eq(HumanCustomerSession::getId, sessionId)
            .in(HumanCustomerSession::getStatus, OPEN_STATUSES)
            .set(HumanCustomerSession::getLastMessageAt, LocalDateTime.now()));
        if (updated == 0) {
            // 该条件更新会持有行锁直到当前发送事务结束，使自动关闭只能在消息提交前或提交后发生。
            throw new ServiceException("人工客服会话已结束，无法继续发送消息");
        }
    }

    private HumanCustomerMessage saveSystemMessage(HumanCustomerSession session, String content) {
        return saveMessage(session, "system", null, content, "system", null);
    }

    private void requireOpen(HumanCustomerSession session) {
        if (!OPEN_STATUSES.contains(session.getStatus())) {
            throw new ServiceException("人工客服会话已结束，无法继续发送消息");
        }
    }

    private void requireSalesmanSessionAccess(Long salesmanUserId, HumanCustomerSession session) {
        requireSalesman(salesmanUserId);
        if ("chatting".equals(session.getStatus())) {
            if (!salesmanUserId.equals(session.getSalesmanUserId())) {
                throw new ServiceException("无权访问该人工客服会话");
            }
            return;
        }
        if ("waiting".equals(session.getStatus()) && session.getSalesmanUserId() == null) {
            return;
        }
        if ("assigned".equals(session.getStatus())
            && (salesmanUserId.equals(session.getSalesmanUserId())
                || isAssignedTimeout(session, LocalDateTime.now()))) {
            return;
        }
        if (session.getSalesmanUserId() == null || !salesmanUserId.equals(session.getSalesmanUserId())) {
            throw new ServiceException("该人工客服会话暂不可接入");
        }
    }

    private void addSalesmanVisibilityCondition(LambdaQueryWrapper<HumanCustomerSession> query,
                                                 Long salesmanUserId, LocalDateTime now) {
        query.eq(HumanCustomerSession::getSalesmanUserId, salesmanUserId)
            .or(nested -> nested.isNull(HumanCustomerSession::getSalesmanUserId)
                .eq(HumanCustomerSession::getStatus, "waiting"))
            .or(nested -> nested.eq(HumanCustomerSession::getStatus, "assigned")
                .and(timeout -> addAssignedTimeoutCondition(timeout, now)));
    }

    private void addAssignedTimeoutCondition(LambdaQueryWrapper<HumanCustomerSession> query, LocalDateTime now) {
        LocalDateTime threshold = now.minusMinutes(assignedWaitTimeoutMinutes);
        query.and(wrapper -> wrapper.and(nested -> nested.isNotNull(HumanCustomerSession::getAssignedAt)
                .le(HumanCustomerSession::getAssignedAt, threshold))
            .or(nested -> nested.isNull(HumanCustomerSession::getAssignedAt)
                .le(HumanCustomerSession::getCreateTime, java.sql.Timestamp.valueOf(threshold))));
    }

    private void addAssignedTimeoutCondition(LambdaUpdateWrapper<HumanCustomerSession> query, LocalDateTime now) {
        LocalDateTime threshold = now.minusMinutes(assignedWaitTimeoutMinutes);
        query.and(wrapper -> wrapper.and(nested -> nested.isNotNull(HumanCustomerSession::getAssignedAt)
                .le(HumanCustomerSession::getAssignedAt, threshold))
            .or(nested -> nested.isNull(HumanCustomerSession::getAssignedAt)
                .le(HumanCustomerSession::getCreateTime, java.sql.Timestamp.valueOf(threshold))));
    }

    private boolean isAssignedTimeout(HumanCustomerSession session, LocalDateTime now) {
        if (!"assigned".equals(session.getStatus())) {
            return false;
        }
        LocalDateTime assignedAt = session.getAssignedAt();
        if (assignedAt == null && session.getCreateTime() != null) {
            assignedAt = session.getCreateTime().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
        }
        return assignedAt != null && !assignedAt.isAfter(now.minusMinutes(assignedWaitTimeoutMinutes));
    }

    private DistUser requireOwner(Long ownerUserId) {
        DistUser owner = distUserService.getById(ownerUserId);
        if (!DistUserIdentitySupport.hasOwnerIdentity(owner)) {
            throw new ServiceException("当前账号不是车主，无法使用人工客服");
        }
        return owner;
    }

    private DistUser requireSalesman(Long salesmanUserId) {
        DistUser salesman = distUserService.getById(salesmanUserId);
        if (salesman == null || salesman.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(salesman.getStatus()) || "left".equals(salesman.getJobStatus())) {
            throw new ServiceException("当前账号不是有效业务员，无法处理人工客服");
        }
        return salesman;
    }

    private long unreadForSalesman(Long salesmanUserId, HumanCustomerSession session) {
        // 公共待接入会话也允许查看上下文，已读游标按业务员隔离后可以准确计算未读数。
        Long lastReadMessageId = sessionReadMapper.selectLastReadMessageId(session.getId(), salesmanUserId);
        LambdaQueryWrapper<HumanCustomerMessage> query = new LambdaQueryWrapper<HumanCustomerMessage>()
            .eq(HumanCustomerMessage::getSessionId, session.getId())
            .eq(HumanCustomerMessage::getSenderType, "owner");
        if (lastReadMessageId != null && lastReadMessageId > 0) {
            query.gt(HumanCustomerMessage::getId, lastReadMessageId);
        }
        Long count = messageMapper.selectCount(query);
        return count == null ? 0L : count;
    }

    private HumanCustomerSessionVO toVo(HumanCustomerSession session, long unreadCount) {
        DistUser owner = distUserService.getById(session.getOwnerUserId());
        DistUser salesman = session.getSalesmanUserId() == null ? null : distUserService.getById(session.getSalesmanUserId());
        HumanCustomerMessage latest = messageMapper.selectOne(new LambdaQueryWrapper<HumanCustomerMessage>()
            .eq(HumanCustomerMessage::getSessionId, session.getId())
            // 系统提示是状态说明，不应覆盖业务员列表中用于判断咨询内容的最后一条真实消息。
            .ne(HumanCustomerMessage::getSenderType, "system")
            .orderByDesc(HumanCustomerMessage::getId)
            .last("LIMIT 1"), false);
        return new HumanCustomerSessionVO(session.getId(), session.getAiConversationId(), session.getOwnerUserId(),
            displayName(owner), owner == null ? null : owner.getPhone(), session.getSalesmanUserId(), displayName(salesman),
            session.getStoreId(), session.getStatus(), latest == null ? null : latest.getContent(), unreadCount,
            session.getLastMessageAt(), session.getAssignedAt(), session.getClosedAt(), session.getCreateTime(),
            isAssignedTimeout(session, LocalDateTime.now()));
    }

    private HumanCustomerMessageVO toMessageVo(HumanCustomerMessage message) {
        return new HumanCustomerMessageVO(message.getId(), message.getSessionId(), message.getSenderType(),
            message.getSenderUserId(), message.getContent(), message.getMessageType(), message.getCreateTime());
    }

    private String displayName(DistUser user) {
        if (user == null) {
            return null;
        }
        return user.getRealName() == null || user.getRealName().isBlank() ? user.getUsername() : user.getRealName();
    }

    private void publish(HumanCustomerSessionEvent.Type type, HumanCustomerSessionVO session,
                         HumanCustomerMessageVO systemMessage) {
        eventPublisher.publishEvent(new HumanCustomerSessionEvent(type, session, systemMessage));
    }

    private String requireContent(String content) {
        if (content == null || content.isBlank()) {
            throw new ServiceException("请输入消息内容");
        }
        String normalized = content.trim();
        if (normalized.length() > MAX_MESSAGE_LENGTH) {
            throw new ServiceException("消息内容不能超过 " + MAX_MESSAGE_LENGTH + " 个字符");
        }
        return normalized;
    }

    private String optionalContent(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        return requireContent(content);
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
