package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.service.impl.LocalSimulationElectronicSignProvider;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.nio.charset.StandardCharsets;

/** 合同 PDF 归档、历史补档和短时下载授权服务。 */
@Service
@RequiredArgsConstructor
public class ContractArchiveService {
    private static final int MAX_REMOTE_PDF_BYTES = 50 * 1024 * 1024;
    private static final int MAX_RETRY_COUNT = 5;

    private final DistContractSignRecordMapper contractMapper;
    private final ObjectStorageService objectStorageService;
    private final ContractPdfRenderer contractPdfRenderer;

    public ContractArchiveResult archiveSimulation(DistContractSignRecord record, LocalDateTime signedAt) {
        byte[] pdf = contractPdfRenderer.renderSimulation(record, signedAt);
        return upload(record, pdf, ContractPdfRenderer.RENDER_VERSION);
    }

    public ContractArchiveResult archiveTencent(DistContractSignRecord record, String completedContractUrl) {
        if (completedContractUrl == null || completedContractUrl.isBlank()) {
            throw new ServiceException("腾讯已签合同归档地址为空");
        }
        try {
            URI uri = URI.create(completedContractUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
                throw new ServiceException("腾讯已签合同归档地址协议非法");
            }
            URLConnection connection = uri.toURL().openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(30_000);
            try (InputStream input = connection.getInputStream()) {
                byte[] pdf = input.readNBytes(MAX_REMOTE_PDF_BYTES + 1);
                if (pdf.length == 0 || pdf.length > MAX_REMOTE_PDF_BYTES || !isPdf(pdf)) {
                    throw new ServiceException("腾讯已签合同文件不是有效 PDF 或超过大小限制");
                }
                return upload(record, pdf, "tencent-ess");
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("下载腾讯已签合同失败").setDetailMessage(exception.getMessage());
        }
    }

    public String createPreviewUrl(DistContractSignRecord record) {
        requireReadyArchive(record);
        return objectStorageService.createPresignedPreviewUrl(record.getArchiveBucket(), record.getArchiveObjectKey());
    }

    public String createDownloadUrl(DistContractSignRecord record) {
        requireReadyArchive(record);
        return objectStorageService.createPresignedDownloadUrl(record.getArchiveBucket(), record.getArchiveObjectKey(),
            record.getArchiveFileName());
    }

    public void retry(Long recordId) {
        DistContractSignRecord record = requireRecord(recordId);
        boolean initialArchiveRetry = "failed".equals(record.getArchiveStatus()) || "pending".equals(record.getArchiveStatus());
        boolean presentationUpgradeRetry = "ready".equals(record.getArchiveStatus())
            && !ContractPdfRenderer.RENDER_VERSION.equals(record.getArchiveRenderVersion());
        if (!LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())
                || record.getContractStatus() != ContractStatus.SIGNED
                || !(initialArchiveRetry || presentationUpgradeRetry)) {
            throw new ServiceException("仅支持重试已签的本地模拟合同归档");
        }
        contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .set(initialArchiveRetry, DistContractSignRecord::getArchiveStatus, "pending")
            // 手工重试代表管理员已完成问题排查，需要重新进入小批量任务的退避周期。
            .set(DistContractSignRecord::getArchiveRetryCount, 0)
            .set(DistContractSignRecord::getArchiveNextRetryAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveError, null));
    }

    /** 每轮只处理固定小批量，避免历史文件补档长时间占用调度线程。 */
    public int processPendingSimulationArchives(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<DistContractSignRecord> candidates = contractMapper.selectList(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .eq(DistContractSignRecord::getProviderCode, LocalSimulationElectronicSignProvider.CODE)
            .in(DistContractSignRecord::getArchiveStatus, List.of("pending", "failed"))
            .lt(DistContractSignRecord::getArchiveRetryCount, MAX_RETRY_COUNT)
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveNextRetryAt)
                .or().le(DistContractSignRecord::getArchiveNextRetryAt, now))
            .orderByAsc(DistContractSignRecord::getSignedAt)
            .last("LIMIT " + Math.max(1, Math.min(limit, 20))));
        int processed = 0;
        for (DistContractSignRecord candidate : candidates) {
            if (claim(candidate.getId()) != 1) {
                continue;
            }
            processed++;
            try {
                ContractArchiveResult result = archiveSimulation(candidate,
                    candidate.getSignedAt() == null ? now : candidate.getSignedAt());
                saveArchive(candidate.getId(), result);
            } catch (RuntimeException exception) {
                markFailed(candidate.getId(), candidate.getArchiveRetryCount(), exception);
            }
        }
        return processed;
    }

    /**
     * 为已归档的历史本地模拟合同补充新的可读 PDF 版本。
     *
     * <p>旧对象不会删除或覆盖；只有新文件、摘要和版本清单全部上传成功后，当前下载指针才会
     * 原子切换。升级失败时继续提供旧文件下载，并复用现有重试计数和退避字段。</p>
     */
    public int processSimulationPresentationUpgrades(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<DistContractSignRecord> candidates = contractMapper.selectList(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .eq(DistContractSignRecord::getProviderCode, LocalSimulationElectronicSignProvider.CODE)
            .eq(DistContractSignRecord::getArchiveStatus, "ready")
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveRenderVersion)
                .or().ne(DistContractSignRecord::getArchiveRenderVersion, ContractPdfRenderer.RENDER_VERSION))
            .lt(DistContractSignRecord::getArchiveRetryCount, MAX_RETRY_COUNT)
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveNextRetryAt)
                .or().le(DistContractSignRecord::getArchiveNextRetryAt, now))
            .orderByAsc(DistContractSignRecord::getSignedAt)
            .last("LIMIT " + Math.max(1, Math.min(limit, 20))));
        int processed = 0;
        for (DistContractSignRecord candidate : candidates) {
            processed++;
            try {
                ContractArchiveResult replacement = archiveSimulation(candidate,
                    candidate.getSignedAt() == null ? now : candidate.getSignedAt());
                writeVersionManifest(candidate, replacement);
                savePresentationUpgrade(candidate, replacement);
            } catch (RuntimeException exception) {
                markPresentationUpgradeFailed(candidate, exception);
            }
        }
        return processed;
    }

    private int claim(Long recordId) {
        return contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .in(DistContractSignRecord::getArchiveStatus, List.of("pending", "failed"))
            .set(DistContractSignRecord::getArchiveStatus, "processing"));
    }

    private void saveArchive(Long recordId, ContractArchiveResult result) {
        int updated = contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .eq(DistContractSignRecord::getArchiveStatus, "processing")
            .set(DistContractSignRecord::getArchiveBucket, result.bucket())
            .set(DistContractSignRecord::getArchiveObjectKey, result.objectKey())
            .set(DistContractSignRecord::getArchiveFileName, result.fileName())
            .set(DistContractSignRecord::getArchiveFileSha256, result.sha256())
            .set(DistContractSignRecord::getArchiveRenderVersion, result.renderVersion())
            .set(DistContractSignRecord::getArchiveStatus, "ready")
            .set(DistContractSignRecord::getArchivedAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveError, null)
            .set(DistContractSignRecord::getArchiveNextRetryAt, null));
        if (updated != 1) {
            throw new ServiceException("保存合同归档结果失败");
        }
    }

    private void markFailed(Long recordId, Integer currentRetryCount, RuntimeException exception) {
        int nextRetryCount = (currentRetryCount == null ? 0 : currentRetryCount) + 1;
        long delayMinutes = Math.min(60L, 1L << Math.min(nextRetryCount, 6));
        contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .eq(DistContractSignRecord::getArchiveStatus, "processing")
            .set(DistContractSignRecord::getArchiveStatus, "failed")
            .set(DistContractSignRecord::getArchiveRetryCount, nextRetryCount)
            .set(DistContractSignRecord::getArchiveNextRetryAt, LocalDateTime.now().plusMinutes(delayMinutes))
            .set(DistContractSignRecord::getArchiveError, truncate(exception.getMessage(), 450)));
    }

    private void savePresentationUpgrade(DistContractSignRecord source, ContractArchiveResult replacement) {
        int updated = contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, source.getId())
            .eq(DistContractSignRecord::getArchiveStatus, "ready")
            .eq(DistContractSignRecord::getArchiveRenderVersion, source.getArchiveRenderVersion())
            .set(DistContractSignRecord::getArchiveBucket, replacement.bucket())
            .set(DistContractSignRecord::getArchiveObjectKey, replacement.objectKey())
            .set(DistContractSignRecord::getArchiveFileName, replacement.fileName())
            .set(DistContractSignRecord::getArchiveFileSha256, replacement.sha256())
            .set(DistContractSignRecord::getArchiveRenderVersion, replacement.renderVersion())
            .set(DistContractSignRecord::getArchivedAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveRetryCount, 0)
            .set(DistContractSignRecord::getArchiveNextRetryAt, null)
            .set(DistContractSignRecord::getArchiveError, null));
        if (updated != 1) {
            throw new ServiceException("更新合同可读版本失败");
        }
    }

    private void markPresentationUpgradeFailed(DistContractSignRecord source, RuntimeException exception) {
        int nextRetryCount = (source.getArchiveRetryCount() == null ? 0 : source.getArchiveRetryCount()) + 1;
        long delayMinutes = Math.min(60L, 1L << Math.min(nextRetryCount, 6));
        // 保持 ready 和旧对象键不变，管理员仍可下载已归档的历史文件。
        contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, source.getId())
            .eq(DistContractSignRecord::getArchiveStatus, "ready")
            .set(DistContractSignRecord::getArchiveRetryCount, nextRetryCount)
            .set(DistContractSignRecord::getArchiveNextRetryAt, LocalDateTime.now().plusMinutes(delayMinutes))
            .set(DistContractSignRecord::getArchiveError, "可读版本生成失败：" + truncate(exception.getMessage(), 420)));
    }

    private void writeVersionManifest(DistContractSignRecord source, ContractArchiveResult replacement) {
        try {
            LocalDateTime signedAt = source.getSignedAt() == null ? LocalDateTime.now() : source.getSignedAt();
            String key = "contracts/" + signedAt.getYear() + "/" + source.getId() + "/"
                + LocalSimulationElectronicSignProvider.CODE + "/archive-history.txt";
            String content = "previousVersion=" + source.getArchiveRenderVersion() + "\n"
                + "previousObjectKey=" + source.getArchiveObjectKey() + "\n"
                + "previousSha256=" + source.getArchiveFileSha256() + "\n"
                + "replacementVersion=" + replacement.renderVersion() + "\n"
                + "replacementObjectKey=" + replacement.objectKey() + "\n"
                + "replacementSha256=" + replacement.sha256() + "\n"
                + "createdAt=" + LocalDateTime.now() + "\n";
            objectStorageService.putBytes(content.getBytes(StandardCharsets.UTF_8), key, "text/plain", ObjectStorageAccessPolicy.PRIVATE);
        } catch (Exception exception) {
            throw new ServiceException("保存合同历史版本清单失败").setDetailMessage(exception.getMessage());
        }
    }

    private ContractArchiveResult upload(DistContractSignRecord record, byte[] pdf, String renderVersion) {
        LocalDateTime signedAt = record.getSignedAt() == null ? LocalDateTime.now() : record.getSignedAt();
        String fileName = record.getContractNo() + ".pdf";
        String provider = record.getProviderCode() == null ? "unknown" : record.getProviderCode();
        String objectKey = "contracts/" + signedAt.getYear() + "/" + record.getId() + "/" + provider
            + "/" + renderVersion + "/" + fileName;
        ObjectStorageUploadVo upload = objectStorageService.putBytes(pdf, objectKey, "application/pdf",
            ObjectStorageAccessPolicy.PRIVATE);
        return new ContractArchiveResult(upload.getBucket(), upload.getObjectKey(), fileName, sha256(pdf), renderVersion);
    }

    private DistContractSignRecord requireRecord(Long recordId) {
        DistContractSignRecord record = contractMapper.selectById(recordId);
        if (record == null) {
            throw new ServiceException("合同不存在");
        }
        return record;
    }

    private void requireReadyArchive(DistContractSignRecord record) {
        if (record == null || !"ready".equals(record.getArchiveStatus())
                || record.getArchiveObjectKey() == null || record.getArchiveObjectKey().isBlank()) {
            throw new ServiceException("合同归档文件尚未就绪");
        }
    }

    private boolean isPdf(byte[] content) {
        return content.length >= 5 && content[0] == '%' && content[1] == 'P' && content[2] == 'D'
            && content[3] == 'F' && content[4] == '-';
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (Exception exception) {
            throw new ServiceException("计算合同归档摘要失败").setDetailMessage(exception.getMessage());
        }
    }

    private String truncate(String value, int limit) {
        if (value == null) {
            return "归档失败";
        }
        return value.length() <= limit ? value : value.substring(0, limit);
    }
}
