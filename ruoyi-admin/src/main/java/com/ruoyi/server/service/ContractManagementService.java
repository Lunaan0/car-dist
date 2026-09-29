package com.ruoyi.server.service;

import com.ruoyi.server.utils.ContractDisplayText;

import com.ruoyi.server.provider.contract.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.config.ContractSignProperties;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractFlowConfig;
import com.ruoyi.server.entity.domain.DistCompanyContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.dto.ContractManageQueryDTO;
import com.ruoyi.server.entity.vo.ContractManageDetailVO;
import com.ruoyi.server.entity.vo.ContractManageExportVO;
import com.ruoyi.server.entity.vo.ContractManageSummaryVO;
import com.ruoyi.server.entity.vo.ContractManageVO;
import com.ruoyi.server.entity.vo.ContractParticipantManageVO;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractSignatureProgressStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistContractParticipantMapper;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractFlowConfigMapper;
import com.ruoyi.server.mapper.DistCompanyContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.extend.qizong.service.impl.QizongElectronicSignProvider;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
    private final QizongProperties qizongProperties;
    private final ElectronicSignProviderRegistry electronicSignProviderRegistry;
    private final DistCompanyMapper companyMapper;
    private final DistContractFlowConfigMapper flowConfigMapper;
    private final DistCompanyContractTemplateMapper companyTemplateMapper;
    private final DistContractTemplateMapper templateMapper;
    private final QizongElectronicSignProvider qizongProvider;

    public IPage<ContractManageVO> listPage(ContractManageQueryDTO query) {
        ContractManageQueryDTO effective = query == null ? new ContractManageQueryDTO() : query;
        int pageNum = effective.getPageNum() == null || effective.getPageNum() < 1 ? 1 : effective.getPageNum();
        int pageSize = effective.getPageSize() == null ? 20 : Math.max(1, Math.min(effective.getPageSize(), 100));
        Page<DistContractSignRecord> source = contractMapper.selectPage(new Page<>(pageNum, pageSize), buildQuery(effective)
            .orderByDesc(DistContractSignRecord::getSignedAt)
            .orderByDesc(DistContractSignRecord::getCreateTime));
        Page<ContractManageVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(this::toManageVo).toList());
        List<Long> recordIds = source.getRecords().stream().map(DistContractSignRecord::getId).toList();
        if (!recordIds.isEmpty()) {
            Map<Long, List<DistContractParticipant>> participantsByRecord = participantMapper.selectList(
                new LambdaQueryWrapper<DistContractParticipant>().in(DistContractParticipant::getContractRecordId, recordIds)
                    .orderByAsc(DistContractParticipant::getSignOrder))
                .stream().collect(Collectors.groupingBy(DistContractParticipant::getContractRecordId));
            for (ContractManageVO row : result.getRecords()) {
                String contractType = source.getRecords().stream().filter(record -> record.getId().equals(row.getId()))
                    .map(record -> record.getContractType() == null ? null : record.getContractType().getValue())
                    .findFirst().orElse(null);
                DistContractSignRecord sourceRecord = source.getRecords().stream()
                    .filter(record -> record.getId().equals(row.getId())).findFirst().orElse(null);
                if (sourceRecord != null
                        && "qizong_history_import".equals(sourceRecord.getConfirmSource())
                        && sourceRecord.getSignatureProgressStatus() == ContractSignatureProgressStatus.UNKNOWN) {
                    row.setSignProgressText(ContractDisplayText.providerStatus(sourceRecord.getProviderStatus()));
                } else {
                    row.setSignProgressText(sourceRecord != null && sourceRecord.getSignatureProgressStatus() != null
                        ? ContractDisplayText.signatureProgress(sourceRecord.getSignatureProgressStatus())
                        : ContractDisplayText.signProgress(row.getContractStatus(), contractType,
                            participantsByRecord.getOrDefault(row.getId(), List.of())));
                }
            }
        }
        return result;
    }

    public ContractManageSummaryVO summary(ContractManageQueryDTO query) {
        ContractManageSummaryVO result = new ContractManageSummaryVO();
        // 状态卡片负责在不同状态间切换，因此统计基数必须忽略当前选中的单一状态；
        // 关键词、合同类型、主体和时间等其它筛选继续生效，避免待签记录看起来像消失。
        result.setTotal(contractMapper.selectCount(buildQuery(query, false)));
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (ContractStatus status : ContractStatus.values()) {
            statusCounts.put(status.getCode(), contractMapper.selectCount(buildQuery(query, false)
                .eq(DistContractSignRecord::getContractStatus, status)));
        }
        Map<String, Long> typeCounts = new LinkedHashMap<>();
        for (ContractType type : ContractType.values()) {
            typeCounts.put(type.getValue(), contractMapper.selectCount(buildQuery(query, false)
                .eq(DistContractSignRecord::getContractType, type)));
        }
        Map<String, Long> archiveCounts = new LinkedHashMap<>();
        for (String status : ARCHIVE_STATUSES) {
            archiveCounts.put(status, contractMapper.selectCount(buildQuery(query, false)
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
        boolean templateComplete = org.apache.commons.lang3.StringUtils.isNotBlank(record.getTemplateCode())
            && org.apache.commons.lang3.StringUtils.isNotBlank(record.getTemplateVersion())
            && org.apache.commons.lang3.StringUtils.isNotBlank(record.getOrganizationRoleKey())
            && (org.apache.commons.lang3.StringUtils.isNotBlank(record.getPersonRoleKey())
                || org.apache.commons.lang3.StringUtils.isNotBlank(record.getCounterpartyOrganizationRoleKey()));
        boolean subjectComplete = record.getCompanyId() != null
            && org.apache.commons.lang3.StringUtils.isNotBlank(record.getCompanyTenantId())
            && org.apache.commons.lang3.StringUtils.isNotBlank(record.getSealId());
        result.setTemplateSnapshotComplete(templateComplete);
        result.setSubjectSnapshotComplete(subjectComplete);
        boolean pendingWithoutFlow = record.getContractStatus() == ContractStatus.PENDING_SIGN
            && org.apache.commons.lang3.StringUtils.isBlank(record.getProviderFlowId());
        result.setSigningAllowed(!pendingWithoutFlow || (templateComplete && subjectComplete));
        if (pendingWithoutFlow && (!templateComplete || !subjectComplete)) {
            result.setBlockingReason("合同快照不完整，请后台取消后重新生成");
            result.setSuggestedAction("ADMIN_CANCEL_AND_RECREATE");
        }
        List<DistContractParticipant> participants = participantMapper.selectList(new LambdaQueryWrapper<DistContractParticipant>()
            .eq(DistContractParticipant::getContractRecordId, recordId)
            .orderByAsc(DistContractParticipant::getSignOrder));
        result.setParticipants(participants.stream().map(this::toParticipantVo).toList());
        result.setSignProgressText(ContractDisplayText.signProgress(result.getContractStatus(),
            record.getContractType() == null ? null : record.getContractType().getValue(), participants));
        if ("qizong_history_import".equals(record.getConfirmSource())
                && record.getSignatureProgressStatus() == ContractSignatureProgressStatus.UNKNOWN) {
            result.setSignProgressText(ContractDisplayText.providerStatus(record.getProviderStatus()));
        } else if (record.getSignatureProgressStatus() != null) {
            result.setSignProgressText(ContractDisplayText.signatureProgress(record.getSignatureProgressStatus()));
        }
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

    /** 撤销前先由提供方撤销，防止本地台账与企宗合同中心不一致。 */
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
            .set(DistContractSignRecord::getSignatureProgressStatus,
                com.ruoyi.server.enums.ContractSignatureProgressStatus.TERMINAL)
            .set(DistContractSignRecord::getProviderStatus, "cancelled")
            .set(DistContractSignRecord::getProviderRequestId, record.getProviderRequestId())
            .set(DistContractSignRecord::getProviderStatusChangedAt, java.time.LocalDateTime.now())
            .set(DistContractSignRecord::getArchiveStatus, "not_required"));
        if (updated != 1) {
            throw new ServiceException("合同状态已变化，请刷新后重试");
        }
    }

    /**
     * 企宗资源只读概览。资源的创建、改名与授权仍由企宗控制台完成，本接口不返回密钥、
     * 完整手机号或证件信息。
     */
    public Map<String, Object> electronicSignResources() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("readiness", providerReadiness());
        result.put("companies", companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .isNotNull(DistCompany::getQizongOrganizationOpenId)).stream().map(company -> Map.of(
                "companyId", company.getId(), "companyName", StringUtils.defaultString(company.getCompanyName()),
                "organizationId", StringUtils.defaultString(company.getQizongOrganizationOpenId()),
                "organizationName", StringUtils.defaultString(company.getQizongOrganizationName()),
                "sealConfigured", StringUtils.isNotBlank(company.getQizongSealId()),
                "signerConfigured", StringUtils.isNotBlank(company.getQizongSignerName())
                    && StringUtils.isNotBlank(company.getQizongSignerMobile()),
                "status", StringUtils.defaultIfBlank(company.getQizongStatus(), "unknown")
            )).toList());
        // 旧流程配置仅为历史合同审计保留，新合同不读取这些记录。
        result.put("flowConfigs", flowConfigMapper.selectList(new LambdaQueryWrapper<DistContractFlowConfig>()
            .eq(DistContractFlowConfig::getProviderCode, "qizong")
            .orderByDesc(DistContractFlowConfig::getUpdateTime)).stream().map(config -> Map.of(
                "id", config.getId(), "configCode", StringUtils.defaultString(config.getConfigCode()),
                "contractType", StringUtils.defaultString(config.getContractType()),
                "templateCode", StringUtils.defaultString(config.getTemplateCode()),
                "templateVersion", StringUtils.defaultString(config.getTemplateVersion()),
                "status", StringUtils.defaultString(config.getStatus()), "legacyOnly", true
            )).toList());
        result.put("managementMode", "企宗电子签控制台 + 本系统主体/模板映射");
        result.put("legacyFlowConfigRuntime", false);
        result.put("templateMappings", templateMappingDiagnostics());
        result.put("pendingRepairCount", contractMapper.selectCount(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .isNull(DistContractSignRecord::getProviderFlowId)
            .and(wrapper -> wrapper.isNull(DistContractSignRecord::getTemplateCode)
                .or().eq(DistContractSignRecord::getTemplateCode, "")
                .or().isNull(DistContractSignRecord::getCompanyId))));
        return result;
    }

    private List<Map<String, Object>> templateMappingDiagnostics() {
        return companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "group")
            .isNull(DistCompany::getParentId)
            .eq(DistCompany::getStatus, "0")
            .orderByAsc(DistCompany::getId)).stream().flatMap(company ->
            java.util.Arrays.stream(ContractType.values()).map(type -> {
                List<DistCompanyContractTemplate> bindings = companyTemplateMapper.selectList(
                    new LambdaQueryWrapper<DistCompanyContractTemplate>()
                        .eq(DistCompanyContractTemplate::getCompanyId, company.getId())
                        .eq(DistCompanyContractTemplate::getTemplateKey, type.getValue())
                        .eq(DistCompanyContractTemplate::getEnabled, "1"));
                DistContractTemplate template = bindings.size() == 1
                    ? templateMapper.selectById(bindings.get(0).getTemplateId()) : null;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("companyId", company.getId());
                item.put("companyName", company.getCompanyName());
                item.put("contractType", type.getValue());
                item.put("bindingCount", bindings.size());
                item.put("templateId", template == null ? null : template.getId());
                item.put("templateCode", template == null ? null : template.getTemplateCode());
                item.put("templateVersion", template == null ? null : template.getTemplateVersion());
                item.put("templateEnabled", template != null && "1".equals(template.getEnabled()));
                item.put("ready", bindings.size() == 1 && template != null
                    && "qizong".equals(template.getProviderCode()) && "1".equals(template.getEnabled()));
                return item;
            })).toList();
    }

    /** 查询企宗模板角色，供后台维护主体×模板映射时核对使用。 */
    public Map<String, Object> electronicSignTemplateRoles(Long companyId, String templateId) {
        return qizongProvider.describeTemplateRecipients(companyId, templateId);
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
        if ("qizong".equals(provider)) {
            result.put("configurationPrefix", "QIZONG_*");
            result.put("objectStorageIndependent", true);
            if (!qizongProperties.isEnabled()) {
                blockers.add("请在 .env 或部署环境设置 QIZONG_ENABLED=true");
            }
            if (StringUtils.isBlank(qizongProperties.getAppKey())
                    || StringUtils.isBlank(qizongProperties.getAppSecret())) {
                blockers.add("请在 .env 或部署环境配置 QIZONG_APP_KEY 和 QIZONG_APP_SECRET");
            }
            if (StringUtils.isBlank(qizongProperties.getMiniProgramAppId())
                    || StringUtils.isBlank(qizongProperties.effectiveMiniProgramOriginalId())) {
                blockers.add("请在 .env 或部署环境配置企宗微信小程序标识");
            }
            if (contractSignProperties.isProductionProfile()
                && StringUtils.defaultString(qizongProperties.getEndpoint()).toLowerCase().contains(".test.")) {
                blockers.add("生产环境不能使用企宗电子签测试 Endpoint");
            }
            if (qizongProperties.isSimulationEnabled()) {
                blockers.add("正式企宗电子签提供方必须关闭 QIZONG_SIMULATION_ENABLED");
            }
            long pendingSimulationCount = contractMapper.selectCount(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderCode, "local_simulation"));
            if (pendingSimulationCount > 0) {
                warnings.add("仍有 " + pendingSimulationCount + " 份本地模拟待签合同；它们不会阻塞新企宗合同");
            }
        }
        if ("local_simulation".equals(provider) && !qizongProperties.isSimulationEnabled()) {
            blockers.add("请在 .env 或部署环境设置 QIZONG_SIMULATION_ENABLED=true");
        }
        if ("local_simulation".equals(provider) && qizongProperties.isSimulationEnabled()
                && !qizongProperties.isSimulationAllowed()) {
            blockers.add("请在 .env 或部署环境设置 QIZONG_SIMULATION_ALLOWED=true");
        }
        result.put("ready", blockers.isEmpty());
        result.put("blockers", blockers);
        result.put("warnings", warnings);
        return result;
    }

    private LambdaQueryWrapper<DistContractSignRecord> buildQuery(ContractManageQueryDTO query) {
        return buildQuery(query, true);
    }

    private LambdaQueryWrapper<DistContractSignRecord> buildQuery(ContractManageQueryDTO query,
                                                                   boolean includeContractStatus) {
        ContractManageQueryDTO effective = query == null ? new ContractManageQueryDTO() : query;
        LambdaQueryWrapper<DistContractSignRecord> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(effective.getContractType())) {
            ContractType type = ContractType.getByValue(effective.getContractType());
            if (type == null) throw new ServiceException("合同类型筛选值非法");
            wrapper.eq(DistContractSignRecord::getContractType, type);
        }
        if (includeContractStatus && StringUtils.isNotBlank(effective.getContractStatus())) {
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
        result.setSignatureProgressStatus(record.getSignatureProgressStatus() == null ? null
            : record.getSignatureProgressStatus().getCode());
        result.setPartyAName(record.getPartyAName());
        result.setPartyBName(record.getPartyBName());
        result.setSignerName(record.getSignerName());
        result.setSignerPhoneMasked(maskPhone(record.getSignerPhone()));
        result.setBizType(record.getBizType() == null ? null : record.getBizType().getValue());
        result.setBizId(record.getBizId());
        result.setCompanyId(record.getCompanyId());
        result.setProviderCode(record.getProviderCode());
        result.setConfirmSource(record.getConfirmSource());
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
        target.setConfirmSource(source.getConfirmSource());
        target.setProviderDocumentId(source.getProviderDocumentId());
        target.setProviderStatus(source.getProviderStatus()); target.setArchiveStatus(source.getArchiveStatus());
        target.setSignatureProgressStatus(source.getSignatureProgressStatus());
        target.setSignProgressText(source.getSignProgressText());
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
        result.setSignatureProgressStatus(ContractDisplayText.signatureProgress(source.getSignatureProgressStatus()));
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

}
