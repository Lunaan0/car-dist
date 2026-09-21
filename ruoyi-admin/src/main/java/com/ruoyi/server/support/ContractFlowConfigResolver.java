package com.ruoyi.server.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractFlowConfig;
import com.ruoyi.server.entity.domain.DistContractFlowFieldMapping;
import com.ruoyi.server.entity.domain.DistContractFlowParticipant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractFlowConfigMapper;
import com.ruoyi.server.mapper.DistContractFlowFieldMappingMapper;
import com.ruoyi.server.mapper.DistContractFlowParticipantMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.qizong.service.QizongTemplateMappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 根据合同上下文选择唯一已发布流程，并在合同创建时生成不可变快照。
 * 主体专属配置优先于全局配置；冲突时直接失败，避免静默选择错误模板。
 */
@Component
@RequiredArgsConstructor
public class ContractFlowConfigResolver {
    private final DistContractFlowConfigMapper configMapper;
    private final DistContractFlowParticipantMapper participantMapper;
    private final DistContractFlowFieldMappingMapper fieldMappingMapper;
    private final DistCompanyMapper companyMapper;
    private final ObjectMapper objectMapper;

    public DistContractFlowConfig resolve(String contractType, String providerCode,
                                          Long companyId, String companyType,
                                          String roleType, String bizType) {
        if (!QizongTemplateMappingService.PROVIDER_CODE.equals(providerCode)) {
            throw new ServiceException("电子签流程供应商只能使用企宗电子签");
        }
        List<DistContractFlowConfig> candidates = configMapper.selectList(
            new LambdaQueryWrapper<DistContractFlowConfig>()
                .eq(DistContractFlowConfig::getContractType, contractType)
                .eq(DistContractFlowConfig::getProviderCode, providerCode)
                .eq(DistContractFlowConfig::getStatus, "PUBLISHED")
                .orderByDesc(DistContractFlowConfig::getPriority)
                .orderByDesc(DistContractFlowConfig::getVersionNo));
        List<DistContractFlowConfig> matched = candidates.stream()
            .filter(item -> matches(item, companyId, companyType, roleType, bizType))
            .sorted((left, right) -> {
                int result = Integer.compare(specificity(right), specificity(left));
                if (result != 0) return result;
                result = Integer.compare(value(right.getPriority()), value(left.getPriority()));
                if (result != 0) return result;
                return Integer.compare(value(right.getVersionNo()), value(left.getVersionNo()));
            })
            .toList();
        if (matched.isEmpty()) {
            throw new ServiceException("未找到可用的电子签流程配置：" + contractType);
        }
        DistContractFlowConfig selected = matched.get(0);
        int selectedScore = specificity(selected);
        int selectedPriority = selected.getPriority() == null ? 0 : selected.getPriority();
        List<DistContractFlowConfig> conflicts = matched.stream()
            .filter(item -> specificity(item) == selectedScore
                && (item.getPriority() == null ? 0 : item.getPriority()) == selectedPriority
                && value(item.getVersionNo()) == value(selected.getVersionNo()))
            .toList();
        if (conflicts.size() > 1) {
            throw new ServiceException("电子签流程配置匹配冲突，请调整优先级：" + contractType);
        }
        if ("COMPANY".equalsIgnoreCase(selected.getScopeType())
            && selected.getCompanyId() != null && !selected.getCompanyId().equals(companyId)) {
            throw new ServiceException("电子签主体配置与合同主体不匹配");
        }
        return selected;
    }

    public DistContractFlowConfig resolveForRecord(DistContractSignRecord record, DistUser user) {
        Long companyId = record.getCompanyId();
        String companyType = null;
        if (companyId != null) {
            DistCompany company = companyMapper.selectById(companyId);
            companyType = company == null ? null : company.getCompanyType();
        }
        String roleType = user == null || user.getRoleType() == null ? null : user.getRoleType().getCode();
        return resolve(record.getContractType().getValue(),
            record.getProviderCode() == null ? "qizong" : record.getProviderCode(),
            companyId, companyType, roleType,
            record.getBizType() == null ? null : record.getBizType().getValue());
    }

    public void freeze(DistContractSignRecord record, DistContractFlowConfig config) {
        try {
            record.setFlowConfigId(config.getId());
            record.setFlowConfigVersion(config.getVersionNo());
            record.setFlowConfigSnapshot(objectMapper.writeValueAsString(snapshot(config)));
            Map<String, Object> selection = new LinkedHashMap<>();
            selection.put("contractType", record.getContractType() == null ? null : record.getContractType().getValue());
            selection.put("providerCode", record.getProviderCode());
            selection.put("companyId", record.getCompanyId());
            selection.put("userId", record.getUserId());
            selection.put("bizType", record.getBizType() == null ? null : record.getBizType().getValue());
            selection.put("bizId", record.getBizId());
            selection.put("configId", config.getId());
            selection.put("configCode", config.getConfigCode());
            selection.put("versionNo", config.getVersionNo());
            record.setFlowSelectionSnapshot(objectMapper.writeValueAsString(selection));
        } catch (Exception exception) {
            throw new ServiceException("冻结电子签流程配置失败：" + exception.getMessage());
        }
    }

    /** 迁移后的历史待签合同可能只有 flow_config_id，首次继续签署前补齐不可变快照。 */
    public boolean ensureFrozenSnapshot(DistContractSignRecord record) {
        if (record == null || record.getFlowConfigId() == null
            || (record.getFlowConfigSnapshot() != null && !record.getFlowConfigSnapshot().isBlank())) {
            return false;
        }
        DistContractFlowConfig config = configMapper.selectById(record.getFlowConfigId());
        if (config == null) {
            throw new ServiceException("合同引用的电子签流程配置不存在：" + record.getFlowConfigId());
        }
        freeze(record, config);
        return true;
    }

    /** 返回合同创建时冻结的流程配置；只读用于恢复模板展示和参与方编号。 */
    public DistContractFlowConfig requireFrozenFlowConfig(DistContractSignRecord record) {
        if (record == null || record.getFlowConfigId() == null) {
            throw new ServiceException("合同未冻结电子签流程配置");
        }
        DistContractFlowConfig config = configMapper.selectById(record.getFlowConfigId());
        if (config == null) {
            throw new ServiceException("合同引用的电子签流程配置不存在：" + record.getFlowConfigId());
        }
        return config;
    }

    public List<DistContractFlowParticipant> participants(Long configId) {
        return participantMapper.selectList(new LambdaQueryWrapper<DistContractFlowParticipant>()
            .eq(DistContractFlowParticipant::getFlowConfigId, configId)
            .eq(DistContractFlowParticipant::getEnabled, true)
            .orderByAsc(DistContractFlowParticipant::getSignOrder));
    }

    public List<DistContractFlowFieldMapping> fieldMappings(Long configId) {
        return fieldMappingMapper.selectList(new LambdaQueryWrapper<DistContractFlowFieldMapping>()
            .eq(DistContractFlowFieldMapping::getFlowConfigId, configId)
            .eq(DistContractFlowFieldMapping::getEnabled, true));
    }

    private boolean matches(DistContractFlowConfig item, Long companyId, String companyType,
                            String roleType, String bizType) {
        if ("COMPANY".equalsIgnoreCase(item.getScopeType()) && !java.util.Objects.equals(item.getCompanyId(), companyId)) return false;
        return match(item.getMatchCompanyType(), companyType)
            && match(item.getMatchRoleType(), roleType)
            && match(item.getMatchBizType(), bizType);
    }

    private boolean match(String expected, String actual) {
        return expected == null || expected.isBlank() || expected.equals(actual);
    }

    private int specificity(DistContractFlowConfig item) {
        int score = "COMPANY".equalsIgnoreCase(item.getScopeType()) ? 8 : 0;
        if (item.getMatchCompanyType() != null && !item.getMatchCompanyType().isBlank()) score += 4;
        if (item.getMatchRoleType() != null && !item.getMatchRoleType().isBlank()) score += 2;
        if (item.getMatchBizType() != null && !item.getMatchBizType().isBlank()) score++;
        return score;
    }

    private int value(Integer value) {
        return value == null ? 0 : value;
    }

    private Map<String, Object> snapshot(DistContractFlowConfig config) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("configId", config.getId());
        snapshot.put("configCode", config.getConfigCode());
        snapshot.put("versionNo", config.getVersionNo());
        snapshot.put("contractType", config.getContractType());
        snapshot.put("providerCode", config.getProviderCode());
        snapshot.put("templateId", config.getTemplateId());
        snapshot.put("templateCode", config.getTemplateCode());
        snapshot.put("templateVersion", config.getTemplateVersion());
        snapshot.put("flowType", config.getFlowType());
        snapshot.put("unordered", config.getUnordered());
        snapshot.put("deadlineSeconds", config.getDeadlineSeconds());
        snapshot.put("remindedOnSeconds", config.getRemindedOnSeconds());
        snapshot.put("customShowMap", config.getCustomShowMap());
        snapshot.put("archivePolicy", config.getArchivePolicy());
        snapshot.put("participants", participants(config.getId()));
        snapshot.put("fieldMappings", fieldMappings(config.getId()));
        return snapshot;
    }
}
