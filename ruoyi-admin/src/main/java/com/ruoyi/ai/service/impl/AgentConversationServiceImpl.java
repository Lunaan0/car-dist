package com.ruoyi.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.ai.entity.po.AgentConversation;
import com.ruoyi.ai.entity.po.AgentMessage;
import com.ruoyi.ai.mapper.AgentConversationMapper;
import com.ruoyi.ai.mapper.AgentMessageMapper;
import com.ruoyi.ai.entity.domain.AgentContextMessage;
import com.ruoyi.ai.entity.domain.AgentUserProfile;
import com.ruoyi.ai.entity.vo.AgentMessageVO;
import com.ruoyi.ai.entity.vo.AgentTodayConversationVO;
import com.ruoyi.ai.service.IAgentConversationService;
import com.ruoyi.ai.helper.AgentConversationSummaryHelper;
import com.ruoyi.ai.utils.AgentConversationLock;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 管理 MySQL 会话历史与 Redis 短期上下文。 */
@Service
public class AgentConversationServiceImpl implements IAgentConversationService {

    private static final int CONTEXT_SIZE = 8;
    private static final int CONTEXT_TTL_HOURS = 24;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Logger log = LoggerFactory.getLogger(AgentConversationServiceImpl.class);

    private final AgentConversationMapper conversationMapper;
    private final AgentMessageMapper messageMapper;
    private final RedisCache redisCache;
    private final IDistUserService distUserService;
    private final AgentConversationSummaryHelper conversationSummaryService;
    private final AgentConversationLock conversationLock;
    private final TaskExecutor taskExecutor;

    public AgentConversationServiceImpl(AgentConversationMapper conversationMapper,
                                        AgentMessageMapper messageMapper,
                                        RedisCache redisCache,
                                        IDistUserService distUserService,
                                        AgentConversationSummaryHelper conversationSummaryService,
                                        AgentConversationLock conversationLock,
                                        @Qualifier("threadPoolTaskExecutor") TaskExecutor taskExecutor) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.redisCache = redisCache;
        this.distUserService = distUserService;
        this.conversationSummaryService = conversationSummaryService;
        this.conversationLock = conversationLock;
        this.taskExecutor = taskExecutor;
    }

    @Override
    public ConversationTurn openTurn(Long userId, String conversationId, String content) {
        String resolvedConversationId = resolveConversation(userId, conversationId, content);
        List<AgentContextMessage> history = loadContext(resolvedConversationId);
        AgentUserProfile profile = refreshUserProfile(userId);
        String memorySummary = loadMemorySummary(resolvedConversationId);

        Long userMessageId = saveMessage(resolvedConversationId, userId, "user", content, "pending");
        // 先预留 assistant 行，流式事件可以携带稳定的消息 ID；断线、失败和取消只更新状态，
        // 不再通过重复 insert 产生多条代表同一轮请求的 assistant 记录。
        Long assistantMessageId = saveMessage(resolvedConversationId, userId, "assistant", "", "pending");
        writeContext(resolvedConversationId, history, new AgentContextMessage("user", content));
        return new ConversationTurn(resolvedConversationId, history, profile, memorySummary,
            userMessageId, assistantMessageId);
    }

    @Override
    public AgentTodayConversationVO getTodayConversation(Long userId) {
        AgentConversation conversation = findTodayConversation(userId);
        if (conversation == null) {
            return null;
        }
        return toConversationVo(userId, conversation);
    }

    @Override
    public AgentTodayConversationVO getConversation(Long userId, String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            throw new ServiceException("会话标识不能为空");
        }
        AgentConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new ServiceException("AI 会话不存在");
        }
        if (!Objects.equals(conversation.getUserId(), userId)) {
            // 归属不一致通常来自客户端切换账号后仍携带旧 conversationId。
            // 只记录服务端用户 ID，不记录 token 或消息正文，便于定位身份链路又不扩大敏感信息暴露。
            log.warn("AI 会话归属校验失败，conversationId={}, requestUserId={}, ownerUserId={}",
                conversationId, userId, conversation.getUserId());
            throw new ServiceException("无权访问该 AI 会话");
        }
        return toConversationVo(userId, conversation);
    }

    private AgentTodayConversationVO toConversationVo(Long userId, AgentConversation conversation) {
        List<AgentMessageVO> messages = messageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getConversationId, conversation.getId())
                .eq(AgentMessage::getUserId, userId)
                // 用户已发送的问题和停止前生成的部分回答都保留在历史中；
                // cancelled 内容不会进入下一轮模型上下文，空 assistant 由客户端过滤。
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
        return new AgentTodayConversationVO(conversation.getId(), messages);
    }

    @Override
    public void completeAssistant(String conversationId, Long userId, Long userMessageId, String content) {
        completeAssistant(conversationId, userId, userMessageId, null, content);
    }

    @Override
    public void completeAssistant(String conversationId, Long userId, Long userMessageId,
                                  Long assistantMessageId, String content) {
        List<AgentContextMessage> context = loadContext(conversationId);
        updateMessageStatus(userMessageId, "completed");
        updateAssistantMessage(conversationId, userId, assistantMessageId, content, "completed");
        writeContext(conversationId, context, new AgentContextMessage("assistant", content));
        scheduleMemorySummary(conversationId);
    }

    @Override
    public void failAssistant(String conversationId, Long userId, Long userMessageId, String content) {
        failAssistant(conversationId, userId, userMessageId, null, content);
    }

    @Override
    public void failAssistant(String conversationId, Long userId, Long userMessageId,
                              Long assistantMessageId, String content) {
        updateMessageStatus(userMessageId, "failed");
        updateAssistantMessage(conversationId, userId, assistantMessageId, content, "failed");
        redisCache.deleteObject(contextKey(conversationId));
    }

    @Override
    public void cancelAssistant(String conversationId, Long userId, Long userMessageId, String content) {
        cancelAssistant(conversationId, userId, userMessageId, null, content);
    }

    @Override
    public void cancelAssistant(String conversationId, Long userId, Long userMessageId,
                                Long assistantMessageId, String content) {
        updateMessageStatus(userMessageId, "cancelled");
        updateAssistantMessage(conversationId, userId, assistantMessageId, content, "cancelled");
        // 取消轮次不应进入下一轮模型上下文，删除缓存后会从 MySQL 的 completed 消息重新构建。
        redisCache.deleteObject(contextKey(conversationId));
    }

    private String resolveConversation(Long userId, String conversationId, String content) {
        AgentConversation requested = conversationId == null || conversationId.isBlank()
            ? null : conversationMapper.selectById(conversationId);
        if (conversationId != null && !conversationId.isBlank() && requested == null) {
            throw new ServiceException("AI 会话不存在");
        }
        if (requested != null && !Objects.equals(requested.getUserId(), userId)) {
            log.warn("AI 会话续聊归属校验失败，conversationId={}, requestUserId={}, ownerUserId={}",
                conversationId, userId, requested.getUserId());
            throw new ServiceException("无权访问该会话");
        }
        // 客户端明确携带的会话 ID 代表用户要继续原会话，不能因为跨天而切换到另一条会话。
        if (requested != null) {
            return requested.getId();
        }

        /*
         * 客户端可能因缓存、页面跨午夜停留或旧版本没有恢复接口而不传 ID，或者继续携带昨天的 ID。
         * 两种情况都以服务端北京时间为准复用当天会话，确保自然日内只有一条连续对话。
         */
        AgentConversation today = findTodayConversation(userId);
        if (today != null) {
            return today.getId();
        }
        String id = UUID.randomUUID().toString();
        createConversation(id, userId, content);
        return id;
    }

    private AgentConversation findTodayConversation(Long userId) {
        Date start = Date.from(LocalDate.now(BUSINESS_ZONE).atStartOfDay(BUSINESS_ZONE).toInstant());
        Date end = Date.from(LocalDate.now(BUSINESS_ZONE).plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant());
        return conversationMapper.selectOne(new LambdaQueryWrapper<AgentConversation>()
            .eq(AgentConversation::getUserId, userId)
            .ge(AgentConversation::getCreateTime, start)
            .lt(AgentConversation::getCreateTime, end)
            .orderByDesc(AgentConversation::getLastMessageAt)
            .last("LIMIT 1"), false);
    }

    private void createConversation(String id, Long userId, String content) {
        AgentConversation conversation = new AgentConversation();
        conversation.setId(id);
        conversation.setUserId(userId);
        conversation.setTitle(content.length() > 100 ? content.substring(0, 100) : content);
        conversation.setStatus("active");
        conversation.setLastMessageAt(LocalDateTime.now());
        conversationMapper.insert(conversation);
    }

    private Long saveMessage(String conversationId, Long userId, String role, String content, String status) {
        AgentMessage message = new AgentMessage();
        message.setConversationId(conversationId);
        message.setUserId(userId);
        message.setRole(role);
        message.setContent(content);
        message.setMessageStatus(status);
        messageMapper.insert(message);

        AgentConversation conversation = new AgentConversation();
        conversation.setId(conversationId);
        conversation.setLastMessageAt(LocalDateTime.now());
        conversationMapper.updateById(conversation);
        return message.getId();
    }

    private void updateMessageStatus(Long messageId, String status) {
        if (messageId == null) {
            return;
        }
        AgentMessage existing = messageMapper.selectById(messageId);
        if (existing != null && existing.getMessageStatus() != null
            && !"pending".equals(existing.getMessageStatus())) {
            // 终态回调可能因响应取消、网络重试重复到达，不能把 completed 降级为 failed/cancelled。
            return;
        }
        AgentMessage message = new AgentMessage();
        message.setId(messageId);
        message.setMessageStatus(status);
        messageMapper.updateById(message);
    }

    /**
     * 更新本轮预留的 assistant 行。兼容部署前已经创建、但尚未完成的旧请求：
     * 找不到 pending 行时才补写一条，避免发布过程中丢失最终回答。
     */
    private void updateAssistantMessage(String conversationId, Long userId, Long assistantMessageId,
                                        String content, String status) {
        String normalizedContent = content == null ? "" : content;
        AgentMessage pending = assistantMessageId == null ? null : messageMapper.selectOne(
            new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getId, assistantMessageId)
                .eq(AgentMessage::getConversationId, conversationId)
                .eq(AgentMessage::getUserId, userId)
                .eq(AgentMessage::getRole, "assistant"), false);
        if (pending == null) {
            pending = messageMapper.selectOne(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getConversationId, conversationId)
                .eq(AgentMessage::getUserId, userId)
                .eq(AgentMessage::getRole, "assistant")
                .eq(AgentMessage::getMessageStatus, "pending")
                .orderByDesc(AgentMessage::getId)
                .last("LIMIT 1"), false);
        }
        if (pending == null) {
            // 兼容发布前已经落库的请求：重复终态回调不能再插入第二条 assistant 消息。
            AgentMessage terminal = messageMapper.selectOne(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getConversationId, conversationId)
                .eq(AgentMessage::getUserId, userId)
                .eq(AgentMessage::getRole, "assistant")
                .in(AgentMessage::getMessageStatus, List.of("completed", "failed", "cancelled"))
                .orderByDesc(AgentMessage::getId)
                .last("LIMIT 1"), false);
            if (terminal != null) {
                log.debug("assistant 终态已存在，跳过重复落库，conversationId={}, assistantMessageId={}, existingMessageId={}, status={}",
                    conversationId, assistantMessageId, terminal.getId(), terminal.getMessageStatus());
                return;
            }
            saveMessage(conversationId, userId, "assistant", normalizedContent, status);
            return;
        }
        // 终态记录只允许幂等重复写入，不能被后续的失败/取消回调降级覆盖。
        if (!"pending".equals(pending.getMessageStatus())) {
            return;
        }
        AgentMessage update = new AgentMessage();
        update.setId(pending.getId());
        update.setContent(normalizedContent);
        update.setMessageStatus(status);
        messageMapper.updateById(update);
        AgentConversation conversation = new AgentConversation();
        conversation.setId(conversationId);
        conversation.setLastMessageAt(LocalDateTime.now());
        conversationMapper.updateById(conversation);
    }

    private List<AgentContextMessage> loadContext(String conversationId) {
        List<AgentContextMessage> cached = redisCache.getCacheObject(contextKey(conversationId));
        if (cached != null) {
            return cached;
        }
        List<AgentMessage> messages = new ArrayList<>(messageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
            .eq(AgentMessage::getConversationId, conversationId)
            .eq(AgentMessage::getMessageStatus, "completed")
            .orderByDesc(AgentMessage::getId)
            .last("limit " + CONTEXT_SIZE)));
        Collections.reverse(messages);
        return messages.stream().map(item -> new AgentContextMessage(item.getRole(), item.getContent())).toList();
    }

    private void writeContext(String conversationId,
                              List<AgentContextMessage> existingContext,
                              AgentContextMessage message) {
        List<AgentContextMessage> context = new ArrayList<>(existingContext);
        context.add(message);
        if (context.size() > CONTEXT_SIZE) {
            context = new ArrayList<>(context.subList(context.size() - CONTEXT_SIZE, context.size()));
        }
        redisCache.setCacheObject(contextKey(conversationId), context, CONTEXT_TTL_HOURS, TimeUnit.HOURS);
    }

    /**
     * 摘要在独立线程处理，SSE 的 complete 事件不等待额外的大模型调用。
     * 同会话已有摘要任务时直接跳过，下一次成功回答会补偿尚未归档的消息。
     */
    private void scheduleMemorySummary(String conversationId) {
        try {
            taskExecutor.execute(() -> {
                AgentConversationLock.LockHandle lock = conversationLock.tryAcquireSummary(conversationId);
                if (lock == null) {
                    return;
                }
                try {
                    refreshMemorySummary(conversationId);
                } finally {
                    lock.close();
                }
            });
        } catch (RuntimeException exception) {
            // 摘要可以由后续轮次补偿，线程池拒绝任务不能反向破坏已完成的客服回答。
            log.warn("会话长期记忆任务提交失败，conversationId={}", conversationId, exception);
        }
    }

    /** 将超出最近四轮窗口的已完成消息压缩为长期记忆。 */
    private void refreshMemorySummary(String conversationId) {
        List<AgentMessage> messages = messageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
            .eq(AgentMessage::getConversationId, conversationId)
            .eq(AgentMessage::getMessageStatus, "completed")
            .orderByAsc(AgentMessage::getId));
        if (messages.size() <= CONTEXT_SIZE) {
            return;
        }
        AgentConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            return;
        }
        List<AgentMessage> archivedMessages = messages.subList(0, messages.size() - CONTEXT_SIZE);
        long summarizedId = conversation.getSummaryMessageId() == null ? 0L : conversation.getSummaryMessageId();
        List<AgentMessage> incrementalMessages = archivedMessages.stream()
            .filter(message -> message.getId() != null && message.getId() > summarizedId)
            .toList();
        if (incrementalMessages.isEmpty()) {
            return;
        }
        try {
            List<AgentContextMessage> contents = incrementalMessages.stream()
                .map(message -> new AgentContextMessage(message.getRole(), message.getContent()))
                .toList();
            String summary = conversationSummaryService.summarize(conversation.getMemorySummary(), contents);
            if (summary == null || summary.isBlank()) {
                return;
            }
            AgentConversation update = new AgentConversation();
            update.setId(conversationId);
            update.setMemorySummary(summary);
            update.setSummaryMessageId(incrementalMessages.get(incrementalMessages.size() - 1).getId());
            conversationMapper.updateById(update);
            // Redis 只作为读取加速层，不设置过期；会话摘要的最终来源始终是 MySQL。
            redisCache.setCacheObject(memorySummaryKey(conversationId), summary);
        } catch (RuntimeException exception) {
            log.warn("会话长期记忆更新失败，conversationId={}", conversationId, exception);
        }
    }

    private String loadMemorySummary(String conversationId) {
        String cached = redisCache.getCacheObject(memorySummaryKey(conversationId));
        AgentConversation conversation = conversationMapper.selectById(conversationId);
        String summary = cached != null ? cached : conversation == null ? "" : conversation.getMemorySummary();
        if (summary != null && !summary.isBlank()) {
            redisCache.setCacheObject(memorySummaryKey(conversationId), summary);
        }
        return appendUnsummarizedHistory(conversationId, conversation, summary);
    }

    /**
     * 摘要异步生成期间，把刚离开四轮窗口的少量原文临时补入上下文。
     * 只补充最近四条待摘要消息，既覆盖“刚超过四轮立即追问”的场景，也限制模型输入长度。
     */
    private String appendUnsummarizedHistory(String conversationId,
                                             AgentConversation conversation,
                                             String summary) {
        List<AgentMessage> recentMessages = new ArrayList<>(messageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
            .eq(AgentMessage::getConversationId, conversationId)
            .eq(AgentMessage::getMessageStatus, "completed")
            .orderByDesc(AgentMessage::getId)
            .last("limit " + (CONTEXT_SIZE + 4))));
        if (recentMessages.size() <= CONTEXT_SIZE) {
            return summary;
        }
        Collections.reverse(recentMessages);
        long summarizedId = conversation == null || conversation.getSummaryMessageId() == null
            ? 0L : conversation.getSummaryMessageId();
        List<AgentMessage> pendingSummaryMessages = recentMessages
            .subList(0, recentMessages.size() - CONTEXT_SIZE)
            .stream()
            .filter(message -> message.getId() != null && message.getId() > summarizedId)
            .toList();
        if (pendingSummaryMessages.isEmpty()) {
            return summary;
        }
        StringBuilder builder = new StringBuilder(summary == null ? "" : summary);
        builder.append("\n\n摘要尚未覆盖的较早消息：\n");
        for (AgentMessage message : pendingSummaryMessages) {
            builder.append('[').append(message.getRole()).append("] ")
                .append(message.getContent()).append('\n');
        }
        return builder.toString();
    }

    private AgentUserProfile refreshUserProfile(Long userId) {
        DistUser user = distUserService.getById(userId);
        AgentUserProfile profile = new AgentUserProfile(userId,
            user == null ? "" : user.getUsername(), user == null ? "" : user.getPromotionCode());
        // 用户基础档案不设置过期时间；每次会话启动时覆盖刷新，避免长期缓存陈旧资料。
        redisCache.setCacheObject(userProfileKey(userId), profile);
        return profile;
    }

    private String contextKey(String conversationId) {
        return "agent:context:" + conversationId;
    }

    private String memorySummaryKey(String conversationId) {
        return "agent:conversation-summary:" + conversationId;
    }

    private String userProfileKey(Long userId) {
        return "agent:user-profile:" + userId;
    }
}
