package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.config.ContractSignProperties;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.domain.DistElectronicSignChannelConfig;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractTemplateMapper;
import com.ruoyi.backend.mapper.DistContractFlowConfigMapper;
import com.ruoyi.backend.mapper.DistElectronicSignChannelConfigMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 根据合同类型和主体选择电子签渠道。只在创建合同记录时调用，选择结果随后写入合同快照。
 */
@Service
@RequiredArgsConstructor
public class ElectronicSignChannelRoutingService {
    public static final String TENCENT_ESS = "tencent_ess";
    public static final String LOCAL_SIMULATION = "local_simulation";

    private final DistElectronicSignChannelConfigMapper channelMapper;
    private final DistContractFlowConfigMapper flowConfigMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistCompanyMapper companyMapper;
    private final TencentEssProperties tencentEssProperties;
    private final ContractSignProperties contractSignProperties;
    private final ElectronicSignProviderRegistry providerRegistry;
    private final ContractFlowConfigResolver flowConfigResolver;

    /** 解析并冻结新合同的渠道与流程配置；已有冻结结果绝不覆盖。 */
    public void freezeForNewRecord(DistContractSignRecord record, Long matchedCompanyId) {
        if (record == null || record.getContractType() == null) {
            throw new ServiceException("合同类型不能为空，无法选择电子签渠道");
        }
        if (record.getElectronicSignChannelConfigId() != null || StringUtils.isNotEmpty(record.getProviderCode())) {
            return;
        }
        List<String> blockers = tencentReadinessBlockers();
        if (!blockers.isEmpty()) {
            throw new ServiceException("腾讯电子签当前不可用：" + String.join("；", blockers));
        }
        DistCompany company = matchedCompanyId == null ? null : companyMapper.selectById(matchedCompanyId);
        DistContractTemplate template = requireEnabledTemplate(record, company);
        record.setProviderCode(TENCENT_ESS);
        record.setTemplateCode(template.getTemplateCode());
        record.setTemplateVersion(template.getTemplateVersion());
        record.setOrganizationRecipientId(template.getOrganizationRecipientId());
        record.setPersonRecipientId(template.getPersonRecipientId());
        // 新合同仅冻结腾讯模板映射；历史合同保留原渠道和流程快照，继续按原数据完成。
        record.setElectronicSignChannelSnapshot("{\"providerCode\":\"tencent_ess\",\"source\":\"contract_template_mapping\",\"templateId\":\""
            + template.getTemplateCode() + "\",\"templateVersion\":\"" + template.getTemplateVersion() + "\"}");
    }

    public List<String> tencentReadinessBlockers() {
        List<String> blockers = new ArrayList<>();
        if (!providerRegistry.supports(TENCENT_ESS)) blockers.add("腾讯电子签提供方未注册");
        if (!tencentEssProperties.isEnabled()) blockers.add("未设置 TENCENT_ESS_ENABLED=true");
        if (StringUtils.isEmpty(tencentEssProperties.getSecretId()) || StringUtils.isEmpty(tencentEssProperties.getSecretKey())) blockers.add("未配置腾讯 API 凭证");
        if (StringUtils.isEmpty(tencentEssProperties.getCallbackVerifyToken()) || StringUtils.isEmpty(tencentEssProperties.getCallbackEncryptionKey())) blockers.add("未配置腾讯回调安全参数");
        if (StringUtils.isEmpty(tencentEssProperties.getAppJumpUrl())) blockers.add("未配置 TENCENT_ESS_APP_JUMP_URL");
        if (tencentEssProperties.isSimulationEnabled()) blockers.add("真实腾讯渠道启用时必须关闭 TENCENT_ESS_SIMULATION_ENABLED");
        return blockers;
    }

    public boolean isSimulationPermitted() {
        return !contractSignProperties.isProductionProfile()
            && tencentEssProperties.isSimulationEnabled() && tencentEssProperties.isSimulationAllowed();
    }

    /**
     * 腾讯后台是模板、签署顺序与控件的唯一事实来源。本系统只按合同类型和适用公司层级选择
     * 一条启用映射，拒绝多条同等映射，避免再次引入渠道优先级或流程发布概念。
     */
    private DistContractTemplate requireEnabledTemplate(DistContractSignRecord record, DistCompany company) {
        String contractType = record.getContractType().getValue();
        String companyType = company == null ? null : company.getCompanyType();
        List<DistContractTemplate> candidates = templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getTemplateKey, contractType)
            .eq(DistContractTemplate::getProviderCode, TENCENT_ESS)
            .eq(DistContractTemplate::getEnabled, "1"));
        List<DistContractTemplate> matched = candidates.stream()
            .filter(item -> StringUtils.isEmpty(item.getApplicableCompanyType())
                || java.util.Objects.equals(item.getApplicableCompanyType(), companyType))
            .sorted(Comparator.comparing((DistContractTemplate item) -> companyType != null
                && companyType.equals(item.getApplicableCompanyType())).reversed())
            .toList();
        if (matched.isEmpty()) {
            throw new ServiceException("缺少已启用的腾讯电子签模板映射：" + contractType
                + (companyType == null ? "" : "（适用主体：" + companyType + "）"));
        }
        if (matched.size() > 1 && java.util.Objects.equals(matched.get(0).getApplicableCompanyType(), matched.get(1).getApplicableCompanyType())) {
            throw new ServiceException("腾讯电子签模板映射重复，请仅保留一条启用映射：" + contractType);
        }
        DistContractTemplate selected = matched.get(0);
        if (StringUtils.isEmpty(selected.getTemplateCode()) || StringUtils.isEmpty(selected.getTemplateVersion())
            || StringUtils.isEmpty(selected.getOrganizationRecipientId()) || StringUtils.isEmpty(selected.getPersonRecipientId())) {
            throw new ServiceException("腾讯电子签模板映射不完整，请维护模板 ID、版本、企业 RecipientId 和个人 RecipientId");
        }
        return selected;
    }

    private List<DistElectronicSignChannelConfig> findEnabled(String contractType, Long companyId, String bizType) {
        return channelMapper.selectList(new LambdaQueryWrapper<DistElectronicSignChannelConfig>()
            .eq(DistElectronicSignChannelConfig::getContractType, contractType)
            .eq(DistElectronicSignChannelConfig::getStatus, "ENABLED"))
            .stream().filter(item -> "GLOBAL".equalsIgnoreCase(item.getScopeType())
                || ("COMPANY".equalsIgnoreCase(item.getScopeType()) && java.util.Objects.equals(item.getCompanyId(), companyId)))
            .filter(item -> StringUtils.isEmpty(item.getMatchBizType()) || java.util.Objects.equals(item.getMatchBizType(), bizType))
            .sorted(Comparator.comparingInt((DistElectronicSignChannelConfig item) -> "COMPANY".equalsIgnoreCase(item.getScopeType()) ? 1 : 0).reversed()
                .thenComparing(DistElectronicSignChannelConfig::getPriority, Comparator.nullsFirst(Integer::compareTo)).reversed()
                .thenComparing(DistElectronicSignChannelConfig::getVersionNo, Comparator.nullsFirst(Integer::compareTo)).reversed())
            .toList();
    }

    private DistContractFlowConfig requirePublishedFlow(DistElectronicSignChannelConfig selected) {
        DistContractFlowConfig flow = flowConfigMapper.selectById(selected.getFlowConfigId());
        if (flow == null || !"PUBLISHED".equals(flow.getStatus()) || !TENCENT_ESS.equals(flow.getProviderCode())) {
            throw new ServiceException("渠道关联的腾讯电子签流程配置未发布或不可用");
        }
        return flow;
    }
}
