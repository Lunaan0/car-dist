package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.config.ContractSignProperties;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.dto.ContractManageQueryDTO;
import com.ruoyi.backend.entity.vo.ContractManageDetailVO;
import com.ruoyi.backend.entity.vo.ContractManageExportVO;
import com.ruoyi.backend.entity.vo.ContractManageSummaryVO;
import com.ruoyi.backend.entity.vo.ContractManageVO;
import com.ruoyi.backend.entity.vo.ContractParticipantManageVO;
import com.ruoyi.backend.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.mapper.DistContractParticipantMapper;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractFlowConfigMapper;
import com.ruoyi.backend.service.impl.TencentEssElectronicSignProvider;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 管理端统一合同台账，复用合同事实表，不参与 App 侧签署状态机。 */
@Service
@RequiredArgsConstructor
public class ContractManagementService {
    private static final List<String> ARCHIVE_STATUSES = List.of(
        "waiting_signature", "pending", "processing", "ready", "failed", "not_required");

    private final DistContractSignRecordMapper contractMapper;
    private final DistContractParticipantMapper participantMapper;
    private final ContractArchiveService contractArchiveService;
    private final ContractSnapshotPresentationService contractSnapshotPresentationService;
    private final ContractSignProperties contractSignProperties;
    private final TencentEssProperties tencentEssProperties;
    private final ElectronicSignProviderRegistry electronicSignProviderRegistry;
    private final DistCompanyMapper companyMapper;
    private final DistContractFlowConfigMapper flowConfigMapper;
    private final TencentEssElectronicSignProvider tencentEssProvider;

    public IPage<ContractManageVO> listPage(ContractManageQueryDTO query) {
        ContractManageQueryDTO effective = query == null ? new ContractManageQueryDTO() : query;
        int pageNum = effective.getPageNum() == null || effective.getPageNum() < 1 ? 1 : effective.getPageNum();
        int pageSize = effective.getPageSize() == null ? 20 : Math.max(1, Math.min(effective.getPageSize(), 100));
        Page<DistContractSignRecord> source = contractMapper.selectPage(new Page<>(pageNum, pageSize), buildQuery(effective)
            .orderByDesc(DistContractSignRecord::getSignedAt)
            .orderByDesc(DistContractSignRecord::getCreateTime));
        Page<ContractManageVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(this::toManageVo).toList());
        return result;
    }

    public ContractManageSummaryVO summary(ContractManageQueryDTO query) {
        ContractManageSummaryVO result = new ContractManageSummaryVO();
        result.setTotal(contractMapper.selectCount(buildQuery(query)));
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (ContractStatus status : ContractStatus.values()) {
            statusCounts.put(status.getCode(), contractMapper.selectCount(buildQuery(query)
                .eq(DistContractSignRecord::getContractStatus, status)));
        }
        Map<String, Long> typeCounts = new LinkedHashMap<>();
        for (ContractType type : ContractType.values()) {
            typeCounts.put(type.getValue(), contractMapper.selectCount(buildQuery(query)
                .eq(DistContractSignRecord::getContractType, type)));
        }
        Map<String, Long> archiveCounts = new LinkedHashMap<>();
        for (String status : ARCHIVE_STATUSES) {
            archiveCounts.put(status, contractMapper.selectCount(buildQuery(query)
                .eq(DistContractSignRecord::getArchiveStatus, status)));
        }
        result.setContractStatusCounts(statusCounts);
        result.setContractTypeCounts(typeCounts);
        result.setArchiveStatusCounts(archiveCounts);
        return result;
    }

    public ContractManageDetailVO detail(Long recordId) {
        DistContractSignRecord record = requireRecord(recordId);
        ContractManageDetailVO result = new ContractManageDetailVO();
        copyManageFields(toManageVo(record), result);
        result.setTemplateCode(record.getTemplateCode());
        result.setTemplateVersion(record.getTemplateVersion());
        result.setElectronicSignChannelSnapshot(record.getElectronicSignChannelSnapshot());
        result.setProviderRequestId(record.getProviderRequestId());
        result.setProviderCallbackMessageId(record.getProviderCallbackMessageId());
        result.setSnapshot(contractSnapshotPresentationService.present(record));
        result.setSignerIdCardMasked(maskIdCard(record.getSignerIdCardNo()));
        result.setArchiveFileName(record.getArchiveFileName());
        result.setArchiveFileSha256(record.getArchiveFileSha256());
        result.setArchiveRenderVersion(record.getArchiveRenderVersion());
        result.setArchiveRetryCount(record.getArchiveRetryCount());
        result.setArchiveNextRetryAt(record.getArchiveNextRetryAt());
        result.setArchiveError(record.getArchiveError());
        result.setParticipants(participantMapper.selectList(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, recordId)
            .orderByAsc(DistContractParticipant::getSignOrder)).stream().map(this::toParticipantVo).toList());
        return result;
    }

    public String previewUrl(Long recordId) {
        return contractArchiveService.createPreviewUrl(requireRecord(recordId));
    }

    public String downloadUrl(Long recordId) {
        return contractArchiveService.createDownloadUrl(requireRecord(recordId));
    }

    public void retryArchive(Long recordId) {
        contractArchiveService.retry(recordId);
    }

    /**
     * 后台仅代为生成某一待签参与人的短期 H5 地址，绝不把地址持久化。操作日志由 Controller
     * 的 {@code @Log} 记录，参与方必须属于该合同且合同必须已经进入腾讯签署阶段。
     */
    public ElectronicContractLaunchVO createParticipantSignUrl(Long recordId, Long participantId) {
        DistContractSignRecord record = requireRecord(recordId);
        if (record.getContractStatus() != ContractStatus.PENDING_SIGN) {
            throw new ServiceException("只有待签署合同可以生成签署链接");
        }
        if (!"tencent_ess".equals(record.getProviderCode()) || StringUtils.isBlank(record.getProviderFlowId())) {
            throw new ServiceException("当前合同尚未创建腾讯电子签流程");
        }
        DistContractParticipant participant = participantMapper.selectById(participantId);
        if (participant == null || !recordId.equals(participant.getContractRecordId())) {
            throw new ServiceException("签署参与方不存在或不属于当前合同");
        }
        if ("signed".equalsIgnoreCase(participant.getSignStatus())) {
            throw new ServiceException("该参与方已经完成签署");
        }
        assertParticipantStage(recordId, participant);
        String signUrl = electronicSignProviderRegistry.require("tencent_ess").createSignUrl(record, participant);
        return ElectronicContractLaunchVO.builder().recordId(recordId).providerCode(record.getProviderCode())
            .providerFlowId(record.getProviderFlowId()).signUrl(signUrl)
            .expireAt(java.time.LocalDateTime.now().plusSeconds(normalizeSignUrlExpireSeconds()))
            .contractStatus(record.getContractStatus().getCode()).build();
    }

    /** 撤销前先由提供方撤销，防止本地台账与腾讯合同中心不一致。 */
    public void cancelPendingContract(Long recordId) {
        DistContractSignRecord record = requireRecord(recordId);
        if (record.getContractStatus() != ContractStatus.PENDING_SIGN) {
            throw new ServiceException("只有待签署合同可以撤销");
        }
        long signedParticipants = participantMapper.selectCount(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, recordId)
            .eq(DistContractParticipant::getSignStatus, "signed"));
        if (signedParticipants > 0) {
            throw new ServiceException("已有参与方完成签署，不能由后台直接撤销");
        }
        electronicSignProviderRegistry.require(record.getProviderCode()).cancelFlow(record);
        int updated = contractMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, recordId)
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .set(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
            .set(DistContractSignRecord::getProviderStatus, "cancelled")
            .set(DistContractSignRecord::getProviderRequestId, record.getProviderRequestId())
            .set(DistContractSignRecord::getProviderStatusChangedAt, java.time.LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveStatus, "not_required"));
        if (updated != 1) {
            throw new ServiceException("合同状态已变化，请刷新后重试");
        }
    }

    /**
     * 腾讯资源只读概览。资源的创建、改名与授权仍由腾讯官方控制台完成，本接口不返回密钥、
     * 完整手机号或证件信息。
     */
    public Map<String, Object> tencentEssResources() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("readiness", providerReadiness());
        result.put("companies", companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .isNotNull(DistCompany::getTencentOrganizationId)).stream().map(company -> Map.of(
                "companyId", company.getId(), "companyName", StringUtils.defaultString(company.getCompanyName()),
                "organizationId", StringUtils.defaultString(company.getTencentOrganizationId()),
                "organizationName", StringUtils.defaultString(company.getTencentOrganizationName()),
                "sealConfigured", StringUtils.isNotBlank(company.getTencentSealId()),
                "signerConfigured", StringUtils.isNotBlank(company.getTencentSignerName())
                    && StringUtils.isNotBlank(company.getTencentSignerMobile()),
                "status", StringUtils.defaultIfBlank(company.getTencentStatus(), "unknown")
            )).toList());
        // 旧流程配置仅为历史合同审计保留，新合同不读取这些记录。
        result.put("flowConfigs", flowConfigMapper.selectList(new LambdaQueryWrapper<DistContractFlowConfig>()
            .eq(DistContractFlowConfig::getProviderCode, "tencent_ess")
            .orderByDesc(DistContractFlowConfig::getUpdateTime)).stream().map(config -> Map.of(
                "id", config.getId(), "configCode", StringUtils.defaultString(config.getConfigCode()),
                "contractType", StringUtils.defaultString(config.getContractType()),
                "templateCode", StringUtils.defaultString(config.getTemplateCode()),
                "templateVersion", StringUtils.defaultString(config.getTemplateVersion()),
                "status", StringUtils.defaultString(config.getStatus()), "legacyOnly", true
            )).toList());
        result.put("managementMode", "腾讯电子签官方控制台 + 本系统主体/模板映射");
        result.put("legacyFlowConfigRuntime", false);
        return result;
    }

    /** 查询腾讯模板的角色 RecipientId，供后台维护公司×模板映射时核对使用。 */
    public Map<String, Object> tencentEssTemplateRecipients(Long companyId, String templateId) {
        return tencentEssProvider.describeTemplateRecipients(companyId, templateId);
    }

    public List<ContractManageExportVO> listExportData(ContractManageQueryDTO query) {
        return contractMapper.selectList(buildQuery(query).orderByDesc(DistContractSignRecord::getSignedAt))
            .stream().limit(10_000).map(this::toExportVo).toList();
    }

    public Map<String, Object> providerReadiness() {
        String provider = StringUtils.defaultString(contractSignProperties.getDefaultProvider()).trim();
        List<String> blockers = new java.util.ArrayList<>();
        List<String> warnings = new java.util.ArrayList<>();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("defaultProvider", provider);
        // 密钥属于部署级敏感配置，只能在项目根目录 .env（本地）或部署平台环境变量中维护。
        result.put("configurationLocation", "项目根目录 .env 或部署平台环境变量");
        if (!electronicSignProviderRegistry.supports(provider)) {
            blockers.add("默认签署提供方未注册");
        }
        if ("tencent_ess".equals(provider)) {
            result.put("configurationPrefix", "TENCENT_ESS_*");
            result.put("objectStorageIndependent", true);
            if (!tencentEssProperties.isEnabled()) {
                blockers.add("请在 .env 或部署环境设置 TENCENT_ESS_ENABLED=true");
            }
            if (StringUtils.isBlank(tencentEssProperties.getSecretId())
                    || StringUtils.isBlank(tencentEssProperties.getSecretKey())) {
                blockers.add("请在 .env 或部署环境配置 TENCENT_ESS_SECRET_ID 和 TENCENT_ESS_SECRET_KEY");
            }
            if (StringUtils.isBlank(tencentEssProperties.getRegion())) {
                blockers.add("请在 .env 或部署环境配置 TENCENT_ESS_REGION");
            }
            if (StringUtils.isBlank(tencentEssProperties.getCallbackVerifyToken())) {
                blockers.add("请在 .env 或部署环境配置 TENCENT_ESS_CALLBACK_VERIFY_TOKEN");
            }
            if (StringUtils.isBlank(tencentEssProperties.getCallbackEncryptionKey())
                || tencentEssProperties.getCallbackEncryptionKey().getBytes(java.nio.charset.StandardCharsets.UTF_8).length != 32) {
                blockers.add("请配置32字节的 TENCENT_ESS_CALLBACK_ENCRYPTION_KEY");
            }
            if (contractSignProperties.isProductionProfile()
                && StringUtils.defaultString(tencentEssProperties.getEndpoint()).toLowerCase().contains(".test.")) {
                blockers.add("生产环境不能使用腾讯电子签测试 Endpoint");
            }
            if (tencentEssProperties.isSimulationEnabled()) {
                blockers.add("正式腾讯电子签提供方必须关闭 TENCENT_ESS_SIMULATION_ENABLED");
            }
            long pendingSimulationCount = contractMapper.selectCount(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderCode, "local_simulation"));
            if (pendingSimulationCount > 0) {
                warnings.add("仍有 " + pendingSimulationCount + " 份本地模拟待签合同；它们不会阻塞新腾讯合同");
            }
        }
        if ("local_simulation".equals(provider) && !tencentEssProperties.isSimulationEnabled()) {
            blockers.add("请在 .env 或部署环境设置 TENCENT_ESS_SIMULATION_ENABLED=true");
        }
        if ("local_simulation".equals(provider) && tencentEssProperties.isSimulationEnabled()
                && !tencentEssProperties.isSimulationAllowed()) {
            blockers.add("请在 .env 或部署环境设置 TENCENT_ESS_SIMULATION_ALLOWED=true");
        }
        result.put("ready", blockers.isEmpty());
        result.put("blockers", blockers);
        result.put("warnings", warnings);
        return result;
    }

    private LambdaQueryWrapper<DistContractSignRecord> buildQuery(ContractManageQueryDTO query) {
        ContractManageQueryDTO effective = query == null ? new ContractManageQueryDTO() : query;
        LambdaQueryWrapper<DistContractSignRecord> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(effective.getContractType())) {
            ContractType type = ContractType.getByValue(effective.getContractType());
            if (type == null) throw new ServiceException("合同类型筛选值非法");
            wrapper.eq(DistContractSignRecord::getContractType, type);
        }
        if (StringUtils.isNotBlank(effective.getContractStatus())) {
            ContractStatus status = ContractStatus.getByCode(effective.getContractStatus());
            if (status == null) throw new ServiceException("合同状态筛选值非法");
            wrapper.eq(DistContractSignRecord::getContractStatus, status);
        }
        if (StringUtils.isNotBlank(effective.getArchiveStatus())) {
            if (!ARCHIVE_STATUSES.contains(effective.getArchiveStatus())) throw new ServiceException("归档状态筛选值非法");
            wrapper.eq(DistContractSignRecord::getArchiveStatus, effective.getArchiveStatus());
        }
        wrapper.eq(StringUtils.isNotBlank(effective.getProviderCode()), DistContractSignRecord::getProviderCode,
            StringUtils.trimToNull(effective.getProviderCode()));
        wrapper.eq(StringUtils.isNotBlank(effective.getConfirmSource()), DistContractSignRecord::getConfirmSource,
            StringUtils.trimToNull(effective.getConfirmSource()));
        wrapper.eq(effective.getCompanyId() != null, DistContractSignRecord::getCompanyId, effective.getCompanyId());
        wrapper.ge(effective.getSignedBegin() != null, DistContractSignRecord::getSignedAt, effective.getSignedBegin());
        wrapper.le(effective.getSignedEnd() != null, DistContractSignRecord::getSignedAt, effective.getSignedEnd());
        String keyword = StringUtils.trimToNull(effective.getKeyword());
        if (keyword != null) {
            wrapper.and(item -> {
                item.like(DistContractSignRecord::getContractNo, keyword)
                .or().like(DistContractSignRecord::getContractTitle, keyword)
                .or().like(DistContractSignRecord::getSignerName, keyword)
                .or().like(DistContractSignRecord::getPartyAName, keyword)
                .or().like(DistContractSignRecord::getPartyBName, keyword);
                if (StringUtils.isNumeric(keyword)) {
                    item.or().eq(DistContractSignRecord::getBizId, Long.valueOf(keyword));
                }
            });
        }
        return wrapper;
    }

    private DistContractSignRecord requireRecord(Long recordId) {
        if (recordId == null) throw new ServiceException("合同记录不能为空");
        DistContractSignRecord record = contractMapper.selectById(recordId);
        if (record == null) throw new ServiceException("合同不存在");
        return record;
    }

    private ContractManageVO toManageVo(DistContractSignRecord record) {
        ContractManageVO result = new ContractManageVO();
        result.setId(record.getId());
        result.setContractNo(record.getContractNo());
        result.setContractType(record.getContractType() == null ? null : record.getContractType().getValue());
        result.setContractTitle(record.getContractTitle());
        result.setContractStatus(record.getContractStatus() == null ? null : record.getContractStatus().getCode());
        result.setContractStatusText(ContractDisplayText.contractStatus(record.getContractStatus()));
        result.setPartyAName(record.getPartyAName());
        result.setPartyBName(record.getPartyBName());
        result.setSignerName(record.getSignerName());
        result.setSignerPhoneMasked(maskPhone(record.getSignerPhone()));
        result.setBizType(record.getBizType() == null ? null : record.getBizType().getValue());
        result.setBizId(record.getBizId());
        result.setCompanyId(record.getCompanyId());
        result.setProviderCode(record.getProviderCode());
        result.setElectronicSignChannelConfigId(record.getElectronicSignChannelConfigId());
        result.setElectronicSignChannelVersion(record.getElectronicSignChannelVersion());
        result.setProviderFlowId(record.getProviderFlowId());
        result.setProviderDocumentId(record.getProviderDocumentId());
        result.setProviderStatus(record.getProviderStatus());
        result.setProviderStatusChangedAt(record.getProviderStatusChangedAt());
        result.setArchiveStatus(record.getArchiveStatus());
        result.setSignedAt(record.getSignedAt());
        result.setArchivedAt(record.getArchivedAt());
        return result;
    }

    private void copyManageFields(ContractManageVO source, ContractManageDetailVO target) {
        target.setId(source.getId()); target.setContractNo(source.getContractNo()); target.setContractType(source.getContractType());
        target.setContractTitle(source.getContractTitle()); target.setContractStatus(source.getContractStatus());
        target.setContractStatusText(source.getContractStatusText());
        target.setPartyAName(source.getPartyAName()); target.setPartyBName(source.getPartyBName());
        target.setSignerName(source.getSignerName()); target.setSignerPhoneMasked(source.getSignerPhoneMasked());
        target.setBizType(source.getBizType()); target.setBizId(source.getBizId()); target.setCompanyId(source.getCompanyId());
        target.setProviderCode(source.getProviderCode()); target.setElectronicSignChannelConfigId(source.getElectronicSignChannelConfigId()); target.setElectronicSignChannelVersion(source.getElectronicSignChannelVersion()); target.setProviderFlowId(source.getProviderFlowId());
        target.setProviderDocumentId(source.getProviderDocumentId());
        target.setProviderStatus(source.getProviderStatus()); target.setArchiveStatus(source.getArchiveStatus());
        target.setProviderStatusChangedAt(source.getProviderStatusChangedAt());
        target.setSignedAt(source.getSignedAt()); target.setArchivedAt(source.getArchivedAt());
    }

    private ContractParticipantManageVO toParticipantVo(DistContractParticipant source) {
        ContractParticipantManageVO result = new ContractParticipantManageVO();
        result.setId(source.getId()); result.setParticipantType(source.getParticipantType()); result.setParticipantRole(source.getParticipantRole());
        result.setParticipantUserId(source.getParticipantUserId()); result.setOrganizationId(source.getOrganizationId());
        result.setParticipantName(source.getParticipantName()); result.setParticipantMobileMasked(maskPhone(source.getParticipantMobile()));
        result.setParticipantIdCardMasked(maskIdCard(source.getParticipantIdCardNo())); result.setSignOrder(source.getSignOrder());
        result.setSignStatus(source.getSignStatus()); result.setSignedAt(source.getSignedAt()); result.setFailureReason(source.getFailureReason());
        return result;
    }

    private ContractManageExportVO toExportVo(DistContractSignRecord source) {
        ContractManageExportVO result = new ContractManageExportVO();
        result.setContractNo(source.getContractNo()); result.setContractType(ContractDisplayText.contractType(source.getContractType()));
        result.setContractTitle(source.getContractTitle()); result.setContractStatus(ContractDisplayText.contractStatus(source.getContractStatus()));
        result.setPartyAName(source.getPartyAName()); result.setPartyBName(source.getPartyBName()); result.setSignerName(source.getSignerName());
        result.setBizType(ContractDisplayText.bizType(source.getBizType())); result.setBizId(source.getBizId());
        result.setProviderCode(ContractDisplayText.provider(source.getProviderCode()));
        result.setProviderStatus(ContractDisplayText.providerStatus(source.getProviderStatus()));
        result.setArchiveStatus(ContractDisplayText.archiveStatus(source.getArchiveStatus()));
        result.setConfirmSource(ContractDisplayText.confirmSource(source.getConfirmSource()));
        result.setSignedAt(source.getSignedAt()); result.setArchivedAt(source.getArchivedAt());
        return result;
    }

    private String maskPhone(String value) {
        if (StringUtils.isBlank(value) || value.length() < 7) return "-";
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    private String maskIdCard(String value) {
        if (StringUtils.isBlank(value) || value.length() < 8) return "-";
        return value.substring(0, 4) + "**********" + value.substring(value.length() - 4);
    }

    private long normalizeSignUrlExpireSeconds() {
        Integer configured = tencentEssProperties.getSignUrlExpireSeconds();
        int value = configured == null ? 1800 : configured;
        return Math.max(300, Math.min(value, 7200));
    }

    /** 有序流程允许同一 signOrder 并行；只有最小未完成阶段的参与方可以取链接。 */
    private void assertParticipantStage(Long recordId, DistContractParticipant target) {
        List<DistContractParticipant> participants = participantMapper.selectList(
            new LambdaQueryWrapper<DistContractParticipant>()
                .eq(DistContractParticipant::getContractRecordId, recordId));
        int minimumPendingOrder = participants.stream()
            .filter(item -> !"signed".equalsIgnoreCase(item.getSignStatus()))
            .map(DistContractParticipant::getSignOrder)
            .filter(java.util.Objects::nonNull)
            .min(Integer::compareTo).orElse(Integer.MAX_VALUE);
        if (target.getSignOrder() == null || target.getSignOrder() != minimumPendingOrder) {
            throw new ServiceException("当前签署阶段尚未完成，暂不能生成该参与方链接");
        }
    }
}
