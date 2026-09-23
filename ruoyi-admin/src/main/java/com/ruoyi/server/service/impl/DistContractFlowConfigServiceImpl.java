package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.extend.qizong.service.impl.QizongElectronicSignProvider;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractFlowConfig;
import com.ruoyi.server.entity.domain.DistContractFlowFieldMapping;
import com.ruoyi.server.entity.domain.DistContractFlowParticipant;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.dto.DistContractFlowConfigSaveDTO;
import com.ruoyi.server.entity.vo.DistContractFlowConfigVO;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractFlowConfigMapper;
import com.ruoyi.server.mapper.DistContractFlowFieldMappingMapper;
import com.ruoyi.server.mapper.DistContractFlowParticipantMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.server.support.ContractFlowConfigResolver;
import com.ruoyi.server.service.IDistContractFlowConfigService;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 电子签流程配置后台服务，负责版本、发布和安全白名单校验。 */
@Service
@RequiredArgsConstructor
public class DistContractFlowConfigServiceImpl
        extends ServiceImpl<DistContractFlowConfigMapper, DistContractFlowConfig>
        implements IDistContractFlowConfigService {
    /** 流程配置只描述企宗模板发起；本地模拟合同不读取这套配置。 */
    private static final String QIZONG_PROVIDER_CODE = "qizong";
    private static final Set<String> ALLOWED_SOURCE_KEYS = Set.of(
        "orderId", "orderNo", "storeId", "storeName", "partyAName", "buyerUserId", "buyerName",
        "purchaseMode", "fullPaymentSelected", "loanSelected", "freeCarSelected", "totalAmountCents",
        "depositAmountCents", "vehiclePriceCents", "baseVehiclePriceCents", "packageAdjustmentCents",
        "totalAmountUppercase", "vehiclePriceUppercase", "vehicleBrandModel", "vehicleBrand", "vehicleModelName", "vehicleVariantName", "vehicleColor",
        "customerServiceFeeCents", "gpsFeeCents", "otherFeeCents",
        "purchaseTaxCents", "insuranceCents", "licenseServiceFeeCents", "downPaymentCents",
        "vehicleDownPaymentCents", "upfrontPaymentCents", "financedPrincipalCents", "loanYears",
        "agreementType", "contractTitle", "templateVersion", "applicantUserId", "applicantName",
        "promotionCode", "companyId", "companyName", "unifiedSocialCreditCode", "registeredAddress",
        "storeLocation", "qualifiedOrderCount", "targetOrderCount", "termMonths", "managerRewardCents",
        "qualificationId", "agentUserId", "provinceName", "cityName", "districtName", "organizationLevel",
        "partyBName", "signerName", "signerPhone", "contractNo", "testCreatedDate"
    );
    private static final Set<String> ALLOWED_CONTRACT_TYPES = Set.of(
        "car_purchase", "marketing_manager", "store_cooperation", "area_authorization", "region_operation",
        // 兼容历史模板目录中的三类分级经营协议，正式新合同仍优先使用 region_operation。
        "province_operation", "city_operation", "district_operation");

    private final DistContractFlowConfigMapper configMapper;
    private final DistContractFlowParticipantMapper participantMapper;
    private final DistContractFlowFieldMappingMapper fieldMappingMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistCompanyMapper companyMapper;
    private final ContractFlowConfigResolver resolver;
    private final ObjectMapper objectMapper;
    private final QizongProperties qizongProperties;
    private final QizongElectronicSignProvider qizongProvider;

    @Override
    public IPage<DistContractFlowConfigVO> page(Integer pageNum, Integer pageSize, String contractType,
                                                String scopeType, String status, Long companyId) {
        IPage<DistContractFlowConfig> source = configMapper.selectPage(
            new Page<>(pageNum == null || pageNum < 1 ? 1 : pageNum,
                pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100)),
            new LambdaQueryWrapper<DistContractFlowConfig>()
                .eq(StringUtils.hasText(contractType), DistContractFlowConfig::getContractType, contractType)
                .eq(StringUtils.hasText(scopeType), DistContractFlowConfig::getScopeType, scopeType)
                .eq(StringUtils.hasText(status), DistContractFlowConfig::getStatus, status)
                .eq(companyId != null, DistContractFlowConfig::getCompanyId, companyId)
                .orderByDesc(DistContractFlowConfig::getUpdateTime)
                .orderByDesc(DistContractFlowConfig::getVersionNo));
        Page<DistContractFlowConfigVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(this::toVo).toList());
        return result;
    }

    @Override
    public DistContractFlowConfigVO get(Long id) {
        return toVo(required(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createDraft(DistContractFlowConfigSaveDTO dto) {
        validateInput(dto, false);
        DistContractFlowConfig entity = new DistContractFlowConfig();
        copy(dto, entity);
        entity.setVersionNo(nextVersion(dto.getConfigCode()));
        entity.setStatus("DRAFT");
        entity.setValidationStatus("NOT_VALIDATED");
        entity.setCreateBy(SecurityUtils.getUsername());
        entity.setCreateTime(new Date());
        entity.setUpdateBy(SecurityUtils.getUsername());
        configMapper.insert(entity);
        replaceChildren(entity.getId(), dto);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDraft(DistContractFlowConfigSaveDTO dto) {
        if (dto.getId() == null) throw new ServiceException("流程配置 ID 不能为空");
        DistContractFlowConfig entity = required(dto.getId());
        if ("PUBLISHED".equals(entity.getStatus())) throw new ServiceException("已发布配置不可直接编辑，请复制新版本");
        validateInput(dto, false);
        copy(dto, entity);
        entity.setValidationStatus("NOT_VALIDATED");
        entity.setValidationReport(null);
        entity.setUpdateBy(SecurityUtils.getUsername());
        entity.setUpdateTime(new Date());
        configMapper.updateById(entity);
        replaceChildren(entity.getId(), dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copy(Long id) {
        DistContractFlowConfig source = required(id);
        DistContractFlowConfigSaveDTO dto = new DistContractFlowConfigSaveDTO();
        dto.setConfigCode(source.getConfigCode() + "-copy-" + System.currentTimeMillis());
        dto.setContractType(source.getContractType());
        dto.setProviderCode(source.getProviderCode());
        dto.setTemplateId(source.getTemplateId());
        dto.setTemplateCode(source.getTemplateCode());
        dto.setTemplateVersion(source.getTemplateVersion());
        dto.setScopeType(source.getScopeType());
        dto.setCompanyId(source.getCompanyId());
        dto.setMatchCompanyType(source.getMatchCompanyType());
        dto.setMatchRoleType(source.getMatchRoleType());
        dto.setMatchBizType(source.getMatchBizType());
        dto.setPriority(source.getPriority());
        dto.setFlowType(source.getFlowType());
        dto.setUnordered(source.getUnordered());
        dto.setDeadlineSeconds(source.getDeadlineSeconds());
        dto.setRemindedOnSeconds(source.getRemindedOnSeconds());
        dto.setCustomShowMap(source.getCustomShowMap());
        dto.setArchivePolicy(source.getArchivePolicy());
        for (DistContractFlowParticipant item : resolver.participants(id)) dto.getParticipants().add(toParticipantDto(item));
        for (DistContractFlowFieldMapping item : resolver.fieldMappings(id)) dto.getFieldMappings().add(toFieldDto(item));
        return createDraft(dto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> validate(Long id) {
        DistContractFlowConfig entity = required(id);
        Map<String, Object> report = new LinkedHashMap<>();
        try {
            DistContractFlowConfigSaveDTO dto = fromEntity(entity);
            validateInput(dto, true);
            DistCompany company = entity.getCompanyId() == null ? null : companyMapper.selectById(entity.getCompanyId());
            boolean remote = company != null && "ready".equals(company.getQizongStatus()) && qizongProperties.isEnabled();
            if (remote) {
                qizongProvider.verifyFlowConfiguration(company, entity, resolver.participants(id));
            }
            report.put("ok", true);
            report.put("level", remote ? "REMOTE" : "LOCAL");
            report.put("message", remote
                ? "本地规则和企宗模板、参与方、印章联机校验通过" : "本地规则和企宗请求参数结构校验通过；主体就绪后可执行联机模板校验");
            report.put("checkedAt", LocalDateTime.now());
            entity.setStatus("VALIDATED");
            entity.setValidationStatus("PASSED");
        } catch (ServiceException exception) {
            // 校验失败也要留存报告，后台可直接查看原因；失败配置不会进入 VALIDATED/PUBLISHED。
            report.put("ok", false);
            report.put("level", "LOCAL");
            report.put("message", exception.getMessage());
            report.put("checkedAt", LocalDateTime.now());
            if (!"PUBLISHED".equals(entity.getStatus())) entity.setStatus("DRAFT");
            entity.setValidationStatus("FAILED");
        }
        entity.setValidationReport(writeJson(report));
        entity.setUpdateBy(SecurityUtils.getUsername());
        entity.setUpdateTime(new Date());
        configMapper.updateById(entity);
        return report;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long id) {
        DistContractFlowConfig entity = required(id);
        if (!"VALIDATED".equals(entity.getStatus()) && !"PUBLISHED".equals(entity.getStatus())) {
            throw new ServiceException("流程配置必须先通过校验才能发布");
        }
        validateInput(fromEntity(entity), true);
        LambdaUpdateWrapper<DistContractFlowConfig> archiveWrapper = new LambdaUpdateWrapper<DistContractFlowConfig>()
            .eq(DistContractFlowConfig::getContractType, entity.getContractType())
            .eq(DistContractFlowConfig::getProviderCode, entity.getProviderCode())
            .eq(DistContractFlowConfig::getScopeType, entity.getScopeType())
            .eq(DistContractFlowConfig::getStatus, "PUBLISHED")
            .ne(DistContractFlowConfig::getId, entity.getId())
            .set(DistContractFlowConfig::getStatus, "ARCHIVED")
            .set(DistContractFlowConfig::getUpdateBy, SecurityUtils.getUsername())
            .set(DistContractFlowConfig::getUpdateTime, new Date());
        addNullableEquals(archiveWrapper, DistContractFlowConfig::getCompanyId, entity.getCompanyId());
        addNullableEquals(archiveWrapper, DistContractFlowConfig::getMatchCompanyType, entity.getMatchCompanyType());
        addNullableEquals(archiveWrapper, DistContractFlowConfig::getMatchRoleType, entity.getMatchRoleType());
        addNullableEquals(archiveWrapper, DistContractFlowConfig::getMatchBizType, entity.getMatchBizType());
        configMapper.update(null, archiveWrapper);
        entity.setStatus("PUBLISHED");
        entity.setPublishedBy(SecurityUtils.getUsername());
        entity.setPublishedAt(LocalDateTime.now());
        entity.setUpdateBy(SecurityUtils.getUsername());
        entity.setUpdateTime(new Date());
        configMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disable(Long id) {
        DistContractFlowConfig entity = required(id);
        if ("ARCHIVED".equals(entity.getStatus())) throw new ServiceException("历史配置不能再次停用");
        entity.setStatus("DISABLED");
        entity.setUpdateBy(SecurityUtils.getUsername());
        entity.setUpdateTime(new Date());
        configMapper.updateById(entity);
    }

    @Override
    public List<DistContractTemplate> templateOptions(String providerCode) {
        String requestedProvider = StringUtils.hasText(providerCode) ? providerCode.trim() : QIZONG_PROVIDER_CODE;
        if (!QIZONG_PROVIDER_CODE.equals(requestedProvider)) {
            throw new ServiceException("流程模板供应商只能使用企宗电子签");
        }
        return templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getProviderCode, QIZONG_PROVIDER_CODE)
            .orderByAsc(DistContractTemplate::getTemplateKey));
    }

    @Override
    public Map<String, Object> metadata() {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, String> labels = Map.of(
            "car_purchase", "购车合同", "marketing_manager", "营销经理协议",
            "store_cooperation", "门店合作协议", "area_authorization", "区域授权协议",
            "region_operation", "区域运营协议");
        List<Map<String, Object>> contractTypes = new ArrayList<>();
        labels.forEach((value, label) -> contractTypes.add(option(value, label)));
        contractTypes.add(option("province_operation", "省级分公司经营协议"));
        contractTypes.add(option("city_operation", "市级分公司经营协议"));
        contractTypes.add(option("district_operation", "区县级分公司经营协议"));
        result.put("contractTypes", contractTypes);
        List<Map<String, Object>> flowTypes = new ArrayList<>();
        flowTypes.add(option("car_purchase", "购车合同流程"));
        flowTypes.add(option("marketing_manager", "营销经理协议流程"));
        flowTypes.add(option("store_cooperation", "门店合作协议流程"));
        flowTypes.add(option("area_authorization", "区域授权协议流程"));
        flowTypes.add(option("region_operation", "区域运营协议流程"));
        flowTypes.add(option("province_operation", "省级分公司经营协议流程"));
        flowTypes.add(option("city_operation", "市级分公司经营协议流程"));
        flowTypes.add(option("district_operation", "区县级分公司经营协议流程"));
        result.put("flowTypes", flowTypes);
        result.put("companyTypes", List.of(
            Map.<String, Object>of("value", "group", "label", "集团"),
            Map.<String, Object>of("value", "province", "label", "省级分公司"),
            Map.<String, Object>of("value", "city", "label", "市级分公司"),
            Map.<String, Object>of("value", "district", "label", "区县分公司"),
            Map.<String, Object>of("value", "store", "label", "门店")));
        result.put("participantTypes", List.of(
            Map.<String, Object>of("value", "organization", "label", "企业"),
            Map.<String, Object>of("value", "person", "label", "个人")));
        result.put("approverTypes", List.of(
            Map.<String, Object>of("value", 0, "label", "企业普通签署"),
            Map.<String, Object>of("value", 1, "label", "个人签署"),
            Map.<String, Object>of("value", 3, "label", "企业静默签署")));
        Map<String, String> sourceLabels = Map.ofEntries(
            Map.entry("orderId", "订单 ID"), Map.entry("orderNo", "订单编号"),
            Map.entry("storeId", "门店 ID"), Map.entry("storeName", "门店名称"),
            Map.entry("partyAName", "甲方名称"), Map.entry("buyerUserId", "购车人 ID"),
            Map.entry("buyerName", "购车人姓名"), Map.entry("purchaseMode", "购车方式"),
            Map.entry("fullPaymentSelected", "是否全款"), Map.entry("loanSelected", "是否贷款"),
            Map.entry("freeCarSelected", "是否赠车"), Map.entry("totalAmountCents", "合同总金额（分）"),
            Map.entry("depositAmountCents", "定金金额（分）"), Map.entry("vehiclePriceCents", "车辆价格（分）"),
            Map.entry("totalAmountUppercase", "落地总价大写"), Map.entry("vehiclePriceUppercase", "裸车价大写"),
            Map.entry("vehicleBrandModel", "车辆品牌型号"), Map.entry("vehicleBrand", "车辆品牌"),
            Map.entry("vehicleModelName", "车辆车型"), Map.entry("vehicleVariantName", "车辆配置版本"),
            Map.entry("vehicleColor", "车身颜色"), Map.entry("customerServiceFeeCents", "客户服务费（分）"),
            Map.entry("gpsFeeCents", "GPS费（分）"), Map.entry("otherFeeCents", "其他综合杂费（客户服务费+GPS费，分）"),
            Map.entry("baseVehiclePriceCents", "基础车价（分）"), Map.entry("packageAdjustmentCents", "套餐调整金额（分）"),
            Map.entry("purchaseTaxCents", "购置税（分）"), Map.entry("insuranceCents", "保险费（分）"),
            Map.entry("licenseServiceFeeCents", "上牌服务费（分）"), Map.entry("downPaymentCents", "首付款（分）"),
            Map.entry("vehicleDownPaymentCents", "车辆首付款（分）"), Map.entry("upfrontPaymentCents", "前期付款（分）"),
            Map.entry("financedPrincipalCents", "融资本金（分）"), Map.entry("loanYears", "贷款年限"),
            Map.entry("agreementType", "协议类型"), Map.entry("contractTitle", "合同标题"),
            Map.entry("templateVersion", "模板版本"), Map.entry("applicantUserId", "申请人 ID"),
            Map.entry("applicantName", "申请人姓名"), Map.entry("promotionCode", "推广码"),
            Map.entry("companyId", "主体 ID"), Map.entry("companyName", "主体名称"),
            Map.entry("unifiedSocialCreditCode", "统一社会信用代码"), Map.entry("registeredAddress", "注册地址"),
            Map.entry("storeLocation", "门店地址"), Map.entry("qualifiedOrderCount", "达标订单数"),
            Map.entry("targetOrderCount", "目标订单数"), Map.entry("termMonths", "协议期限（月）"),
            Map.entry("managerRewardCents", "经理奖励（分）"), Map.entry("qualificationId", "资格 ID"),
            Map.entry("agentUserId", "代理人 ID"), Map.entry("provinceName", "省份"),
            Map.entry("cityName", "城市"), Map.entry("districtName", "区县"),
            Map.entry("organizationLevel", "主体级别"));
        result.put("fieldSources", ALLOWED_SOURCE_KEYS.stream().sorted()
            .map(key -> Map.<String, Object>of("value", key, "label", sourceLabels.getOrDefault(key, key)))
            .toList());
        result.put("valueTypes", List.of(
            Map.<String, Object>of("value", "TEXT", "label", "文本"), Map.<String, Object>of("value", "NUMBER", "label", "数字"),
            Map.<String, Object>of("value", "BOOLEAN", "label", "布尔值"), Map.<String, Object>of("value", "DATE", "label", "日期")));
        result.put("transformTypes", List.of(
            Map.<String, Object>of("value", "TEXT", "label", "文本"), Map.<String, Object>of("value", "MONEY_CENTS", "label", "金额（分转元）"),
            Map.<String, Object>of("value", "BOOLEAN", "label", "布尔值"), Map.<String, Object>of("value", "DATE", "label", "日期")));
        result.put("notifyTypes", List.of(
            Map.<String, Object>of("value", "NONE", "label", "不通知"), Map.<String, Object>of("value", "SMS", "label", "短信"),
            Map.<String, Object>of("value", "EMAIL", "label", "邮件")));
        result.put("roleTypes", List.of(
            Map.<String, Object>of("value", "owner", "label", "车主"), Map.<String, Object>of("value", "salesman", "label", "业务员"),
            Map.<String, Object>of("value", "store", "label", "门店"), Map.<String, Object>of("value", "district_agent", "label", "区级代理"),
            Map.<String, Object>of("value", "city_agent", "label", "市级代理"), Map.<String, Object>of("value", "province_agent", "label", "省级代理"),
            Map.<String, Object>of("value", "admin", "label", "管理员")));
        result.put("bizTypes", List.of(
            Map.<String, Object>of("value", "car_order", "label", "购车订单"), Map.<String, Object>of("value", "dist_user_role", "label", "人员资格"),
            Map.<String, Object>of("value", "dist_store", "label", "门店业务")));
        result.put("participantRoles", List.of(
            Map.<String, Object>of("value", "party_a_company", "label", "甲方企业"), Map.<String, Object>of("value", "party_b_company", "label", "乙方企业"),
            Map.<String, Object>of("value", "buyer", "label", "购车人"), Map.<String, Object>of("value", "applicant", "label", "申请人"),
            Map.<String, Object>of("value", "marketing_manager", "label", "营销经理")));
        return result;
    }

    @Override
    public List<String> fieldSources() {
        return ALLOWED_SOURCE_KEYS.stream().sorted().toList();
    }

    @Override
    public Map<String, Object> resolutionPreview(String contractType, Long companyId, String roleType, String bizType) {
        DistCompany company = companyId == null ? null : companyMapper.selectById(companyId);
        DistContractFlowConfig config = resolver.resolve(contractType, "qizong", companyId,
            company == null ? null : company.getCompanyType(), roleType, bizType);
        return Map.of("configId", config.getId(), "configCode", config.getConfigCode(),
            "versionNo", config.getVersionNo(), "status", config.getStatus());
    }

    private DistContractFlowConfig required(Long id) {
        if (id == null) throw new ServiceException("流程配置 ID 不能为空");
        DistContractFlowConfig entity = configMapper.selectById(id);
        if (entity == null) throw new ServiceException("电子签流程配置不存在");
        return entity;
    }

    private DistContractFlowConfigVO toVo(DistContractFlowConfig config) {
        DistContractFlowConfigVO vo = new DistContractFlowConfigVO();
        vo.setConfig(config);
        vo.setParticipants(resolver.participants(config.getId()));
        vo.setFieldMappings(resolver.fieldMappings(config.getId()));
        return vo;
    }

    private void copy(DistContractFlowConfigSaveDTO dto, DistContractFlowConfig entity) {
        entity.setConfigCode(dto.getConfigCode().trim());
        entity.setContractType(dto.getContractType().trim());
        entity.setProviderCode(QIZONG_PROVIDER_CODE);
        entity.setTemplateId(dto.getTemplateId());
        entity.setTemplateCode(trimToNull(dto.getTemplateCode()));
        entity.setTemplateVersion(trimToNull(dto.getTemplateVersion()));
        entity.setScopeType(StringUtils.hasText(dto.getScopeType()) ? dto.getScopeType().trim().toUpperCase() : "GLOBAL");
        entity.setCompanyId(dto.getCompanyId());
        entity.setMatchCompanyType(trimToNull(dto.getMatchCompanyType()));
        entity.setMatchRoleType(trimToNull(dto.getMatchRoleType()));
        entity.setMatchBizType(trimToNull(dto.getMatchBizType()));
        entity.setPriority(dto.getPriority() == null ? 0 : dto.getPriority());
        entity.setFlowType(StringUtils.hasText(dto.getFlowType()) ? dto.getFlowType().trim() : dto.getContractType());
        entity.setUnordered(dto.getUnordered() == null || dto.getUnordered());
        entity.setDeadlineSeconds(dto.getDeadlineSeconds() == null ? 2592000L : dto.getDeadlineSeconds());
        entity.setRemindedOnSeconds(dto.getRemindedOnSeconds());
        entity.setCustomShowMap(trimToNull(dto.getCustomShowMap()));
        entity.setArchivePolicy(StringUtils.hasText(dto.getArchivePolicy()) ? dto.getArchivePolicy().trim().toUpperCase() : "ASYNC");
    }

    private int nextVersion(String configCode) {
        DistContractFlowConfig latest = configMapper.selectOne(new LambdaQueryWrapper<DistContractFlowConfig>()
            .eq(DistContractFlowConfig::getConfigCode, configCode)
            .orderByDesc(DistContractFlowConfig::getVersionNo).last("LIMIT 1"));
        return latest == null || latest.getVersionNo() == null ? 1 : latest.getVersionNo() + 1;
    }

    private void validateInput(DistContractFlowConfigSaveDTO dto, boolean publishing) {
        String providerCode = dto == null || !StringUtils.hasText(dto.getProviderCode())
            ? QIZONG_PROVIDER_CODE : dto.getProviderCode().trim();
        if (!QIZONG_PROVIDER_CODE.equals(providerCode)) {
            throw new ServiceException("流程配置供应商只能使用企宗电子签");
        }
        if (!ALLOWED_CONTRACT_TYPES.contains(dto.getContractType())) throw new ServiceException("合同类型不支持");
        String scope = StringUtils.hasText(dto.getScopeType()) ? dto.getScopeType().toUpperCase() : "GLOBAL";
        if (!Set.of("GLOBAL", "COMPANY").contains(scope)) throw new ServiceException("流程范围只能是全局或主体");
        if ("COMPANY".equals(scope) && dto.getCompanyId() == null) throw new ServiceException("主体级流程必须选择企业主体");
        if (publishing && (!StringUtils.hasText(dto.getTemplateCode()) || !StringUtils.hasText(dto.getTemplateVersion()))) {
            throw new ServiceException("发布前必须配置企宗模板 ID 和版本");
        }
        if (dto.getParticipants() == null || dto.getParticipants().isEmpty()) throw new ServiceException("至少配置一个参与方");
        Set<String> roles = dto.getParticipants().stream().map(DistContractFlowConfigSaveDTO.ParticipantSaveDTO::getParticipantRole).collect(Collectors.toSet());
        if (roles.size() != dto.getParticipants().size()) throw new ServiceException("参与方业务角色不能重复");
        Set<String> requiredRoles = switch (dto.getContractType()) {
            case "region_operation" -> "test_electronic_sign".equals(dto.getMatchBizType())
                ? Set.of("party_a_company", "party_b_company", "district_partner")
                : Set.of("party_a_company", "party_b_company");
            // 区县/市级/省级代理资格申请使用“甲方企业 + 原申请门店个人”模板，
            // 不要求待开通的代理分公司作为第二个企业签署方。
            case "province_operation", "city_operation", "district_operation" ->
                "region_promotion_application".equals(dto.getMatchBizType())
                    ? Set.of("party_a_company", "district_partner")
                    : Set.of("party_a_company", "applicant");
            case "marketing_manager" -> Set.of("party_a_company", "marketing_manager");
            case "car_purchase" -> Set.of("party_a_company", "buyer");
            default -> Set.of("party_a_company", "applicant");
        };
        if (publishing && !roles.containsAll(requiredRoles)) {
            throw new ServiceException("流程缺少必需参与方：" + requiredRoles);
        }
        for (DistContractFlowConfigSaveDTO.ParticipantSaveDTO item : dto.getParticipants()) {
            if ((item.getSignOrder() == null ? 1 : item.getSignOrder()) < 1) {
                throw new ServiceException("参与方签署顺序必须从1开始");
            }
            String type = item.getParticipantType();
            int approver = item.getApproverType() == null ? ("organization".equals(type) ? 3 : 1) : item.getApproverType();
            if (!Set.of("organization", "person").contains(type)) throw new ServiceException("参与方类型不支持");
            if (!Set.of(0, 1, 3).contains(approver)) throw new ServiceException("电子签参与方类型不支持");
            if ("person".equals(type) && approver != 1) throw new ServiceException("个人参与方必须使用 ApproverType=1");
            if ("organization".equals(type) && approver == 1) throw new ServiceException("企业参与方不能使用个人签署类型");
            if (Boolean.TRUE.equals(item.getRequired()) && Boolean.FALSE.equals(item.getEnabled())) {
                throw new ServiceException("必需参与方不能停用：" + item.getParticipantRole());
            }
            if (!Set.of("NONE", "SMS", "EMAIL").contains(
                StringUtils.hasText(item.getNotifyType()) ? item.getNotifyType().toUpperCase() : "NONE")) {
                throw new ServiceException("参与方通知方式不支持：" + item.getNotifyType());
            }
            if (publishing && !StringUtils.hasText(item.getRoleKey())) throw new ServiceException("发布前必须配置所有模板角色键");
        }
        if (publishing && dto.getParticipants().stream().noneMatch(item -> "organization".equals(item.getParticipantType()))) {
            throw new ServiceException("流程至少需要一个企业参与方");
        }
        if (dto.getFieldMappings() != null) {
            Set<String> components = dto.getFieldMappings().stream()
                .map(DistContractFlowConfigSaveDTO.FieldMappingSaveDTO::getComponentId)
                .map(this::trimToNull)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
            if (components.size() != dto.getFieldMappings().size()) throw new ServiceException("模板控件 ID 不能重复");
            for (DistContractFlowConfigSaveDTO.FieldMappingSaveDTO item : dto.getFieldMappings()) {
                String componentId = trimToNull(item.getComponentId());
                String sourceKey = trimToNull(item.getSourceKey());
                if (publishing && !Boolean.FALSE.equals(item.getEnabled())
                    && (componentId == null || sourceKey == null)) {
                    throw new ServiceException("发布前请补齐所有启用字段的模板控件 ID 和业务字段");
                }
                if (sourceKey != null && !ALLOWED_SOURCE_KEYS.contains(sourceKey)) {
                    throw new ServiceException("业务字段不在安全白名单中：" + sourceKey);
                }
                if (!Set.of("TEXT", "NUMBER", "BOOLEAN", "DATE").contains(item.getValueType())) throw new ServiceException("字段值类型不支持");
                if (!Set.of("TEXT", "MONEY_CENTS", "BOOLEAN", "DATE").contains(item.getTransformType())) throw new ServiceException("字段转换方式不支持");
            }
        }
    }

    private void replaceChildren(Long configId, DistContractFlowConfigSaveDTO dto) {
        participantMapper.delete(new LambdaQueryWrapper<DistContractFlowParticipant>().eq(DistContractFlowParticipant::getFlowConfigId, configId));
        fieldMappingMapper.delete(new LambdaQueryWrapper<DistContractFlowFieldMapping>().eq(DistContractFlowFieldMapping::getFlowConfigId, configId));
        LocalDateTime now = LocalDateTime.now();
        for (DistContractFlowConfigSaveDTO.ParticipantSaveDTO item : dto.getParticipants()) {
            DistContractFlowParticipant entity = new DistContractFlowParticipant();
            entity.setFlowConfigId(configId); entity.setParticipantRole(item.getParticipantRole().trim()); entity.setParticipantType(item.getParticipantType());
            entity.setApproverType(item.getApproverType() == null ? ("organization".equals(item.getParticipantType()) ? 3 : 1) : item.getApproverType());
            entity.setRoleKey(trimToNull(item.getRoleKey())); entity.setRecipientSource(item.getRecipientSource()); entity.setCustomApproverTag(item.getCustomApproverTag());
            entity.setSignOrder(item.getSignOrder() == null ? 1 : item.getSignOrder()); entity.setNotifyType(StringUtils.hasText(item.getNotifyType()) ? item.getNotifyType() : "NONE");
            entity.setRequired(item.getRequired() == null || item.getRequired()); entity.setEnabled(item.getEnabled() == null || item.getEnabled()); entity.setCreateTime(now); entity.setUpdateTime(now);
            participantMapper.insert(entity);
        }
        if (dto.getFieldMappings() != null) for (DistContractFlowConfigSaveDTO.FieldMappingSaveDTO item : dto.getFieldMappings()) {
            DistContractFlowFieldMapping entity = new DistContractFlowFieldMapping(); entity.setFlowConfigId(configId); entity.setComponentId(trimToNull(item.getComponentId())); entity.setSourceKey(trimToNull(item.getSourceKey())); entity.setValueType(item.getValueType()); entity.setTransformType(item.getTransformType()); entity.setRequired(Boolean.TRUE.equals(item.getRequired())); entity.setDefaultValue(item.getDefaultValue()); entity.setEnabled(item.getEnabled() == null || item.getEnabled()); entity.setCreateTime(now); entity.setUpdateTime(now); fieldMappingMapper.insert(entity);
        }
    }

    private DistContractFlowConfigSaveDTO fromEntity(DistContractFlowConfig entity) {
        DistContractFlowConfigSaveDTO dto = new DistContractFlowConfigSaveDTO();
        dto.setId(entity.getId()); dto.setConfigCode(entity.getConfigCode()); dto.setContractType(entity.getContractType()); dto.setProviderCode(entity.getProviderCode()); dto.setTemplateId(entity.getTemplateId()); dto.setTemplateCode(entity.getTemplateCode()); dto.setTemplateVersion(entity.getTemplateVersion()); dto.setScopeType(entity.getScopeType()); dto.setCompanyId(entity.getCompanyId()); dto.setMatchCompanyType(entity.getMatchCompanyType()); dto.setMatchRoleType(entity.getMatchRoleType()); dto.setMatchBizType(entity.getMatchBizType()); dto.setPriority(entity.getPriority()); dto.setFlowType(entity.getFlowType()); dto.setUnordered(entity.getUnordered()); dto.setDeadlineSeconds(entity.getDeadlineSeconds()); dto.setRemindedOnSeconds(entity.getRemindedOnSeconds()); dto.setCustomShowMap(entity.getCustomShowMap()); dto.setArchivePolicy(entity.getArchivePolicy());
        for (DistContractFlowParticipant item : resolver.participants(entity.getId())) dto.getParticipants().add(toParticipantDto(item));
        for (DistContractFlowFieldMapping item : resolver.fieldMappings(entity.getId())) dto.getFieldMappings().add(toFieldDto(item));
        return dto;
    }

    private DistContractFlowConfigSaveDTO.ParticipantSaveDTO toParticipantDto(DistContractFlowParticipant item) { DistContractFlowConfigSaveDTO.ParticipantSaveDTO dto = new DistContractFlowConfigSaveDTO.ParticipantSaveDTO(); dto.setParticipantRole(item.getParticipantRole()); dto.setParticipantType(item.getParticipantType()); dto.setApproverType(item.getApproverType()); dto.setRoleKey(item.getRoleKey()); dto.setRecipientSource(item.getRecipientSource()); dto.setCustomApproverTag(item.getCustomApproverTag()); dto.setSignOrder(item.getSignOrder()); dto.setNotifyType(item.getNotifyType()); dto.setRequired(item.getRequired()); dto.setEnabled(item.getEnabled()); return dto; }
    private DistContractFlowConfigSaveDTO.FieldMappingSaveDTO toFieldDto(DistContractFlowFieldMapping item) { DistContractFlowConfigSaveDTO.FieldMappingSaveDTO dto = new DistContractFlowConfigSaveDTO.FieldMappingSaveDTO(); dto.setComponentId(item.getComponentId()); dto.setSourceKey(item.getSourceKey()); dto.setValueType(item.getValueType()); dto.setTransformType(item.getTransformType()); dto.setRequired(item.getRequired()); dto.setDefaultValue(item.getDefaultValue()); dto.setEnabled(item.getEnabled()); return dto; }
    private Map<String, Object> option(Object value, String label) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("value", value);
        item.put("label", label);
        return item;
    }

    private String trimToNull(String value) { return StringUtils.hasText(value) ? value.trim() : null; }

    private <T> void addNullableEquals(LambdaUpdateWrapper<DistContractFlowConfig> wrapper,
                                       com.baomidou.mybatisplus.core.toolkit.support.SFunction<DistContractFlowConfig, T> column,
                                       T value) {
        if (value == null || (value instanceof String && !StringUtils.hasText((String) value))) {
            wrapper.isNull(column);
        } else {
            wrapper.eq(column, value);
        }
    }

    private String writeJson(Object value) { try { return objectMapper.writeValueAsString(value); } catch (JsonProcessingException e) { throw new ServiceException("保存校验报告失败"); } }
}
