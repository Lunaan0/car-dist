package com.ruoyi.server.service;

import com.ruoyi.server.provider.contract.*;

import com.ruoyi.server.support.*;

import com.ruoyi.server.entity.vo.ContractArchiveVO;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.provider.contract.LocalSimulationElectronicSignProvider;
import com.ruoyi.server.provider.contract.ElectronicSignProviderRegistry;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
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
    private final ContractArchiveStateService archiveStateService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ElectronicSignProviderRegistry electronicSignProviderRegistry;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private QizongProperties qizongProperties;

    public ContractArchiveVO archiveSimulation(DistContractSignRecord record, LocalDateTime signedAt) {
        byte[] pdf = contractPdfRenderer.renderSimulation(record, signedAt);
        return upload(record, pdf, ContractPdfRenderer.RENDER_VERSION, null);
    }

    public ContractArchiveVO archiveQizong(DistContractSignRecord record, String completedContractUrl) {
        if (completedContractUrl == null || completedContractUrl.isBlank()) {
            throw new ServiceException("企宗已签合同归档地址为空");
        }
        try {
            return upload(record, downloadQizongCompletedPdf(completedContractUrl), "qizong", null);
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("下载企宗已签合同失败").setDetailMessage(exception.getMessage());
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

    /**
     * 消费 CONTRACT_ARCHIVE_REQUESTED 事件并执行一次归档。
     *
     * <p>签署状态已经在业务事务中落库，此处只负责文件下载、渲染、校验、上传和归档状态维护。
     * 失败时先独立记录 failed 状态后继续抛出异常，由 MQ 按既定退避策略重试；因此归档失败
     * 不会回滚合法签署事实，也不会被消费者误判为处理成功。</p>
     *
     * @return {@code false} 表示另一实例仍在有效租约内处理，调用方应延后当前消息而不是 ACK
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean processArchiveRequest(Long recordId) {
        ContractArchiveStateService.ArchiveClaim claim = archiveStateService.tryClaim(recordId);
        if (claim.status() == ContractArchiveStateService.ClaimStatus.READY) {
            return true;
        }
        if (claim.status() == ContractArchiveStateService.ClaimStatus.DEFERRED) {
            return false;
        }

        DistContractSignRecord record = claim.record();
        ContractArchiveVO result = null;
        try {
            if (LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())) {
                LocalDateTime signedAt = record.getSignedAt() == null ? LocalDateTime.now() : record.getSignedAt();
                result = archiveSimulationForClaim(record, signedAt, claim.claimToken());
            } else if ("qizong".equals(record.getProviderCode())) {
                /*
                 * 企宗资源链接只有约五分钟有效，不能复用回调或上一次重试留下的短时地址。
                 * 每次归档 claim 都重新查询 DescribeResourceUrlsByFlows；合同表中的
                 * contractUrl 只作为历史兼容字段，不再作为企宗下载地址来源。
                 */
                if (electronicSignProviderRegistry == null) {
                    throw new ServiceException("企宗电子签归档提供方未配置");
                }
                String completedContractUrl = electronicSignProviderRegistry.require("qizong")
                    .getCompletedContractUrl(record);
                result = archiveQizongForClaim(record, completedContractUrl, claim.claimToken());
            } else {
                throw new ServiceException("当前电子签约提供方不支持合同归档：" + record.getProviderCode());
            }
            // 成功结果与消费者成功台账在同一外层事务提交，ACK 前异常重投也不会重复产生业务副作用。
            saveArchive(record.getId(), claim.claimToken(), result);
            return true;
        } catch (RuntimeException exception) {
            archiveStateService.markFailed(record.getId(), claim.claimToken(), record.getArchiveRetryCount(), exception);
            // 归档对象键按合同/供应商/渲染版本固定；重试会覆盖同一对象，不能在 CAS 失败时
            // 删除它，因为该对象可能已经由接管实例成功写入并被当前合同引用。
            throw exception;
        }
    }

    public void retry(Long recordId) {
        DistContractSignRecord record = requireRecord(recordId);
        boolean initialArchiveRetry = "failed".equals(record.getArchiveStatus()) || "pending".equals(record.getArchiveStatus());
        boolean presentationUpgradeRetry = "ready".equals(record.getArchiveStatus())
            && !ContractPdfRenderer.RENDER_VERSION.equals(record.getArchiveRenderVersion());
        if (!(LocalSimulationElectronicSignProvider.CODE.equals(record.getProviderCode())
                || "qizong".equals(record.getProviderCode()))
                || record.getContractStatus() != ContractStatus.SIGNED
            || !(initialArchiveRetry || presentationUpgradeRetry)) {
            throw new ServiceException("仅支持重试已签合同的归档");
        }
        contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .set(initialArchiveRetry, DistContractSignRecord::getArchiveStatus, "pending")
            // 手工重试代表管理员已完成问题排查，需要重新进入小批量任务的退避周期。
            .set(DistContractSignRecord::getArchiveRetryCount, 0)
            .set(DistContractSignRecord::getArchiveNextRetryAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveClaimToken, null)
            .set(DistContractSignRecord::getArchiveClaimUntil, null)
            .set(DistContractSignRecord::getArchiveError, null));
        // 企宗合同没有本地模拟定时扫描兜底；管理员明确重试时立即重新拉取最终签署文件。
        if ("qizong".equals(record.getProviderCode()) && !processArchiveRequest(recordId)) {
            throw new ServiceException("合同归档正在被其他任务处理，请稍后重试");
        }
    }

    /**
     * 旧的定时补偿扫描只处理本地模拟合同，避免历史数据没有 Outbox 时永远无法归档。
     * 新签署合同由 MQ 的 contract-integration 消费者逐条处理；这里保留为兼容和灾备兜底，
     * 不参与正常业务编排。
     */
    public int processPendingSimulationArchives(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<DistContractSignRecord> candidates = contractMapper.selectList(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .eq(DistContractSignRecord::getProviderCode, LocalSimulationElectronicSignProvider.CODE)
            .in(DistContractSignRecord::getArchiveStatus, List.of("pending", "failed"))
            .lt(DistContractSignRecord::getArchiveRetryCount, MAX_RETRY_COUNT)
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveNextRetryAt)
                .or().le(DistContractSignRecord::getArchiveNextRetryAt, now))
            // 新合同由 CONTRACT_ARCHIVE_REQUESTED 的 MQ 消费者负责。此处显式排除已写入
            // 该命令事件的记录，避免历史补偿任务在 MQ 消费者持有租约或等待重试时参与竞争。
            // 相关查询只以业务事实表和 Outbox 为边界，不依赖 MQ 是否在线。
            .notExists("SELECT 1 FROM business_outbox bo"
                + " WHERE bo.aggregate_type = 'contract'"
                + " AND bo.aggregate_id = dist_contract_sign_record.id"
                + " AND bo.event_type = 'CONTRACT_ARCHIVE_REQUESTED'")
            .orderByAsc(DistContractSignRecord::getSignedAt)
            .last("LIMIT " + Math.max(1, Math.min(limit, 20))));
        int processed = 0;
        for (DistContractSignRecord candidate : candidates) {
            try {
                if (processArchiveRequest(candidate.getId())) {
                    processed++;
                }
            } catch (RuntimeException ignored) {
                // 失败信息已由独立事务写入合同归档状态；这里继续扫描其他历史合同，
                // 避免单条旧数据阻塞整个补偿批次。MQ 主链路不会吞掉此异常。
            }
        }
        return processed;
    }

    /**
     * 企宗归档事件以 MQ 为主链路；定时补偿用于覆盖 MQ 暂停、投递失败或历史事件缺失时
     * 已确认签署但仍待归档的记录。处理前仍须取得归档租约，和 MQ 消费者并发时只有一方执行。
     */
    public int processPendingQizongArchives(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<DistContractSignRecord> candidates = contractMapper.selectList(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .eq(DistContractSignRecord::getProviderCode, "qizong")
            .in(DistContractSignRecord::getArchiveStatus, List.of("pending", "failed"))
            .lt(DistContractSignRecord::getArchiveRetryCount, MAX_RETRY_COUNT)
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getArchiveNextRetryAt)
                .or().le(DistContractSignRecord::getArchiveNextRetryAt, now))
            .orderByAsc(DistContractSignRecord::getSignedAt)
            .last("LIMIT " + Math.max(1, Math.min(limit, 20))));
        int processed = 0;
        for (DistContractSignRecord candidate : candidates) {
            try {
                if (processArchiveRequest(candidate.getId())) processed++;
            } catch (RuntimeException ignored) {
                // 归档失败已独立记录并进入退避；本轮继续处理后续合同。
            }
        }
        return processed;
    }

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
            // 正常 MQ 签约记录不由旧定时任务触发模板升级，避免绕过消息链路替换其归档文件。
            .notExists("SELECT 1 FROM business_outbox bo"
                + " WHERE bo.aggregate_type = 'contract'"
                + " AND bo.aggregate_id = dist_contract_sign_record.id"
                + " AND bo.event_type = 'CONTRACT_ARCHIVE_REQUESTED'")
            .orderByAsc(DistContractSignRecord::getSignedAt)
            .last("LIMIT " + Math.max(1, Math.min(limit, 20))));
        int processed = 0;
        for (DistContractSignRecord candidate : candidates) {
            ContractArchiveStateService.ArchiveClaim claim = archiveStateService.tryClaimPresentationUpgrade(
                candidate.getId(), ContractPdfRenderer.RENDER_VERSION);
            if (claim.status() != ContractArchiveStateService.ClaimStatus.CLAIMED) {
                continue;
            }
            DistContractSignRecord source = claim.record();
            ContractArchiveVO replacement = null;
            try {
                replacement = archiveSimulationForClaim(source,
                    source.getSignedAt() == null ? now : source.getSignedAt(), claim.claimToken());
                if (!archiveStateService.markPresentationUpgradeReady(source, claim.claimToken(), replacement)) {
                    continue;
                }
                processed++;
                try {
                    writeVersionManifest(source, replacement);
                } catch (RuntimeException manifestException) {
                    // 归档对象已安全替换，历史清单只是审计附属物，失败不应撤销可下载的新版本。
                    org.slf4j.LoggerFactory.getLogger(ContractArchiveService.class)
                        .warn("合同可读版本历史清单写入失败，recordId={}", source.getId(), manifestException);
                }
            } catch (RuntimeException exception) {
                archiveStateService.markPresentationUpgradeFailed(source, claim.claimToken(), exception);
            }
        }
        return processed;
    }

    /**
     * 只有持有 processing 状态的归档处理方可以写入最终文件信息。
     * 该更新随外层消费者事务一起提交，从而保证消费日志标记成功时归档文件也已经可用。
     */
    private void saveArchive(Long recordId, String claimToken, ContractArchiveVO result) {
        int updated = contractMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .eq(DistContractSignRecord::getArchiveStatus, "processing")
            .eq(DistContractSignRecord::getArchiveClaimToken, claimToken)
            .set(DistContractSignRecord::getArchiveBucket, result.bucket())
            .set(DistContractSignRecord::getArchiveObjectKey, result.objectKey())
            .set(DistContractSignRecord::getArchiveFileName, result.fileName())
            .set(DistContractSignRecord::getArchiveFileSha256, result.sha256())
            .set(DistContractSignRecord::getArchiveRenderVersion, result.renderVersion())
            .set(DistContractSignRecord::getArchiveStatus, "ready")
            .set(DistContractSignRecord::getArchivedAt, LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveRetryCount, 0)
            .set(DistContractSignRecord::getArchiveNextRetryAt, null)
            .set(DistContractSignRecord::getArchiveClaimToken, null)
            .set(DistContractSignRecord::getArchiveClaimUntil, null)
            .set(DistContractSignRecord::getArchiveError, null));
        if (updated != 1) {
            throw new ServiceException("保存合同归档结果失败");
        }
    }

    private void writeVersionManifest(DistContractSignRecord source, ContractArchiveVO replacement) {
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

    private ContractArchiveVO archiveSimulationForClaim(DistContractSignRecord record, LocalDateTime signedAt,
                                                            String claimToken) {
        byte[] pdf = contractPdfRenderer.renderSimulation(record, signedAt);
        return upload(record, pdf, ContractPdfRenderer.RENDER_VERSION, claimToken);
    }

    private ContractArchiveVO archiveQizongForClaim(DistContractSignRecord record, String completedContractUrl,
                                                        String claimToken) {
        if (completedContractUrl == null || completedContractUrl.isBlank()) {
            throw new ServiceException("企宗已签合同归档地址为空");
        }
        return upload(record, downloadQizongCompletedPdf(completedContractUrl), "qizong", claimToken);
    }

    /**
     * 供应商回调中的下载地址虽已验签，仍必须按不可信 URL 处理。禁止内网/环回地址、用户信息、
     * 隐式重定向和超大响应，避免归档消费者成为 SSRF 跳板。下载只允许一次实际请求；若供应商
     * 改为重定向地址，应由其回调重新给出最终 URL，而不是由应用继续跟随。
     */
    private byte[] downloadQizongCompletedPdf(String completedContractUrl) {
        try {
            URI uri = URI.create(completedContractUrl);
            validateRemoteArchiveUri(uri);
            HttpURLConnection connection = openRemoteConnection(uri);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(30_000);
            connection.setRequestMethod("GET");
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) {
                throw new ServiceException("企宗已签合同归档地址不允许重定向");
            }
            if (status < 200 || status >= 300) {
                throw new ServiceException("下载企宗已签合同失败，HTTP 状态=" + status);
            }
            if (!isPdfContentType(connection.getContentType())) {
                throw new ServiceException("企宗已签合同响应 Content-Type 不是 PDF");
            }
            long contentLength = connection.getContentLengthLong();
            if (contentLength > MAX_REMOTE_PDF_BYTES) {
                throw new ServiceException("企宗已签合同文件超过大小限制");
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] pdf = input.readNBytes(MAX_REMOTE_PDF_BYTES + 1);
                if (pdf.length == 0 || pdf.length > MAX_REMOTE_PDF_BYTES || !isPdf(pdf)) {
                    throw new ServiceException("企宗已签合同文件不是有效 PDF 或超过大小限制");
                }
                return pdf;
            } finally {
                connection.disconnect();
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("下载企宗已签合同失败").setDetailMessage(exception.getMessage());
        }
    }

    /**
     * 单独封装连接创建，生产实现仍然只允许经过上面的 HTTPS、白名单和 DNS 校验；
     * 测试可以在不访问外网的情况下验证响应大小、Content-Type 和 PDF 魔数校验。
     */
    protected HttpURLConnection openRemoteConnection(URI uri) throws java.io.IOException {
        return (HttpURLConnection) uri.toURL().openConnection();
    }

    private boolean isPdfContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return false;
        }
        String mediaType = contentType.split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT);
        // 部分对象存储会以 octet-stream 返回二进制 PDF，最终仍以魔数做第二道确认。
        return "application/pdf".equals(mediaType) || "application/octet-stream".equals(mediaType);
    }

    private void validateRemoteArchiveUri(URI uri) throws Exception {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())
            || uri.getHost() == null || uri.getHost().isBlank() || uri.getUserInfo() != null) {
            throw new ServiceException("电子签已签合同归档地址非法");
        }
        if (qizongProperties == null || !isAllowedResourceHost(uri.getHost())) {
            // 仅记录可公开的主机名，不能把含短时签名参数的完整下载 URL 写入归档错误或管理端响应。
            throw new ServiceException("企宗 PDF 下载主机不在 QIZONG_RESOURCE_ALLOWED_HOSTS 白名单内："
                + uri.getHost());
        }
        if (uri.getPort() > 65535) {
            throw new ServiceException("电子签已签合同归档地址端口非法");
        }
        for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
            if (isPrivateOrLocalAddress(address)) {
                throw new ServiceException("电子签已签合同归档地址禁止访问内网");
            }
        }
    }

    private boolean isAllowedResourceHost(String host) {
        if (qizongProperties.getResourceAllowedHosts() == null) return false;
        String normalized = host.trim().toLowerCase(java.util.Locale.ROOT);
        return qizongProperties.getResourceAllowedHosts().stream()
            .filter(value -> value != null && !value.isBlank())
            .map(value -> value.trim().toLowerCase(java.util.Locale.ROOT))
            .anyMatch(allowed -> normalized.equals(allowed) || normalized.endsWith("." + allowed));
    }

    private boolean isPrivateOrLocalAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
            || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int first = Byte.toUnsignedInt(bytes[0]);
            int second = Byte.toUnsignedInt(bytes[1]);
            return first == 0 || (first == 10) || (first == 100 && second >= 64 && second <= 127)
                || (first == 127) || (first == 169 && second == 254)
                || (first == 172 && second >= 16 && second <= 31) || (first == 192 && second == 168);
        }
        // IPv6 fc00::/7 是 ULA；除此之外，JDK 的 local/link-local 检查已覆盖 ::1、fe80::/10。
        return bytes.length == 16 && (Byte.toUnsignedInt(bytes[0]) & 0xfe) == 0xfc;
    }

    private ContractArchiveVO upload(DistContractSignRecord record, byte[] pdf, String renderVersion,
                                         String archiveAttemptId) {
        LocalDateTime signedAt = record.getSignedAt() == null ? LocalDateTime.now() : record.getSignedAt();
        String fileName = record.getContractNo() + ".pdf";
        String provider = record.getProviderCode() == null ? "unknown" : record.getProviderCode();
        // 归档重试必须复用同一个对象键，避免短时 URL 或 MQ 重试生成不可控的对象堆积。
        // claimToken 只用于数据库租约，不参与对象身份；同一渲染版本写入同一对象是幂等的。
        String objectKey = "contracts/" + signedAt.getYear() + "/" + record.getId() + "/" + provider
            + "/" + renderVersion + "/" + fileName;
        ObjectStorageUploadVo upload = objectStorageService.putBytes(pdf, objectKey, "application/pdf",
            ObjectStorageAccessPolicy.PRIVATE);
        return new ContractArchiveVO(upload.getBucket(), upload.getObjectKey(), fileName, sha256(pdf), renderVersion);
    }

    private DistContractSignRecord requireRecord(Long recordId) {
        DistContractSignRecord record = contractMapper.selectById(recordId);
        if (record == null) {
            throw new ServiceException("合同不存在");
        }
        return record;
    }

    /**
     * 下载接口不能伪造尚未完成归档的地址。签署已完成但归档仍在队列中时明确返回“处理中”，
     * 归档终态失败则提示用户联系运营人员，以便从消费者死信台账中进行人工重试。
     */
    private void requireReadyArchive(DistContractSignRecord record) {
        if (record == null) {
            throw new ServiceException("合同记录不存在");
        }
        if ("ready".equals(record.getArchiveStatus())
                && record.getArchiveObjectKey() != null && !record.getArchiveObjectKey().isBlank()) {
            return;
        }
        if ("pending".equals(record.getArchiveStatus()) || "processing".equals(record.getArchiveStatus())) {
            throw new ServiceException("合同归档处理中，请稍后重试");
        }
        if ("failed".equals(record.getArchiveStatus())) {
            throw new ServiceException("合同归档失败，请联系运营人员处理");
        }
        throw new ServiceException("合同归档文件尚未就绪");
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
