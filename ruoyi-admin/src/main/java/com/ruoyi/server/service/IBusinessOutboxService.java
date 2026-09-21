package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;

import com.baomidou.mybatisplus.core.metadata.IPage;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.fasterxml.jackson.core.JsonProcessingException;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.ruoyi.server.entity.domain.BusinessOutbox;

import com.ruoyi.server.enums.PaymentBizType;

import com.ruoyi.server.mapper.BusinessOutboxMapper;

import com.ruoyi.server.mq.BusinessEventTypes;

import com.ruoyi.common.exception.ServiceException;

import lombok.RequiredArgsConstructor;

import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DuplicateKeyException;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.UUID;

import com.baomidou.mybatisplus.extension.service.IService;

/** BusinessOutbox 表的 MyBatis-Plus 服务契约。 */
public interface IBusinessOutboxService extends IService<BusinessOutbox> {
    String STATUS_PENDING = "pending";
    String STATUS_PUBLISHED = "published";
    String STATUS_DEAD_LETTER = "dead_letter";
    String STATUS_SUCCEEDED = "succeeded";
    String STATUS_RETRY_REQUESTED = "retry_requested";
    BusinessOutbox appendPaymentCompleted(PaymentBizType bizType, Long bizId, Long transactionId, String tradeNo, Long amountCents, LocalDateTime occurredAt);
    BusinessOutbox appendPaymentRefunded(PaymentBizType bizType, Long bizId, Long transactionId, String tradeNo, String refundNo, Long amountCents, LocalDateTime occurredAt, LocalDateTime originalPaidAt);
    BusinessOutbox appendPersonalScenePublish(String aggregateType, Long aggregateId, String sceneCode, Long receiverUserId, String outId, String title, String content, String businessTargetType, Long businessOrderId);
    BusinessOutbox appendPersonalSceneTemplatePublish(String aggregateType, Long aggregateId, String sceneCode, Long receiverUserId, String outId, Map<String, String> templateParams, String businessTargetType, Long businessOrderId);
    BusinessOutbox append(String aggregateType, Long aggregateId, String eventType, String idempotencyKey, Map<String, Object> payload);
    List<BusinessOutbox> listMqPending(int limit, java.util.Set<String> migratedEventTypes);
    List<BusinessOutbox> listLegacyPending(int limit, java.util.Set<String> migratedEventTypes);
    String tryClaimForMq(Long id);
    boolean markMqPublished(Long id, String claimToken);
    boolean markMqRetry(Long id, String claimToken, String error);
    boolean markMqDeadLetter(Long id, String claimToken, String error);
    String tryClaimForLegacy(Long id);
    boolean markLegacySucceeded(Long id, String claimToken);
    boolean markLegacyRetry(Long id, String claimToken, String error);
    boolean retryDeadLetter(Long id);
    boolean markMqRetryRequested(Long id);
    boolean markMqPublishedFromRetryRequest(Long id);
    boolean markMqRetryRequestDeadLetter(Long id, String error);
    BusinessOutbox getByEventId(String eventId);
    List<BusinessOutbox> listAggregatePredecessors(String aggregateType, Long aggregateId, Long aggregateSequence);
    List<BusinessOutbox> listPublishedPredecessors(String aggregateType, Long aggregateId, Long aggregateSequence);
    List<BusinessOutbox> listByAggregate(String aggregateType, Long aggregateId, int limit);
    IPage<BusinessOutbox> pageDeadLetters(Integer pageNum, Integer pageSize);
}
