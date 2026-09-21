package com.ruoyi.server.service;

import com.ruoyi.server.entity.vo.ContractArchiveVO;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 合同归档状态的独立事务协调器。
 *
 * <p>合同归档包含远程下载、PDF 校验和对象存储上传等耗时外部 I/O。归档处理权必须先独立提交，
 * 这样消费者在上传过程中异常退出时，其他实例不会并发重复归档；同时又不能让外层消费事务持有
 * 合同记录行锁。处理租约到期后允许重新认领，避免进程在 ACK 前退出使合同永久停留在处理中。</p>
 */
@Service
@RequiredArgsConstructor
public class ContractArchiveStateService {
    /**
     * archive_claim_token 与 archive_claim_until 共同构成租约；nextRetryAt 只表达 failed 后的业务退避。
     * 时间与 MQ 消费租约保持同一数量级：正常归档不应接近该时长；发生进程中断时，
     * 后续消息会在租约到期后重新认领，而不是无限等待人工干预。
     */
    private static final long PROCESSING_LEASE_MINUTES = 5L;

    private final DistContractSignRecordMapper contractMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ArchiveClaim tryClaim(Long recordId) {
        DistContractSignRecord record = requireRecord(recordId);
        LocalDateTime now = LocalDateTime.now();
        if ("ready".equals(record.getArchiveStatus())) {
            return ArchiveClaim.ready(record);
        }
        if (record.getContractStatus() != ContractStatus.SIGNED) {
            throw new ServiceException("合同尚未完成签署，不能执行归档");
        }
        if ("processing".equals(record.getArchiveStatus())
                && record.getArchiveClaimUntil() != null
                && record.getArchiveClaimUntil().isAfter(now)) {
            return ArchiveClaim.deferred(record);
        }
        if (!List.of("pending", "failed", "processing").contains(record.getArchiveStatus())) {
            throw new ServiceException("当前合同归档状态不允许执行归档：" + record.getArchiveStatus());
        }

        String claimToken = UUID.randomUUID().toString();
        int claimed = contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, recordId)
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
                .and(wrapper -> wrapper.in(DistContractSignRecord::getArchiveStatus, List.of("pending", "failed"))
                        .or()
                        .eq(DistContractSignRecord::getArchiveStatus, "processing")
                        .and(lease -> lease.isNull(DistContractSignRecord::getArchiveClaimUntil)
                                .or()
                                .le(DistContractSignRecord::getArchiveClaimUntil, now)))
                .set(DistContractSignRecord::getArchiveStatus, "processing")
                .set(DistContractSignRecord::getArchiveClaimToken, claimToken)
                .set(DistContractSignRecord::getArchiveClaimUntil, now.plusMinutes(PROCESSING_LEASE_MINUTES)));
        if (claimed == 1) {
            return ArchiveClaim.claimed(requireRecord(recordId), claimToken);
        }

        // CAS 失败说明有其他实例刚刚完成或正在处理。重新读取后只延后当前消息，绝不重复归档。
        DistContractSignRecord latest = requireRecord(recordId);
        if ("ready".equals(latest.getArchiveStatus())) {
            return ArchiveClaim.ready(latest);
        }
        return ArchiveClaim.deferred(latest);
    }

    /**
     * 归档失败必须在独立事务中写回 failed 状态。外层消费者随后会抛出异常并回滚消费成功标记，
     * 但不能把这条面向用户和运维的失败原因一起回滚掉。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markFailed(Long recordId, String claimToken, Integer currentRetryCount, RuntimeException exception) {
        int nextRetryCount = (currentRetryCount == null ? 0 : currentRetryCount) + 1;
        long delayMinutes = Math.min(60L, 1L << Math.min(nextRetryCount, 6));
        return contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getId, recordId)
                .eq(DistContractSignRecord::getArchiveStatus, "processing")
                .eq(DistContractSignRecord::getArchiveClaimToken, claimToken)
                .set(DistContractSignRecord::getArchiveStatus, "failed")
                .set(DistContractSignRecord::getArchiveRetryCount, nextRetryCount)
                .set(DistContractSignRecord::getArchiveNextRetryAt, LocalDateTime.now().plusMinutes(delayMinutes))
                .set(DistContractSignRecord::getArchiveError, truncate(exception.getMessage(), 450))
                .set(DistContractSignRecord::getArchiveClaimToken, null)
                .set(DistContractSignRecord::getArchiveClaimUntil, null)) == 1;
    }

    /**
     * 历史模拟合同可读版本升级不应把已经可下载的合同改成 processing。这里仅抢占独立 token，
     * 下载接口仍会返回旧归档；只有持有 token 的实例才可替换为新渲染版本。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ArchiveClaim tryClaimPresentationUpgrade(Long recordId, String targetRenderVersion) {
        DistContractSignRecord record = requireRecord(recordId);
        LocalDateTime now = LocalDateTime.now();
        if (record.getContractStatus() != ContractStatus.SIGNED || !"ready".equals(record.getArchiveStatus())
            || targetRenderVersion.equals(record.getArchiveRenderVersion())) {
            return ArchiveClaim.ready(record);
        }
        if (record.getArchiveClaimUntil() != null && record.getArchiveClaimUntil().isAfter(now)) {
            return ArchiveClaim.deferred(record);
        }
        String claimToken = UUID.randomUUID().toString();
        int claimedRows = contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .eq(DistContractSignRecord::getArchiveStatus, "ready")
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveRenderVersion)
                .or().ne(DistContractSignRecord::getArchiveRenderVersion, targetRenderVersion))
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveClaimUntil)
                .or().le(DistContractSignRecord::getArchiveClaimUntil, now))
            .set(DistContractSignRecord::getArchiveClaimToken, claimToken)
            .set(DistContractSignRecord::getArchiveClaimUntil, now.plusMinutes(PROCESSING_LEASE_MINUTES)));
        if (claimedRows == 1) {
            return ArchiveClaim.claimed(requireRecord(recordId), claimToken);
        }
        DistContractSignRecord latest = requireRecord(recordId);
        return targetRenderVersion.equals(latest.getArchiveRenderVersion()) ? ArchiveClaim.ready(latest) : ArchiveClaim.deferred(latest);
    }

    /** 仅 token 持有者可用新对象键替换旧可读版本；租约丢失的迟到实例必须放弃结果。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markPresentationUpgradeReady(DistContractSignRecord source, String claimToken,
                                                ContractArchiveVO replacement) {
        return contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, source.getId())
            .eq(DistContractSignRecord::getArchiveStatus, "ready")
            .eq(DistContractSignRecord::getArchiveClaimToken, claimToken)
            .eq(source.getArchiveRenderVersion() != null, DistContractSignRecord::getArchiveRenderVersion,
                source.getArchiveRenderVersion())
            .isNull(source.getArchiveRenderVersion() == null, DistContractSignRecord::getArchiveRenderVersion)
            .set(DistContractSignRecord::getArchiveBucket, replacement.bucket())
            .set(DistContractSignRecord::getArchiveObjectKey, replacement.objectKey())
            .set(DistContractSignRecord::getArchiveFileName, replacement.fileName())
            .set(DistContractSignRecord::getArchiveFileSha256, replacement.sha256())
            .set(DistContractSignRecord::getArchiveRenderVersion, replacement.renderVersion())
            .set(DistContractSignRecord::getArchivedAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveRetryCount, 0)
            .set(DistContractSignRecord::getArchiveNextRetryAt, null)
            .set(DistContractSignRecord::getArchiveClaimToken, null)
            .set(DistContractSignRecord::getArchiveClaimUntil, null)
            .set(DistContractSignRecord::getArchiveError, null)) == 1;
    }

    /** 保留旧归档文件，仅记录升级失败并释放当前 token；不会影响已签合同的下载可用性。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markPresentationUpgradeFailed(DistContractSignRecord source, String claimToken,
                                                 RuntimeException exception) {
        int nextRetryCount = (source.getArchiveRetryCount() == null ? 0 : source.getArchiveRetryCount()) + 1;
        long delayMinutes = Math.min(60L, 1L << Math.min(nextRetryCount, 6));
        return contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, source.getId())
            .eq(DistContractSignRecord::getArchiveStatus, "ready")
            .eq(DistContractSignRecord::getArchiveClaimToken, claimToken)
            .eq(source.getArchiveRenderVersion() != null, DistContractSignRecord::getArchiveRenderVersion,
                source.getArchiveRenderVersion())
            .isNull(source.getArchiveRenderVersion() == null, DistContractSignRecord::getArchiveRenderVersion)
            .set(DistContractSignRecord::getArchiveRetryCount, nextRetryCount)
            .set(DistContractSignRecord::getArchiveNextRetryAt, LocalDateTime.now().plusMinutes(delayMinutes))
            .set(DistContractSignRecord::getArchiveError, truncate("可读版本生成失败：" + exception.getMessage(), 450))
            .set(DistContractSignRecord::getArchiveClaimToken, null)
            .set(DistContractSignRecord::getArchiveClaimUntil, null)) == 1;
    }

    private DistContractSignRecord requireRecord(Long recordId) {
        DistContractSignRecord record = contractMapper.selectById(recordId);
        if (record == null) {
            throw new ServiceException("合同记录不存在");
        }
        return record;
    }

    private String truncate(String value, int limit) {
        if (value == null || value.isBlank()) {
            return "合同归档失败";
        }
        return value.length() <= limit ? value : value.substring(0, limit);
    }

    public record ArchiveClaim(ClaimStatus status, DistContractSignRecord record, String claimToken) {
        public static ArchiveClaim claimed(DistContractSignRecord record, String claimToken) {
            return new ArchiveClaim(ClaimStatus.CLAIMED, record, claimToken);
        }

        public static ArchiveClaim ready(DistContractSignRecord record) {
            return new ArchiveClaim(ClaimStatus.READY, record, null);
        }

        public static ArchiveClaim deferred(DistContractSignRecord record) {
            return new ArchiveClaim(ClaimStatus.DEFERRED, record, null);
        }
    }

    public enum ClaimStatus {
        CLAIMED,
        READY,
        DEFERRED
    }
}
