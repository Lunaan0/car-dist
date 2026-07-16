package com.ruoyi.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.agent.entity.AgentConversation;
import com.ruoyi.agent.entity.AgentMessage;
import com.ruoyi.agent.mapper.AgentConversationMapper;
import com.ruoyi.agent.mapper.AgentMessageMapper;
import com.ruoyi.agent.model.AgentContextMessage;
import com.ruoyi.agent.model.AgentUserProfile;
import com.ruoyi.agent.service.IAgentConversationService;
import com.ruoyi.agent.service.IAgentConversationSummaryService;
import com.ruoyi.agent.service.AgentConversationLock;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 管理 MySQL 会话历史与 Redis 短期上下文。 */
@Service
public class AgentConversationServiceImpl implements IAgentConversationService {

    private static final int CONTEXT_SIZE = 8;
    private static final int CONTEXT_TTL_HOURS = 24;
    private static final Logger log = LoggerFactory.getLogger(AgentConversationServiceImpl.class);

    private final AgentConversationMapper conversationMapper;
    private final AgentMessageMapper messageMapper;
    private final RedisCache redisCache;
    private final IDistUserService distUserService;
    private final IAgentConversationSummaryService conversationSummaryService;
    private final AgentConversationLock conversationLock;
    private final TaskExecutor taskExecutor;

    public AgentConversationServiceImpl(AgentConversationMapper conversationMapper,
                                        AgentMessageMapper messageMapper,
                                        RedisCache redisCache,
                                        IDistUserService distUserService,
                                        IAgentConversationSummaryService conversationSummaryService,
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
        writeContext(resolvedConversationId, history, new AgentContextMessage("user", content));
        return new ConversationTurn(resolvedConversationId, history, profile, memorySummary, userMessageId);
    }

    @Override
    public void completeAssistant(String conversationId, Long userId, Long userMessageId, String content) {
        List<AgentContextMessage> context = loadContext(conversationId);
        updateMessageStatus(userMessageId, "completed");
        saveMessage(conversationId, userId, "assistant", content, "completed");
        writeContext(conversationId, context, new AgentContextMessage("assistant", content));
        scheduleMemorySummary(conversationId);
    }

    @Override
    public void failAssistant(String conversationId, Long userId, Long userMessageId, String content) {
        updateMessageStatus(userMessageId, "failed");
        saveMessage(conversationId, userId, "assistant", content, "failed");
        redisCache.deleteObject(contextKey(conversationId));
    }

    @Override
    public void cancelAssistant(String conversationId, Long userId, Long userMessageId, String content) {
        updateMessageStatus(userMessageId, "cancelled");
        saveMessage(conversationId, userId, "assistant", content, "cancelled");
        // 取消轮次不应进入下一轮模型上下文，删除缓存后会从 MySQL 的 completed 消息重新构建。
        redisCache.deleteObject(contextKey(conversationId));
    }

    private String resolveConversation(Long userId, String conversationId, String content) {
        String id = conversationId == null || conversationId.isBlank() ? UUID.randomUUID().toString() : conversationId;
        AgentConversation conversation = conversationMapper.selectById(id);
        if (conversation == null) {
            createConversation(id, userId, content);
        } else if (!Objects.equals(conversation.getUserId(), userId)) {
            throw new ServiceException("无权访问该会话");
        }
        return id;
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
        AgentMessage message = new AgentMessage();
        message.setId(messageId);
        message.setMessageStatus(status);
        messageMapper.updateById(message);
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
