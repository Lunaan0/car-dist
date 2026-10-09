package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.mapper.*;
import com.ruoyi.server.provider.money.*;
import com.ruoyi.server.provider.money.MoneyNotificationVerifier.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.LocalDateTime;
import java.util.*;

/** 接收与可靠入队独立提交；验签失败也保留脱敏审计，不提前确认资金到账。 */
@Service
@RequiredArgsConstructor
public class MoneyCallbackAuditService {
    private final MoneyGatewayProperties properties;
    private final MoneyCallbackReceiptMapper receipts;
    private final MoneyCallbackEventMapper events;

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Long receive(Provider provider, Kind kind, String profileId, MoneyNotificationDigests.Payload payload) {
        if (!properties.isCallbackEnabled()) throw new ServiceException("资金回调处理未启用");
        if (provider == null || kind == null || payload == null || !digest(payload.sha256()) || payload.bytes() < 0) throw new ServiceException("回调摘要无效");
        var receipt = new MoneyCallbackReceipt(); receipt.setProvider(provider.name()); receipt.setNotificationKind(kind.name());
        receipt.setChannelProfileId(profileId != null && profileId.matches("[A-Za-z0-9_-]{1,64}") ? profileId : "invalid-profile");
        receipt.setInputDigest(payload.sha256()); receipt.setInputBytes(payload.bytes()); receipt.setVerificationStatus("NOT_VERIFIED");
        receipt.setResultCode("RECEIVED"); receipt.setReceivedAt(LocalDateTime.now());
        if (receipts.insert(receipt) != 1 || receipt.getId() == null) throw new ServiceException("回调接收审计保存失败");
        return receipt.getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void accept(Long receiptId, Verified verified) {
        if (!properties.isCallbackEnabled() || verified == null || verified.provider() == null || verified.kind() == null
            || verified.profileId() == null || !verified.profileId().matches("[A-Za-z0-9_-]{1,64}")
            || !digest(verified.eventKey()) || !digest(verified.payloadDigest()) || verified.targetId() == null || verified.targetId() <= 0
            || verified.targetNo() == null || !verified.targetNo().matches("[A-Za-z0-9_-]{1,64}")
            || verified.eventType() == null || !verified.eventType().matches("[A-Z_.]{1,40}")) throw new ServiceException("已验证通知参数无效");
        MoneyCallbackReceipt receipt = receipts.lock(receiptId);
        if (receipt == null || !"NOT_VERIFIED".equals(receipt.getVerificationStatus())
            || !verified.provider().name().equals(receipt.getProvider()) || !verified.kind().name().equals(receipt.getNotificationKind())
            || !verified.profileId().equals(receipt.getChannelProfileId())) throw new ServiceException("通知接收上下文不一致");
        var candidate = new MoneyCallbackEvent(); candidate.setEventKey(verified.eventKey()); candidate.setPayloadDigest(verified.payloadDigest());
        candidate.setProvider(verified.provider().name()); candidate.setNotificationKind(verified.kind().name()); candidate.setChannelProfileId(verified.profileId());
        candidate.setTargetId(verified.targetId()); candidate.setTargetNo(verified.targetNo()); candidate.setEventType(verified.eventType());
        candidate.setReceivedAt(LocalDateTime.now()); events.insertIfAbsent(candidate);
        MoneyCallbackEvent event = events.lockByKey(verified.eventKey());
        if (event == null || !Objects.equals(event.getPayloadDigest(), verified.payloadDigest())
            || !Objects.equals(event.getProvider(), candidate.getProvider()) || !Objects.equals(event.getNotificationKind(), candidate.getNotificationKind())
            || !Objects.equals(event.getChannelProfileId(), candidate.getChannelProfileId()) || !Objects.equals(event.getTargetId(), verified.targetId())
            || !Objects.equals(event.getTargetNo(), verified.targetNo()) || !Objects.equals(event.getEventType(), verified.eventType())) {
            throw new MoneyNotificationException(MoneyNotificationException.Code.EVENT_COLLISION);
        }
        boolean duplicate = event.getDeliveryCount() != null && event.getDeliveryCount() > 0;
        long deliveries = event.getDeliveryCount() == null ? 1 : Math.min(Long.MAX_VALUE - 1, event.getDeliveryCount()) + 1;
        if (events.update(null, new LambdaUpdateWrapper<MoneyCallbackEvent>().eq(MoneyCallbackEvent::getId, event.getId())
            .set(MoneyCallbackEvent::getDeliveryCount, deliveries).set(MoneyCallbackEvent::getLastReceivedAt, LocalDateTime.now())) != 1) throw new ServiceException("通知事件审计保存失败");
        if (receipts.update(null, new LambdaUpdateWrapper<MoneyCallbackReceipt>().eq(MoneyCallbackReceipt::getId, receiptId)
            .eq(MoneyCallbackReceipt::getVerificationStatus, "NOT_VERIFIED").set(MoneyCallbackReceipt::getVerificationStatus, "VERIFIED")
            .set(MoneyCallbackReceipt::getEventId, event.getId()).set(MoneyCallbackReceipt::getVerifiedAt, LocalDateTime.now())
            .set(MoneyCallbackReceipt::getResultCode, duplicate ? "DUPLICATE_ACCEPTED" : "ACCEPTED")) != 1) throw new ServiceException("通知接收状态保存失败");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void reject(Long receiptId, String reason) {
        if (receiptId == null) return;
        String safe = Set.of("SIGNATURE_INVALID", "IDENTITY_MISMATCH", "AMOUNT_MISMATCH", "TARGET_NOT_FOUND", "EVENT_INVALID",
            "EVENT_COLLISION", "INPUT_INVALID", "CONFIG_OR_STORAGE_ERROR").contains(String.valueOf(reason)) ? reason : "INPUT_INVALID";
        if (receipts.update(null, new LambdaUpdateWrapper<MoneyCallbackReceipt>().eq(MoneyCallbackReceipt::getId, receiptId)
            .eq(MoneyCallbackReceipt::getVerificationStatus, "NOT_VERIFIED").set(MoneyCallbackReceipt::getVerificationStatus, "REJECTED")
            .set(MoneyCallbackReceipt::getResultCode, safe).set(MoneyCallbackReceipt::getVerifiedAt, LocalDateTime.now())) != 1) throw new ServiceException("通知拒绝审计保存失败");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Claim claim(Long id) {
        if (!properties.isCallbackEnabled()) return null;
        MoneyCallbackEvent event = events.lockById(id); LocalDateTime now = LocalDateTime.now();
        if (event == null || "PROCESSED".equals(event.getProcessStatus()) || event.getNextAttemptAt() == null
            || event.getNextAttemptAt().isAfter(now) || (event.getLeaseUntil() != null && event.getLeaseUntil().isAfter(now))) return null;
        if (!Set.of("PENDING", "RETRY", "PROCESSING").contains(event.getProcessStatus())) throw new ServiceException("通知处理状态无效");
        String token = UUID.randomUUID().toString(); int attempt = event.getAttemptCount() == null ? 1 : Math.min(999_999, Math.max(0, event.getAttemptCount())) + 1;
        if (events.update(null, new LambdaUpdateWrapper<MoneyCallbackEvent>().eq(MoneyCallbackEvent::getId, id)
            .set(MoneyCallbackEvent::getProcessStatus, "PROCESSING").set(MoneyCallbackEvent::getLeaseToken, token)
            .set(MoneyCallbackEvent::getLeaseUntil, now.plusSeconds(120)).set(MoneyCallbackEvent::getAttemptCount, attempt)) != 1) throw new ServiceException("通知租约保存失败");
        event.setAttemptCount(attempt); return new Claim(event, token);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean complete(Claim claim, String outcome) {
        if (outcome == null || !Set.of("PAYMENT_FINAL", "REFUND_SUCCESS", "REFUND_FAILED", "PAYOUT_FINAL").contains(outcome)) throw new ServiceException("通知处理结果无效");
        return events.update(null, owned(claim).set(MoneyCallbackEvent::getProcessStatus, "PROCESSED")
            .set(MoneyCallbackEvent::getResultCode, outcome).set(MoneyCallbackEvent::getProcessedAt, LocalDateTime.now())
            .set(MoneyCallbackEvent::getLeaseToken, null).set(MoneyCallbackEvent::getLeaseUntil, null)) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean retry(Claim claim, String reason) {
        String safe = "TARGET_PENDING".equals(reason) ? reason : "QUERY_OR_SETTLEMENT_ERROR";
        long delay = Math.min(300, 5L << Math.min(6, Math.max(0, claim.event().getAttemptCount() - 1)));
        return events.update(null, owned(claim).set(MoneyCallbackEvent::getProcessStatus, "RETRY")
            .set(MoneyCallbackEvent::getResultCode, safe).set(MoneyCallbackEvent::getNextAttemptAt, LocalDateTime.now().plusSeconds(delay))
            .set(MoneyCallbackEvent::getLeaseToken, null).set(MoneyCallbackEvent::getLeaseUntil, null)) == 1;
    }
    private LambdaUpdateWrapper<MoneyCallbackEvent> owned(Claim claim) {
        if (claim == null || claim.event() == null || claim.event().getId() == null || claim.token() == null) throw new ServiceException("通知租约参数无效");
        return new LambdaUpdateWrapper<MoneyCallbackEvent>().eq(MoneyCallbackEvent::getId, claim.event().getId())
            .eq(MoneyCallbackEvent::getLeaseToken, claim.token()).eq(MoneyCallbackEvent::getProcessStatus, "PROCESSING");
    }
    private boolean digest(String value) { return value != null && value.matches("[0-9a-f]{64}"); }
    public record Claim(MoneyCallbackEvent event, String token) {}
}
