package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

/** 坏消息以消费者与正文摘要为唯一维度聚合，正文只保留受限预览。 */
@Service
public class BusinessEventMalformedMessageService extends ServiceImpl<BusinessEventMalformedMessageMapper, BusinessEventMalformedMessage> {
    private static final int MAX_PREVIEW_LENGTH = 4000;
    private static final int MAX_ERROR_LENGTH = 2000;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String consumerName, String messageId, String routingKey, String queueName, byte[] body, String error) {
        String sha256 = sha256(body);
        LocalDateTime now = LocalDateTime.now();
        BusinessEventMalformedMessage existing = getOne(new LambdaQueryWrapper<BusinessEventMalformedMessage>()
            .eq(BusinessEventMalformedMessage::getConsumerName, consumerName)
            .eq(BusinessEventMalformedMessage::getBodySha256, sha256).last("LIMIT 1"), false);
        if (existing != null) {
            update(new LambdaUpdateWrapper<BusinessEventMalformedMessage>()
                .eq(BusinessEventMalformedMessage::getId, existing.getId())
                .set(BusinessEventMalformedMessage::getMessageId, messageId)
                .set(BusinessEventMalformedMessage::getRoutingKey, routingKey)
                .set(BusinessEventMalformedMessage::getQueueName, queueName)
                .set(BusinessEventMalformedMessage::getErrorMessage, abbreviate(error, MAX_ERROR_LENGTH))
                .set(BusinessEventMalformedMessage::getLastFailedTime, now)
                .set(BusinessEventMalformedMessage::getDeadLetterTime, now)
                .set(BusinessEventMalformedMessage::getRetryCount, (existing.getRetryCount() == null ? 0 : existing.getRetryCount()) + 1));
            return;
        }
        BusinessEventMalformedMessage diagnostic = new BusinessEventMalformedMessage();
        diagnostic.setDiagnosticId(UUID.randomUUID().toString());
        diagnostic.setConsumerName(consumerName);
        diagnostic.setMessageId(messageId);
        diagnostic.setRoutingKey(routingKey);
        diagnostic.setQueueName(queueName);
        diagnostic.setBodySha256(sha256);
        diagnostic.setBodyPreview(abbreviate(new String(body == null ? new byte[0] : body, StandardCharsets.UTF_8), MAX_PREVIEW_LENGTH));
        diagnostic.setErrorMessage(abbreviate(error, MAX_ERROR_LENGTH));
        diagnostic.setFirstFailedTime(now);
        diagnostic.setLastFailedTime(now);
        diagnostic.setDeadLetterTime(now);
        diagnostic.setRetryCount(1);
        try {
            save(diagnostic);
        } catch (DuplicateKeyException ignored) {
            // 同时收到相同坏消息时由唯一键聚合；下一次投递仍会更新计数。
        }
    }

    public IPage<BusinessEventMalformedMessage> page(Integer pageNum, Integer pageSize) {
        return page(new Page<>(Math.max(1, pageNum == null ? 1 : pageNum), Math.max(1, Math.min(100, pageSize == null ? 20 : pageSize))),
            new LambdaQueryWrapper<BusinessEventMalformedMessage>().orderByDesc(BusinessEventMalformedMessage::getLastFailedTime));
    }

    private String sha256(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body == null ? new byte[0] : body));
        } catch (Exception exception) {
            throw new IllegalStateException("计算坏消息摘要失败", exception);
        }
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
