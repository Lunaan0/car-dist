package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.config.ContractSignProperties;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.dto.ContractManageQueryDTO;
import com.ruoyi.backend.entity.vo.ContractManageDetailVO;
import com.ruoyi.backend.entity.vo.ContractManageExportVO;
import com.ruoyi.backend.entity.vo.ContractManageSummaryVO;
import com.ruoyi.backend.entity.vo.ContractManageVO;
import com.ruoyi.backend.entity.vo.ContractParticipantManageVO;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.mapper.DistContractParticipantMapper;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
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

    public List<ContractManageExportVO> listExportData(ContractManageQueryDTO query) {
        return contractMapper.selectList(buildQuery(query).orderByDesc(DistContractSignRecord::getSignedAt))
            .stream().limit(10_000).map(this::toExportVo).toList();
    }

    public Map<String, Object> providerReadiness() {
        String provider = StringUtils.defaultString(contractSignProperties.getDefaultProvider()).trim();
        List<String> blockers = new java.util.ArrayList<>();
        if (!electronicSignProviderRegistry.supports(provider)) {
            blockers.add("默认签署提供方未注册");
        }
        if ("tencent_ess".equals(provider) && !tencentEssProperties.isEnabled()) {
            blockers.add("腾讯电子签服务未启用");
        }
        if ("tencent_ess".equals(provider)
                && (StringUtils.isBlank(tencentEssProperties.getSecretId())
                || StringUtils.isBlank(tencentEssProperties.getSecretKey()))) {
            blockers.add("腾讯电子签全局访问凭证未配置");
        }
        if ("tencent_ess".equals(provider)) {
            long pendingSimulationCount = contractMapper.selectCount(new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
                .eq(DistContractSignRecord::getProviderCode, "local_simulation"));
            if (pendingSimulationCount > 0) {
                blockers.add("仍有 " + pendingSimulationCount + " 份本地模拟待签合同需要完成或取消");
            }
        }
        if ("local_simulation".equals(provider) && !tencentEssProperties.isSimulationEnabled()) {
            blockers.add("本地模拟签署未启用");
        }
        return Map.of("defaultProvider", provider, "ready", blockers.isEmpty(), "blockers", blockers);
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
        result.setProviderFlowId(record.getProviderFlowId());
        result.setProviderStatus(record.getProviderStatus());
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
        target.setProviderCode(source.getProviderCode()); target.setProviderFlowId(source.getProviderFlowId());
        target.setProviderStatus(source.getProviderStatus()); target.setArchiveStatus(source.getArchiveStatus());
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
}
