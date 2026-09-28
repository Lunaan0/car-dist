package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.DistContractProviderCallbackEvent;
import com.ruoyi.server.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.server.mapper.DistContractProviderCallbackEventMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** 电子签回调的数据库幂等台账；Redis 只负责短期并发锁，数据库负责可审计事实。 */
@Service
@RequiredArgsConstructor
public class ContractProviderCallbackEventService {
    public static final String PROVIDER_CODE = "qizong";
    public static final String RECEIVED = "RECEIVED";
    public static final String PROCESSED = "PROCESSED";
    public static final String FAILED = "FAILED";

    private final DistContractProviderCallbackEventMapper mapper;

    /**
     * 注册消息并返回是否已经处理过。相同消息号但业务正文摘要不同必须拒绝，防止覆盖审计事实。
     * 企宗的投递重试计数已由提供方适配器从摘要中排除。
     */
    @Transactional(rollbackFor = Exception.class)
    public Claim register(ElectronicContractCallbackDTO callback) {
        return register(callback, null);
    }

    /** 注册消息并同时固化已完成关联校验得到的合同编号。 */
    @Transactional(rollbackFor = Exception.class)
    public Claim register(ElectronicContractCallbackDTO callback, Long contractRecordId) {
        if (callback == null || blank(callback.getMessageId()) || blank(callback.getRawBodySha256())) {
            throw new ServiceException("企宗回调缺少消息号或正文摘要");
        }
        String messageId = callback.getMessageId().trim();
        DistContractProviderCallbackEvent existing = mapper.selectForUpdate(PROVIDER_CODE, messageId);
        if (existing != null) {
            boolean lateDeliveryAfterFlowRegistration = contractRecordId != null
                && existing.getContractRecordId() == null
                && FAILED.equals(existing.getProcessStatus())
                && "电子签流程尚未登记".equals(existing.getFailureReason())
                && java.util.Objects.equals(existing.getFlowId(), callback.getFlowId())
                && existing.getProviderStatus() != null
                && existing.getProviderStatus().equalsIgnoreCase(callback.getFlowStatus());
            boolean callbackDigestChanged = !callback.getRawBodySha256()
                .equalsIgnoreCase(existing.getCallbackDigest());
            if (callbackDigestChanged && !lateDeliveryAfterFlowRegistration) {
                throw new ServiceException("同一企宗 msgId 对应不同回调正文");
            }
            if (PROCESSED.equals(existing.getProcessStatus())) {
                // 旧版本可能先标记完成、后补写关联合同；重复回调仍应修复这个最小审计字段，
                // 但绝不重新推进合同状态机。
                if (existing.getContractRecordId() == null && contractRecordId != null) {
                    mapper.update(null, new LambdaUpdateWrapper<DistContractProviderCallbackEvent>()
                        .eq(DistContractProviderCallbackEvent::getId, existing.getId())
                        .set(DistContractProviderCallbackEvent::getContractRecordId, contractRecordId));
                    existing.setContractRecordId(contractRecordId);
                }
                return new Claim(existing, true);
            }
            mapper.update(null, new LambdaUpdateWrapper<DistContractProviderCallbackEvent>()
                .eq(DistContractProviderCallbackEvent::getId, existing.getId())
                .set(lateDeliveryAfterFlowRegistration, DistContractProviderCallbackEvent::getCallbackDigest,
                    callback.getRawBodySha256())
                .set(contractRecordId != null, DistContractProviderCallbackEvent::getContractRecordId, contractRecordId)
                .set(DistContractProviderCallbackEvent::getProcessStatus, RECEIVED)
                .set(DistContractProviderCallbackEvent::getFailureReason, null)
                .set(DistContractProviderCallbackEvent::getReceivedAt, LocalDateTime.now()));
            existing.setProcessStatus(RECEIVED);
            existing.setFailureReason(null);
            existing.setReceivedAt(LocalDateTime.now());
            return new Claim(existing, false);
        }
        DistContractProviderCallbackEvent event = new DistContractProviderCallbackEvent();
        event.setProviderCode(PROVIDER_CODE);
        event.setMessageId(messageId);
        event.setFlowId(callback.getFlowId());
        event.setContractRecordId(contractRecordId);
        event.setCallbackDigest(callback.getRawBodySha256());
        event.setProviderStatus(callback.getFlowStatus());
        event.setProcessStatus(RECEIVED);
        event.setReceivedAt(LocalDateTime.now());
        try {
            mapper.insert(event);
            return new Claim(event, false);
        } catch (DuplicateKeyException duplicate) {
            // 并发请求可能在 SELECT 后先插入；重新读取并按相同摘要规则处理。
            DistContractProviderCallbackEvent concurrent = mapper.selectForUpdate(PROVIDER_CODE, messageId);
            if (concurrent == null || !callback.getRawBodySha256().equalsIgnoreCase(concurrent.getCallbackDigest())) {
                throw new ServiceException("企宗回调消息号并发冲突或正文不一致");
            }
            return new Claim(concurrent, PROCESSED.equals(concurrent.getProcessStatus()));
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void markProcessed(Long id, Long contractRecordId, String providerStatus) {
        if (id == null) return;
        mapper.update(null, new LambdaUpdateWrapper<DistContractProviderCallbackEvent>()
            .eq(DistContractProviderCallbackEvent::getId, id)
            .set(DistContractProviderCallbackEvent::getContractRecordId, contractRecordId)
            .set(DistContractProviderCallbackEvent::getProviderStatus, providerStatus)
            .set(DistContractProviderCallbackEvent::getProcessStatus, PROCESSED)
            .set(DistContractProviderCallbackEvent::getProcessedAt, LocalDateTime.now())
            .set(DistContractProviderCallbackEvent::getFailureReason, null));
    }

    @Transactional(rollbackFor = Exception.class)
    public void markFailed(Long id, String reason) {
        if (id == null) return;
        String message = reason == null ? "未知处理失败" : reason.trim();
        if (message.length() > 500) message = message.substring(0, 500);
        mapper.update(null, new LambdaUpdateWrapper<DistContractProviderCallbackEvent>()
            .eq(DistContractProviderCallbackEvent::getId, id)
            .set(DistContractProviderCallbackEvent::getProcessStatus, FAILED)
            .set(DistContractProviderCallbackEvent::getProcessedAt, null)
            .set(DistContractProviderCallbackEvent::getFailureReason, message));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public record Claim(DistContractProviderCallbackEvent event, boolean duplicate) {
    }
}
