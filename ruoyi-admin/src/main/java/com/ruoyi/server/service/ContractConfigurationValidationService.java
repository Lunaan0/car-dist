package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ContractConfigurationException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.config.ContractSignProperties;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistCompanyContractTemplate;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplateFieldMapping;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistCompanyContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractTemplateFieldMappingMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.server.provider.contract.ElectronicSignProviderRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合同运行时唯一的配置校验入口。旧流程/渠道表仍可用于审计，但不参与新合同解析。
 */
@Service
@RequiredArgsConstructor
public class ContractConfigurationValidationService {
    private final QizongProperties qizongProperties;
    private final ContractSignProperties contractSignProperties;
    private final ElectronicSignProviderRegistry providerRegistry;
    private final DistContractTemplateMapper templateMapper;
    private final DistCompanyContractTemplateMapper bindingMapper;
    private final DistContractTemplateFieldMappingMapper fieldMappingMapper;

    public DistContractTemplate validateNewContract(ContractType contractType, DistCompany company) {
        if (contractType == null) {
            throw failure("CONTRACT_TEMPLATE_INVALID", "合同类型不能为空");
        }
        String provider = StringUtils.trim(contractSignProperties.getDefaultProvider());
        if (!"qizong".equals(provider)) {
            return null;
        }
        validateQizongRuntime();
        validateCompany(company);

        List<DistCompanyContractTemplate> bindings = bindingMapper.selectList(
            new LambdaQueryWrapper<DistCompanyContractTemplate>()
                .eq(DistCompanyContractTemplate::getCompanyId, company.getId())
                .eq(DistCompanyContractTemplate::getTemplateKey, contractType.getValue())
                .eq(DistCompanyContractTemplate::getEnabled, "1")
                .orderByAsc(DistCompanyContractTemplate::getId));
        if (bindings.isEmpty()) {
            throw failure("CONTRACT_TEMPLATE_NOT_BOUND", "当前合同类型尚未关联启用的企宗电子签模板",
                Map.of("contractType", contractType.getValue(), "companyId", company.getId(),
                    "action", "ADMIN_CONFIG_REQUIRED"));
        }
        if (bindings.size() > 1) {
            throw failure("CONTRACT_TEMPLATE_INVALID", "签约主体存在多个启用的同类型合同模板，请在后台保留一个",
                Map.of("contractType", contractType.getValue(), "companyId", company.getId(),
                    "action", "ADMIN_CONFIG_REQUIRED"));
        }
        DistContractTemplate template = templateMapper.selectById(bindings.get(0).getTemplateId());
        validateTemplate(contractType, company, template);
        return template;
    }

    public void validateRuntimeReadiness() {
        if ("qizong".equals(StringUtils.trim(contractSignProperties.getDefaultProvider()))) {
            validateQizongRuntime();
        }
    }

    public void validatePendingRecord(DistContractSignRecord record) {
        if (record == null || record.getContractStatus() == null
            || !"pending_sign".equals(record.getContractStatus().getCode())
            || StringUtils.isNotBlank(record.getProviderFlowId())) {
            return;
        }
        if (!"qizong".equals(record.getProviderCode())) {
            return;
        }
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("recordId", record.getId());
        context.put("contractNo", record.getContractNo());
        context.put("contractType", record.getContractType() == null ? null : record.getContractType().getValue());
        context.put("action", "ADMIN_CANCEL_AND_RECREATE");
        if (record.getCompanyId() == null || StringUtils.isBlank(record.getSealId())
            || StringUtils.isBlank(record.getTemplateCode())
            || StringUtils.isBlank(record.getOrganizationRoleKey())
            || (StringUtils.isBlank(record.getPersonRoleKey())
                && StringUtils.isBlank(record.getCounterpartyOrganizationRoleKey()))) {
            throw failure("CONTRACT_RECORD_NEEDS_ADMIN_REPAIR", "合同快照不完整，请后台取消后重新生成", context);
        }
    }

    private void validateQizongRuntime() {
        if (!providerRegistry.supports("qizong")) {
            throw failure("QIZONG_NOT_REGISTERED", "企宗电子签提供方未注册");
        }
        if (!qizongProperties.isEnabled()) {
            throw failure("QIZONG_NOT_ENABLED", "企宗电子签未启用，请配置 QIZONG_ENABLED=true");
        }
        if (StringUtils.isBlank(qizongProperties.getAppKey()) || StringUtils.isBlank(qizongProperties.getAppSecret())) {
            throw failure("QIZONG_CREDENTIAL_MISSING", "企宗电子签 API 凭证未配置");
        }
        if (StringUtils.isBlank(qizongProperties.getMiniProgramAppId())
            || StringUtils.isBlank(qizongProperties.effectiveMiniProgramOriginalId())) {
            throw failure("QIZONG_MINIPROGRAM_MISSING", "企宗微信小程序标识未配置");
        }
        if (qizongProperties.isSimulationEnabled()) {
            throw failure("QIZONG_SIMULATION_ENABLED", "正式企宗电子签模式必须关闭模拟开关");
        }
    }

    private void validateCompany(DistCompany company) {
        if (company == null || company.getId() == null) {
            throw failure("HEADQUARTERS_NOT_READY", "请先维护一个启用的集团类型总公司");
        }
        if (!"group".equals(company.getCompanyType()) || company.getParentId() != null
            || !"0".equals(company.getStatus())) {
            throw failure("HEADQUARTERS_NOT_READY", "签约主体必须是启用的集团类型总公司");
        }
        // 企业自有应用为应用所属总部发起签署时，企宗允许不传 organizationOpenId；
        // 只有代子公司发起时才需要该字段。这里与主体联机校验和真实请求保持同一口径。
        if (StringUtils.isBlank(company.getQizongOrganizationName())
            || StringUtils.isBlank(company.getQizongOperatorOpenId())
            || StringUtils.isBlank(company.getQizongSealId())
            || StringUtils.isBlank(company.getQizongSignerName())
            || StringUtils.isBlank(company.getQizongSignerMobile())) {
            throw failure("HEADQUARTERS_NOT_READY", "集团总公司企宗企业名称、经办人、印章或签署人资料不完整",
                Map.of("companyId", company.getId(), "action", "ADMIN_CONFIG_REQUIRED"));
        }
    }

    private void validateTemplate(ContractType contractType, DistCompany company, DistContractTemplate template) {
        if (template == null || !"qizong".equals(template.getProviderCode()) || !"1".equals(template.getEnabled())) {
            throw failure("CONTRACT_TEMPLATE_INVALID", "签约主体关联的企宗合同模板不存在或已停用",
                Map.of("contractType", contractType.getValue(), "companyId", company.getId(),
                    "action", "ADMIN_CONFIG_REQUIRED"));
        }
        if (StringUtils.isBlank(template.getTemplateCode()) || StringUtils.isBlank(template.getTemplateVersion())
            || StringUtils.isBlank(template.getOrganizationRoleKey())
            || (StringUtils.isBlank(template.getPersonRoleKey())
                && StringUtils.isBlank(template.getCounterpartyOrganizationRoleKey()))) {
            throw failure("CONTRACT_TEMPLATE_INVALID", "企宗电子签模板 ID、版本或角色键配置不完整",
                Map.of("templateId", template.getId(), "contractType", contractType.getValue(),
                    "action", "ADMIN_CONFIG_REQUIRED"));
        }
        List<DistContractTemplateFieldMapping> mappings = fieldMappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getTemplateId, template.getId())
                .eq(DistContractTemplateFieldMapping::getEnabled, "1"));
        for (DistContractTemplateFieldMapping mapping : mappings) {
            if (StringUtils.isBlank(mapping.getComponentId())
                || (mapping.getFixedValueId() == null && mapping.getDateRuleId() == null
                    && StringUtils.isBlank(mapping.getSourceKey()))) {
                throw failure("CONTRACT_TEMPLATE_INVALID", "企宗电子签模板字段映射不完整",
                    Map.of("templateId", template.getId(), "mappingId", mapping.getId(),
                        "action", "ADMIN_CONFIG_REQUIRED"));
            }
        }
    }

    private ContractConfigurationException failure(String code, String message) {
        return new ContractConfigurationException(code, message);
    }

    private ContractConfigurationException failure(String code, String message, Map<String, Object> context) {
        return new ContractConfigurationException(code, message, context);
    }
}
