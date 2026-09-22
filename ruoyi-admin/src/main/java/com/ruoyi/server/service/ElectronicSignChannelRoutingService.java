package com.ruoyi.server.service;

import com.ruoyi.server.provider.contract.*;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.config.ContractSignProperties;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.entity.domain.DistContractFlowConfig;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.domain.DistElectronicSignChannelConfig;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractFlowConfigMapper;
import com.ruoyi.server.mapper.DistElectronicSignChannelConfigMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 根据合同类型和主体选择电子签渠道。只在创建合同记录时调用，选择结果随后写入合同快照。
 */
@Service
@RequiredArgsConstructor
public class ElectronicSignChannelRoutingService {
    public static final String QIZONG = "qizong";
    public static final String LOCAL_SIMULATION = "local_simulation";

    private final DistElectronicSignChannelConfigMapper channelMapper;
    private final DistContractFlowConfigMapper flowConfigMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistCompanyMapper companyMapper;
    private final QizongProperties qizongProperties;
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
        List<String> blockers = qizongReadinessBlockers();
        if (!blockers.isEmpty()) {
            throw new ServiceException("企宗电子签当前不可用：" + String.join("；", blockers));
        }
        DistCompany company = matchedCompanyId == null ? null : companyMapper.selectById(matchedCompanyId);
        DistContractTemplate template = requireEnabledTemplate(record, company);
        record.setProviderCode(QIZONG);
        record.setTemplateCode(template.getTemplateCode());
        record.setTemplateVersion(template.getTemplateVersion());
        record.setOrganizationRoleKey(template.getOrganizationRoleKey());
        record.setPersonRoleKey(template.getPersonRoleKey());
        record.setCounterpartyOrganizationRoleKey(template.getCounterpartyOrganizationRoleKey());
        // 新合同仅冻结企宗模板映射；历史合同保留原渠道和流程快照，继续按原数据完成。
        record.setElectronicSignChannelSnapshot("{\"providerCode\":\"qizong\",\"source\":\"contract_template_mapping\",\"templateId\":\""
            + template.getTemplateCode() + "\",\"templateVersion\":\"" + template.getTemplateVersion() + "\"}");
    }

    public List<String> qizongReadinessBlockers() {
        List<String> blockers = new ArrayList<>();
        if (!providerRegistry.supports(QIZONG)) blockers.add("企宗电子签提供方未注册");
        if (!qizongProperties.isEnabled()) blockers.add("未设置 QIZONG_ENABLED=true");
        if (StringUtils.isEmpty(qizongProperties.getAppKey()) || StringUtils.isEmpty(qizongProperties.getAppSecret())) blockers.add("未配置企宗 API 凭证");
        if (StringUtils.isEmpty(qizongProperties.getMiniProgramAppId())
            || StringUtils.isEmpty(qizongProperties.effectiveMiniProgramOriginalId())) {
            blockers.add("未配置企宗微信小程序标识");
        }
        if (qizongProperties.isSimulationEnabled()) blockers.add("真实企宗渠道启用时必须关闭 QIZONG_SIMULATION_ENABLED");
        return blockers;
    }

    public boolean isSimulationPermitted() {
        return !contractSignProperties.isProductionProfile()
            && qizongProperties.isSimulationEnabled() && qizongProperties.isSimulationAllowed();
    }

    /**
     * 企宗控制台是模板、签署顺序与控件的唯一事实来源。本系统只按合同类型和适用公司层级选择
     * 一条启用映射，拒绝多条同等映射，避免再次引入渠道优先级或流程发布概念。
     */
    private DistContractTemplate requireEnabledTemplate(DistContractSignRecord record, DistCompany company) {
        String contractType = record.getContractType().getValue();
        String companyType = company == null ? null : company.getCompanyType();
        List<DistContractTemplate> candidates = templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getTemplateKey, contractType)
            .eq(DistContractTemplate::getProviderCode, QIZONG)
            .eq(DistContractTemplate::getEnabled, "1"));
        List<DistContractTemplate> matched = candidates.stream()
            .filter(item -> StringUtils.isEmpty(item.getApplicableCompanyType())
                || java.util.Objects.equals(item.getApplicableCompanyType(), companyType))
            .sorted(Comparator.comparing((DistContractTemplate item) -> companyType != null
                && companyType.equals(item.getApplicableCompanyType())).reversed())
            .toList();
        if (matched.isEmpty()) {
            throw new ServiceException("缺少已启用的企宗电子签模板映射：" + contractType
                + (companyType == null ? "" : "（适用主体：" + companyType + "）"));
        }
        if (matched.size() > 1 && java.util.Objects.equals(matched.get(0).getApplicableCompanyType(), matched.get(1).getApplicableCompanyType())) {
            throw new ServiceException("企宗电子签模板映射重复，请仅保留一条启用映射：" + contractType);
        }
        DistContractTemplate selected = matched.get(0);
        if (StringUtils.isEmpty(selected.getTemplateCode()) || StringUtils.isEmpty(selected.getTemplateVersion())
            || StringUtils.isEmpty(selected.getOrganizationRoleKey())
            || (StringUtils.isEmpty(selected.getPersonRoleKey())
                && StringUtils.isEmpty(selected.getCounterpartyOrganizationRoleKey()))) {
            throw new ServiceException("企宗电子签模板映射不完整，请维护模板 ID、版本和角色键");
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
        if (flow == null || !"PUBLISHED".equals(flow.getStatus()) || !QIZONG.equals(flow.getProviderCode())) {
            throw new ServiceException("渠道关联的企宗电子签流程配置未发布或不可用");
        }
        return flow;
    }
}
