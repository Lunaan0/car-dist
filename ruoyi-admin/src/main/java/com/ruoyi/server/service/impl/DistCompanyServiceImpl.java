package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistCompanyContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplateFixedValue;
import com.ruoyi.server.entity.domain.DistContractTemplateDateRule;
import com.ruoyi.server.entity.domain.DistContractTemplateFieldMapping;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistCompanyTemplateValidation;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistCompanySaveDTO;
import com.ruoyi.server.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.server.entity.dto.DistContractTemplateFieldMappingSaveDTO;
import com.ruoyi.server.entity.dto.DistContractTemplateFieldMappingSaveDTO.OptionMapping;
import com.ruoyi.server.entity.dto.DistContractTemplateFixedValueSaveDTO;
import com.ruoyi.server.entity.vo.DistCompanyManageVO;
import com.ruoyi.server.entity.vo.DistCompanyOptionVO;
import com.ruoyi.server.entity.vo.DistCompanyTemplateValidationVO;
import com.ruoyi.server.entity.vo.DistContractTemplateFieldSourceVO;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistCompanyContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractTemplateFieldMappingMapper;
import com.ruoyi.server.mapper.DistContractTemplateFixedValueMapper;
import com.ruoyi.server.mapper.DistCompanyTemplateValidationMapper;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.server.service.IDistCompanyService;
import com.ruoyi.server.service.ContractTemplateDateRuleService;
import com.ruoyi.server.service.RegionalAgentOrganizationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.qizong.service.impl.QizongElectronicSignProvider;
import com.ruoyi.extend.qizong.service.impl.QizongContractMappingFingerprint;
import lombok.RequiredArgsConstructor;
import com.ruoyi.common.utils.bean.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.HashSet;

/** 公司主体、电子签主体和合同模板的后台维护实现。 */
@Service
@RequiredArgsConstructor
public class DistCompanyServiceImpl extends ServiceImpl<DistCompanyMapper, DistCompany>
    implements IDistCompanyService {

    /** 合同模板映射运行时只允许企宗；本地模拟不是模板供应商配置。 */
    private static final String QIZONG_PROVIDER_CODE = "qizong";
    private static final List<String> ALLOWED_MAPPING_VALUE_TYPES = List.of("TEXT", "NUMBER", "BOOLEAN", "DATE");
    private static final List<String> ALLOWED_MAPPING_TRANSFORM_TYPES = List.of(
        "TEXT", "MONEY_CENTS", "BOOLEAN", "DATE");
    private static final List<String> COMPANY_TYPES = List.of("group", "province", "city", "district", "store");
    private static final Map<String, String> PARENT_TYPES = Map.of(
        "province", "group",
        "city", "province",
        "district", "city",
        "store", "district"
    );

    private final DistCompanyMapper companyMapper;
    private final DistCompanyContractTemplateMapper companyContractTemplateMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistContractTemplateFieldMappingMapper templateFieldMappingMapper;
    private final DistContractTemplateFixedValueMapper templateFixedValueMapper;
    private final ContractTemplateDateRuleService dateRuleService;
    private final DistCompanyTemplateValidationMapper templateValidationMapper;
    private final DistUserMapper userMapper;
    private final DistStoreMapper storeMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final ObjectMapper objectMapper;
    private final QizongElectronicSignProvider qizongProvider;
    private final RegionalAgentOrganizationService regionalAgentOrganizationService;

    @Override
    public IPage<DistCompanyManageVO> listPage(Integer pageNum, Integer pageSize,
                                               String keyword, String companyType, String status) {
        IPage<DistCompany> source = companyMapper.selectPage(
            new Page<>(normalizePage(pageNum), normalizeSize(pageSize)),
            new LambdaQueryWrapper<DistCompany>()
                .and(StringUtils.hasText(keyword), wrapper -> wrapper
                    .like(DistCompany::getCompanyName, keyword.trim())
                    .or().like(DistCompany::getUnifiedSocialCreditCode, keyword.trim())
                    .or().like(DistCompany::getQizongOrganizationOpenId, keyword.trim()))
                .eq(StringUtils.hasText(companyType), DistCompany::getCompanyType, companyType)
                .eq(StringUtils.hasText(status), DistCompany::getStatus, status)
                .orderByAsc(DistCompany::getCompanyType)
                .orderByAsc(DistCompany::getId));
        Map<Long, String> names = new HashMap<>();
        for (DistCompany company : source.getRecords()) {
            if (company.getParentId() != null && !names.containsKey(company.getParentId())) {
                DistCompany parent = companyMapper.selectById(company.getParentId());
                names.put(company.getParentId(), parent == null ? "" : parent.getCompanyName());
            }
        }
        Page<DistCompanyManageVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(item -> toManageVo(item, names)).toList());
        return result;
    }

    @Override
    public DistCompanyManageVO getManageInfo(Long id) {
        DistCompany company = getRequired(id);
        Map<Long, String> names = new HashMap<>();
        if (company.getParentId() != null) {
            DistCompany parent = companyMapper.selectById(company.getParentId());
            names.put(company.getParentId(), parent == null ? "" : parent.getCompanyName());
        }
        return toManageVo(company, names);
    }

    @Override
    public List<DistCompanyOptionVO> listOptions(String companyType) {
        return companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getStatus, "0")
                .eq(StringUtils.hasText(companyType), DistCompany::getCompanyType, companyType)
                .orderByAsc(DistCompany::getCompanyType)
                .orderByAsc(DistCompany::getCompanyName))
            .stream().map(this::toOptionVo).toList();
    }

    @Override
    public List<DistCompany> listBindingCandidates(String companyType) {
        return companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(StringUtils.hasText(companyType), DistCompany::getCompanyType, companyType)
            .orderByAsc(DistCompany::getStatus)
            .orderByAsc(DistCompany::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveCompany(DistCompanySaveDTO dto) {
        validateCompanyType(dto.getCompanyType());
        DistCompany entity = dto.getId() == null ? new DistCompany() : getRequired(dto.getId());
        validateParentAndStore(dto, entity);
        validateEnabledHeadquarters(dto, entity.getId());
        validateUniqueIdentity(dto, entity.getId());
        validateUniqueRegionalName(dto, entity.getId());
        String oldQizongFingerprint = qizongFingerprint(entity);
        String oldIdCard = entity.getLegalPersonIdCardNo();
        BeanUtils.copyProperties(dto, entity, "id", "legalPersonIdCardNo", "qizongStatus");
        // 这两个字段在数据库中都有唯一索引。前端表单未填写时通常传空字符串，
        // 必须在落库前转换为 NULL；否则空字符串会被数据库当成一个真实值，
        // 第二个未填写主体就会触发唯一键冲突。NULL 则允许多个主体同时缺省。
        entity.setUnifiedSocialCreditCode(normalizeNullableText(dto.getUnifiedSocialCreditCode()));
        entity.setQizongOrganizationOpenId(normalizeNullableText(dto.getQizongOrganizationOpenId()));
        if (StringUtils.hasText(dto.getLegalPersonIdCardNo())) {
            entity.setLegalPersonIdCardNo(dto.getLegalPersonIdCardNo().trim());
        } else {
            entity.setLegalPersonIdCardNo(oldIdCard);
        }
        entity.setCompanyType(dto.getCompanyType().trim());
        entity.setCompanyName(dto.getCompanyName().trim());
        entity.setStatus(normalizeStatus(dto.getStatus()));
        entity.setQizongStatus(resolveQizongStatus(entity, dto.getQizongStatus(),
            !Objects.equals(oldQizongFingerprint, qizongFingerprint(entity))));
        entity.setCreateBy(entity.getId() == null ? SecurityUtils.getUsername() : entity.getCreateBy());
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) {
            companyMapper.insert(entity);
        } else {
            companyMapper.updateById(entity);
        }
        if (entity.getId() != null && !Objects.equals(oldQizongFingerprint, qizongFingerprint(entity))) {
            templateValidationMapper.update(null, new LambdaUpdateWrapper<DistCompanyTemplateValidation>()
                .eq(DistCompanyTemplateValidation::getCompanyId, entity.getId())
                .set(DistCompanyTemplateValidation::getValidationStatus, "STALE")
                .set(DistCompanyTemplateValidation::getValidationMessage, "企宗主体配置已变更，请重新校验合同模板")
                .set(DistCompanyTemplateValidation::getValidatedAt, null)
                .set(DistCompanyTemplateValidation::getUpdateBy, SecurityUtils.getUsername()));
        }
        // 主体新增或上级关系变化后，立即按行政区域重算代理账号父链；缺少真实上级时继续挂集团主公司。
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeCompany(Long id) {
        DistCompany company = getRequired(id);
        if (companyMapper.selectCount(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getParentId, id)) > 0) {
            throw new ServiceException("该主体仍有下级主体，不能删除");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<DistUser>().eq(DistUser::getCompanyId, id)) > 0) {
            throw new ServiceException("该主体仍绑定分销账号，请先解除账号绑定");
        }
        if (contractMapper.selectCount(new LambdaQueryWrapper<com.ruoyi.server.entity.domain.DistContractSignRecord>()
            .eq(com.ruoyi.server.entity.domain.DistContractSignRecord::getCompanyId, id)) > 0) {
            throw new ServiceException("该主体已有合同签署记录，只能停用不能删除");
        }
        if (company.getStoreId() != null) {
            throw new ServiceException("门店主体是门店主数据的主体快照，只能停用不能删除");
        }
        companyMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void attachFile(Long id, String fileType, ObjectStorageUploadVo upload) {
        DistCompany company = getRequired(id);
        if (!"businessLicense".equals(fileType) && !"seal".equals(fileType)) {
            throw new ServiceException("不支持的主体文件类型");
        }
        if (upload == null || !StringUtils.hasText(upload.getObjectKey())) {
            throw new ServiceException("主体文件上传结果为空");
        }
        if ("businessLicense".equals(fileType)) {
            company.setBusinessLicenseObjectKey(upload.getObjectKey());
            company.setBusinessLicenseFileName(upload.getOriginalFilename());
        } else {
            company.setSealObjectKey(upload.getObjectKey());
            company.setSealFileName(upload.getOriginalFilename());
        }
        company.setUpdateBy(SecurityUtils.getUsername());
        companyMapper.updateById(company);
    }

    @Override
    public void verifyQizongConfiguration(Long id) {
        DistCompany company = getRequired(id);
        try {
            assertLocalQizongCompanyReady(company);
            // 主体校验只访问企业身份、经办人和印章接口，不再读取全量合同模板。
            qizongProvider.verifyCompanyIdentity(company);
            updateQizongStatus(company, "ready");
        } catch (RuntimeException exception) {
            updateQizongStatus(company, hasCompleteQizongIdentity(company)
                ? "pending_verification" : "unconfigured");
            throw exception;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistCompanyTemplateValidationVO verifyQizongTemplate(Long companyId, Long templateId) {
        DistCompany company = getRequired(companyId);
        DistContractTemplate template = templateMapper.selectById(templateId);
        if (template == null || !"qizong".equals(template.getProviderCode())) {
            throw new ServiceException("企宗电子签合同模板不存在");
        }
        if (!"1".equals(template.getEnabled())) {
            throw new ServiceException("已停用的合同模板不参与联机校验");
        }
        assertTemplateAssignedToCompany(companyId, templateId);
        DistCompanyTemplateValidation validation = findTemplateValidation(companyId, templateId);
        try {
            /*
             * 模板可被企宗读取并不表示本企业身份、经办人和印章已经校验通过。
             * 过去两项校验可独立执行，导致页面出现“模板已通过、主体未配置”，
             * App 仍被签约前主体校验拦截。模板校验现在先复用真实主体联机校验：
             * 只有企宗确认主体可用时，才允许保存 PASSED 模板结果并把主体置为 ready。
             */
            verifyQizongConfiguration(companyId);
            company = getRequired(companyId);
            String subjectFingerprint = QizongContractMappingFingerprint.subject(company);
            String templateFingerprint = QizongContractMappingFingerprint.template(template,
                loadTemplateMappings(templateId));
            template.setFieldMappings(loadTemplateMappings(templateId));
            qizongProvider.verifyCompanyTemplate(company, template);
            saveTemplateValidation(validation, companyId, templateId, "PASSED", "企宗模板联机校验通过",
                subjectFingerprint, templateFingerprint);
        } catch (RuntimeException exception) {
            // 主体校验异常也要体现在当前模板行，避免后台仍展示上一轮“已通过”的误导状态。
            company = getRequired(companyId);
            String subjectFingerprint = QizongContractMappingFingerprint.subject(company);
            String templateFingerprint = QizongContractMappingFingerprint.template(template,
                loadTemplateMappings(templateId));
            saveTemplateValidation(validation, companyId, templateId, "FAILED",
                truncateValidationMessage(exception.getMessage()), subjectFingerprint, templateFingerprint);
        }
        return toTemplateValidationVo(template, validation == null
            ? findTemplateValidation(companyId, templateId) : validation);
    }

    @Override
    public List<DistCompanyTemplateValidationVO> listQizongTemplateValidations(Long companyId) {
        getRequired(companyId);
        List<DistCompanyTemplateValidation> validations = templateValidationMapper.selectList(
            new LambdaQueryWrapper<DistCompanyTemplateValidation>()
                .eq(DistCompanyTemplateValidation::getCompanyId, companyId));
        Map<Long, DistCompanyTemplateValidation> byTemplate = new HashMap<>();
        for (DistCompanyTemplateValidation validation : validations) {
            byTemplate.put(validation.getTemplateId(), validation);
        }
        List<DistCompanyContractTemplate> bindings = companyContractTemplateMapper.selectList(
            new LambdaQueryWrapper<DistCompanyContractTemplate>()
                .eq(DistCompanyContractTemplate::getCompanyId, companyId)
                .eq(DistCompanyContractTemplate::getEnabled, "1"));
        if (bindings.isEmpty()) {
            return List.of();
        }
        return templateMapper.selectBatchIds(bindings.stream().map(DistCompanyContractTemplate::getTemplateId).toList())
            .stream()
            .filter(template -> QIZONG_PROVIDER_CODE.equals(template.getProviderCode()))
            .filter(template -> "1".equals(template.getEnabled()))
            .sorted(java.util.Comparator.comparing(DistContractTemplate::getTemplateKey))
            .map(template -> toTemplateValidationVo(template, byTemplate.get(template.getId())))
            .toList();
    }

    @Override
    public List<DistContractTemplate> listTemplates(String providerCode, String enabled) {
        String requestedProvider = StringUtils.hasText(providerCode) ? providerCode.trim() : QIZONG_PROVIDER_CODE;
        if (!QIZONG_PROVIDER_CODE.equals(requestedProvider)) {
            throw new ServiceException("合同模板供应商只能使用企宗电子签");
        }
        List<DistContractTemplate> templates = templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getProviderCode, QIZONG_PROVIDER_CODE)
            .eq(StringUtils.hasText(enabled), DistContractTemplate::getEnabled, enabled)
            .orderByAsc(DistContractTemplate::getTemplateKey));
        Map<Long, List<Long>> companyIdsByTemplate = loadTemplateCompanyIds(templates);
        templates.forEach(template -> {
            template.setFieldMappings(loadTemplateMappings(template.getId()));
            template.setSigningCompanyIds(companyIdsByTemplate.getOrDefault(template.getId(), List.of()));
        });
        return templates;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveTemplate(DistContractTemplateSaveDTO dto) {
        DistContractTemplate entity = dto.getId() == null ? new DistContractTemplate() : templateMapper.selectById(dto.getId());
        if (entity == null) {
            throw new ServiceException("合同模板不存在");
        }
        if (StringUtils.hasText(dto.getProviderCode())
            && !QIZONG_PROVIDER_CODE.equals(dto.getProviderCode().trim())) {
            throw new ServiceException("合同模板供应商只能使用企宗电子签");
        }
        if (entity.getId() != null && StringUtils.hasText(entity.getProviderCode())
            && !QIZONG_PROVIDER_CODE.equals(entity.getProviderCode().trim())) {
            throw new ServiceException("历史非企宗合同模板不能继续维护");
        }
        BeanUtils.copyProperties(dto, entity, "id", "fieldMappings", "signingCompanyIds");
        entity.setTemplateKey(dto.getTemplateKey().trim());
        entity.setTemplateName(dto.getTemplateName().trim());
        entity.setProviderCode(QIZONG_PROVIDER_CODE);
        entity.setEnabled(StringUtils.hasText(dto.getEnabled()) ? dto.getEnabled() : "1");
        if (!"0".equals(entity.getEnabled()) && !"1".equals(entity.getEnabled())) {
            throw new ServiceException("合同模板启用状态只能是 0 或 1");
        }
        if ("1".equals(entity.getEnabled())
            && (!StringUtils.hasText(entity.getTemplateCode())
                || !StringUtils.hasText(entity.getTemplateVersion())
                || !StringUtils.hasText(entity.getOrganizationRoleKey())
                || (!StringUtils.hasText(entity.getPersonRoleKey())
                    && !StringUtils.hasText(entity.getCounterpartyOrganizationRoleKey())))) {
            throw new ServiceException("启用企宗合同模板前必须维护模板 ID、版本和签署角色键");
        }
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) {
            entity.setCreateBy(SecurityUtils.getUsername());
            templateMapper.insert(entity);
        } else {
            templateMapper.updateById(entity);
        }
        replaceTemplateCompanyBindings(entity, dto.getSigningCompanyIds());
        saveTemplateFieldMappings(entity.getId(), dto.getFieldMappings());
        // 模板配置变更只使该模板的主体×模板校验失效，不影响主体级状态或其他合同类型。
        templateValidationMapper.update(null, new LambdaUpdateWrapper<DistCompanyTemplateValidation>()
            .eq(DistCompanyTemplateValidation::getTemplateId, entity.getId())
            .set(DistCompanyTemplateValidation::getValidationStatus, "STALE")
            .set(DistCompanyTemplateValidation::getValidationMessage, "模板配置已变更，请重新联机校验")
            .set(DistCompanyTemplateValidation::getValidatedAt, null)
            .set(DistCompanyTemplateValidation::getUpdateBy, SecurityUtils.getUsername()));
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeTemplate(Long id) {
        if (templateMapper.deleteById(id) == 0) {
            throw new ServiceException("合同模板不存在");
        }
        templateFieldMappingMapper.delete(new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
            .eq(DistContractTemplateFieldMapping::getTemplateId, id));
        templateValidationMapper.delete(new LambdaQueryWrapper<DistCompanyTemplateValidation>()
            .eq(DistCompanyTemplateValidation::getTemplateId, id));
        companyContractTemplateMapper.delete(new LambdaQueryWrapper<DistCompanyContractTemplate>()
            .eq(DistCompanyContractTemplate::getTemplateId, id));
    }

    @Override
    public List<DistContractTemplateFixedValue> listTemplateFixedValues(String templateKey) {
        String normalizedKey = StringUtils.hasText(templateKey) ? templateKey.trim() : null;
        if (normalizedKey != null) validateTemplateKey(normalizedKey);
        return templateFixedValueMapper.selectList(new LambdaQueryWrapper<DistContractTemplateFixedValue>()
            .eq(normalizedKey != null, DistContractTemplateFixedValue::getTemplateKey, normalizedKey)
            .orderByAsc(DistContractTemplateFixedValue::getTemplateKey)
            .orderByAsc(DistContractTemplateFixedValue::getDescription)
            .orderByAsc(DistContractTemplateFixedValue::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveTemplateFixedValue(DistContractTemplateFixedValueSaveDTO dto) {
        String templateKey = dto.getTemplateKey().trim();
        validateTemplateKey(templateKey);
        String description = dto.getDescription().trim();
        // 固定值原文不能随意 trim，合同业务可能依赖首尾空格；这里只用 trim 判断空值。
        String fixedValue = dto.getFixedValue();
        LambdaQueryWrapper<DistContractTemplateFixedValue> duplicate =
            new LambdaQueryWrapper<DistContractTemplateFixedValue>()
                .eq(DistContractTemplateFixedValue::getTemplateKey, templateKey)
                .and(wrapper -> wrapper
                    .eq(DistContractTemplateFixedValue::getDescription, description)
                    .or().eq(DistContractTemplateFixedValue::getFixedValue, fixedValue))
                .ne(dto.getId() != null, DistContractTemplateFixedValue::getId, dto.getId());
        if (templateFixedValueMapper.selectCount(duplicate) > 0) {
            throw new ServiceException("同一合同模板类型下，固定值说明和值都不能重复");
        }
        DistContractTemplateFixedValue entity = dto.getId() == null
            ? new DistContractTemplateFixedValue() : templateFixedValueMapper.selectById(dto.getId());
        if (entity == null) throw new ServiceException("固定值配置不存在");
        if (entity.getId() != null && !Objects.equals(entity.getTemplateKey(), templateKey)) {
            long references = templateFieldMappingMapper.selectCount(
                new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                    .eq(DistContractTemplateFieldMapping::getFixedValueId, entity.getId()));
            if (references > 0) {
                throw new ServiceException("已被模板字段映射使用的固定值不能更换合同模板类型");
            }
        }
        String oldValue = entity.getFixedValue();
        entity.setTemplateKey(templateKey);
        entity.setFixedValue(fixedValue);
        entity.setDescription(description);
        entity.setRemark(dto.getRemark());
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) {
            entity.setCreateBy(SecurityUtils.getUsername());
            templateFixedValueMapper.insert(entity);
        } else {
            templateFixedValueMapper.updateById(entity);
        }
        if (entity.getId() != null && !Objects.equals(oldValue, fixedValue)) {
            refreshFixedValueMappings(entity.getId(), fixedValue);
        }
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeTemplateFixedValue(Long id) {
        if (id == null) throw new ServiceException("固定值 ID 不能为空");
        long references = templateFieldMappingMapper.selectCount(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getFixedValueId, id));
        if (references > 0) {
            throw new ServiceException("该固定值已被模板字段映射引用，请先修改映射后再删除");
        }
        if (templateFixedValueMapper.deleteById(id) == 0) {
            throw new ServiceException("固定值配置不存在");
        }
    }

    private void validateTemplateKey(String templateKey) {
        if (!ContractType.isValid(templateKey)) {
            throw new ServiceException("合同模板类型不支持：" + templateKey);
        }
    }

    private void refreshFixedValueMappings(Long fixedValueId, String fixedValue) {
        List<DistContractTemplateFieldMapping> mappings = templateFieldMappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getFixedValueId, fixedValueId));
        Set<Long> templateIds = new HashSet<>();
        for (DistContractTemplateFieldMapping mapping : mappings) {
            mapping.setDefaultValue(fixedValue);
            mapping.setUpdateBy(SecurityUtils.getUsername());
            templateFieldMappingMapper.updateById(mapping);
            templateIds.add(mapping.getTemplateId());
        }
        if (!templateIds.isEmpty()) {
            templateValidationMapper.update(null, new LambdaUpdateWrapper<DistCompanyTemplateValidation>()
                .in(DistCompanyTemplateValidation::getTemplateId, templateIds)
                .set(DistCompanyTemplateValidation::getValidationStatus, "STALE")
                .set(DistCompanyTemplateValidation::getValidationMessage, "固定值配置已变更，请重新联机校验")
                .set(DistCompanyTemplateValidation::getValidatedAt, null)
                .set(DistCompanyTemplateValidation::getUpdateBy, SecurityUtils.getUsername()));
        }
    }

    @Override
    public DistCompany getRequired(Long id) {
        if (id == null) {
            throw new ServiceException("主体 ID 不能为空");
        }
        DistCompany company = companyMapper.selectById(id);
        if (company == null) {
            throw new ServiceException("分公司主体不存在");
        }
        return company;
    }

    @Override
    public DistCompany resolveByStoreId(Long storeId) {
        if (storeId == null) {
            return null;
        }
        return companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "store")
            .eq(DistCompany::getStoreId, storeId)
            .last("LIMIT 1"));
    }

    @Override
    public DistCompany resolveForUser(Long userId) {
        DistUser user = userMapper.selectById(userId);
        if (user == null) {
            return null;
        }
        if (user.getCompanyId() != null) {
            return companyMapper.selectById(user.getCompanyId());
        }
        return resolveByStoreId(user.getStoreId());
    }

    private void validateCompanyType(String companyType) {
        if (!StringUtils.hasText(companyType) || !COMPANY_TYPES.contains(companyType.trim())) {
            throw new ServiceException("主体层级必须是集团、省代、市代、区县或门店");
        }
    }

    private void validateParentAndStore(DistCompanySaveDTO dto, DistCompany entity) {
        String type = dto.getCompanyType().trim();
        if ("group".equals(type) && dto.getParentId() != null) {
            throw new ServiceException("集团主体不能绑定上级主体");
        }
        // 主体资料允许先落库再补组织关系；上级主体不是工商资料保存的前置条件。
        // 用户明确填写上级时仍执行层级、状态和环路校验，避免产生错误的组织树。
        if (!"group".equals(type) && dto.getParentId() != null) {
            DistCompany parent = getRequired(dto.getParentId());
            boolean storeUnderGroup = "store".equals(type) && "group".equals(parent.getCompanyType());
            if (!storeUnderGroup && !PARENT_TYPES.get(type).equals(parent.getCompanyType())) {
                throw new ServiceException("上级主体层级不匹配");
            }
            if (!"0".equals(parent.getStatus())) {
                throw new ServiceException("上级主体已停用，不能挂接新的下级主体");
            }
            assertNoCompanyCycle(entity.getId(), parent);
        }
        if ("store".equals(type)) {
            if (dto.getStoreId() == null) {
                throw new ServiceException("门店主体必须关联门店");
            }
            DistStore store = storeMapper.selectById(dto.getStoreId());
            if (store == null) {
                throw new ServiceException("关联门店不存在");
            }
            DistCompany duplicated = companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, dto.getStoreId())
                .ne(entity.getId() != null, DistCompany::getId, entity.getId())
                .last("LIMIT 1"));
            if (duplicated != null) {
                throw new ServiceException("该门店已经存在主体记录");
            }
        } else if (dto.getStoreId() != null) {
            throw new ServiceException("非门店主体不能关联门店");
        }
    }

    /** 集团类型且无上级的启用主体是本系统唯一总部，也是所有电子合同的企业甲方。 */
    private void validateEnabledHeadquarters(DistCompanySaveDTO dto, Long currentId) {
        if (!"group".equals(dto.getCompanyType().trim()) || !"0".equals(normalizeStatus(dto.getStatus()))) {
            return;
        }
        long existing = companyMapper.selectCount(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "group")
            .isNull(DistCompany::getParentId)
            .eq(DistCompany::getStatus, "0")
            .ne(currentId != null, DistCompany::getId, currentId));
        if (existing > 0) {
            throw new ServiceException("系统只能维护一个启用的集团类型总公司");
        }
    }

    private void assertNoCompanyCycle(Long companyId, DistCompany parent) {
        if (companyId == null) {
            return;
        }
        DistCompany current = parent;
        int maxDepth = 10;
        while (current != null && maxDepth-- > 0) {
            if (Objects.equals(companyId, current.getId())) {
                throw new ServiceException("上级主体不能选择当前主体或其下级主体");
            }
            current = current.getParentId() == null ? null : companyMapper.selectById(current.getParentId());
        }
        if (current != null) {
            throw new ServiceException("公司主体层级超过系统允许的最大深度");
        }
    }

    private void validateUniqueIdentity(DistCompanySaveDTO dto, Long currentId) {
        assertUniqueField("统一社会信用代码", DistCompany::getUnifiedSocialCreditCode,
            dto.getUnifiedSocialCreditCode(), currentId);
        assertUniqueField("企宗电子签企业身份 ID", DistCompany::getQizongOrganizationOpenId,
            dto.getQizongOrganizationOpenId(), currentId);
    }

    private void assertUniqueField(String fieldName,
                                   com.baomidou.mybatisplus.core.toolkit.support.SFunction<DistCompany, ?> column,
                                   String value, Long currentId) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        long count = companyMapper.selectCount(new LambdaQueryWrapper<DistCompany>()
            .eq(column, value.trim())
            .ne(currentId != null, DistCompany::getId, currentId));
        if (count > 0) {
            throw new ServiceException(fieldName + "已被其他公司主体使用");
        }
    }

    /**
     * 将可选的唯一标识字段统一为数据库语义：有效文本去除首尾空白，空白值保存为 NULL。
     * 不能把空白值保存为空字符串，因为 MySQL 唯一索引会限制空字符串只能出现一次。
     */
    private String normalizeNullableText(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String normalizeStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : "0";
        if (!"0".equals(normalized) && !"1".equals(normalized)) {
            throw new ServiceException("主体状态只能是正常或停用");
        }
        return normalized;
    }

    private String resolveQizongStatus(DistCompany company, String requested, boolean configurationChanged) {
        if ("suspended".equals(requested)) {
            return requested;
        }
        if (!hasCompleteQizongIdentity(company)) {
            return "unconfigured";
        }
        if (!configurationChanged && "ready".equals(company.getQizongStatus())) {
            return "ready";
        }
        return "pending_verification";
    }

    private boolean hasCompleteQizongIdentity(DistCompany company) {
        return StringUtils.hasText(company.getQizongOrganizationName())
            && StringUtils.hasText(company.getQizongOperatorOpenId())
            && StringUtils.hasText(company.getQizongSealId());
    }

    private void assertLocalQizongCompanyReady(DistCompany company) {
        if (!"0".equals(company.getStatus())) {
            throw new ServiceException("分公司主体已停用，不能进行企宗电子签联机校验");
        }
        if (!hasCompleteQizongIdentity(company)) {
            throw new ServiceException("企宗企业名称、经办人或印章配置不完整");
        }
    }

    private List<DistContractTemplateFieldMapping> loadTemplateMappings(Long templateId) {
        if (templateId == null) return List.of();
        return templateFieldMappingMapper.selectList(new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
            .eq(DistContractTemplateFieldMapping::getTemplateId, templateId)
            .orderByAsc(DistContractTemplateFieldMapping::getId));
    }

    private void saveTemplateFieldMappings(Long templateId,
                                           List<DistContractTemplateFieldMappingSaveDTO> mappings) {
        if (templateId == null || mappings == null) return;
        DistContractTemplate template = templateMapper.selectById(templateId);
        if (template == null) throw new ServiceException("合同模板不存在");
        Map<String, FieldSourceDefinition> availableSources = fieldSourceDefinitions(
            ContractType.getByValue(template.getTemplateKey()));
        templateFieldMappingMapper.delete(new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
            .eq(DistContractTemplateFieldMapping::getTemplateId, templateId));
        Map<String, Boolean> seenComponents = new HashMap<>();
        for (DistContractTemplateFieldMappingSaveDTO dto : mappings) {
            if (dto == null || !StringUtils.hasText(dto.getComponentId())) {
                throw new ServiceException("模板字段映射必须填写企宗控件 ID");
            }
            boolean dynamicValue = StringUtils.hasText(dto.getSourceKey());
            boolean fixedValue = dto.getFixedValueId() != null;
            boolean relativeDate = dto.getDateRuleId() != null;
            List<OptionMapping> optionMappings = dto.getOptionMappings() == null ? List.of() : dto.getOptionMappings();
            boolean optionValue = !optionMappings.isEmpty();
            if ((dynamicValue && !optionValue ? 1 : 0) + (fixedValue ? 1 : 0)
                + (relativeDate ? 1 : 0) + (optionValue ? 1 : 0) != 1) {
                throw new ServiceException("模板字段映射必须在业务字段、固定值、相对日期和单选选项中选择一种");
            }
            if (optionValue && !dynamicValue) {
                throw new ServiceException("单选选项模式必须先选择业务字段");
            }
            if (dynamicValue && !availableSources.containsKey(dto.getSourceKey().trim())) {
                throw new ServiceException("模板字段映射选择了当前合同类型不可用的业务字段：" + dto.getSourceKey().trim());
            }
            if (optionValue) {
                // SELECTOR 只接受枚举文本；金额必须先按分转元，布尔字段应使用独立勾选框。
                if (!"TEXT".equals(availableSources.get(dto.getSourceKey().trim()).transformType())) {
                    throw new ServiceException("单选选项仅支持文本业务字段；金额和布尔字段须使用业务字段模式");
                }
                if (!StringUtils.hasText(dto.getSourceKey())
                    || !"TEXT".equalsIgnoreCase(dto.getValueType() == null ? "TEXT" : dto.getValueType().trim())
                    || (StringUtils.hasText(dto.getTransformType())
                        && !"TEXT".equalsIgnoreCase(dto.getTransformType().trim()))) {
                    throw new ServiceException("单选选项模式须选择文本业务字段并使用文本转换");
                }
                Set<String> optionValues = new HashSet<>();
                for (OptionMapping option : optionMappings) {
                    if (option == null || !StringUtils.hasText(option.getSourceValue())
                        || !StringUtils.hasText(option.getOptionName())) {
                        throw new ServiceException("单选选项映射的业务值和企宗选项名称不能为空");
                    }
                    if (!optionValues.add(option.getSourceValue().trim())) {
                        throw new ServiceException("单选选项映射的业务值不能重复：" + option.getSourceValue().trim());
                    }
                }
            }
            String componentId = dto.getComponentId().trim();
            if (seenComponents.put(componentId, Boolean.TRUE) != null) {
                throw new ServiceException("模板字段映射控件不能重复：" + componentId);
            }
            String valueType = StringUtils.hasText(dto.getValueType())
                ? dto.getValueType().trim().toUpperCase(java.util.Locale.ROOT) : "TEXT";
            String transformType = StringUtils.hasText(dto.getTransformType())
                ? dto.getTransformType().trim().toUpperCase(java.util.Locale.ROOT) : "TEXT";
            if (!ALLOWED_MAPPING_VALUE_TYPES.contains(valueType)) {
                throw new ServiceException("模板字段值类型不支持：" + valueType);
            }
            if (!ALLOWED_MAPPING_TRANSFORM_TYPES.contains(transformType)) {
                throw new ServiceException("模板字段转换方式不支持：" + transformType);
            }
            if (dynamicValue && !optionValue
                && "BOOLEAN".equals(availableSources.get(dto.getSourceKey().trim()).transformType())
                && (!"BOOLEAN".equals(valueType) || !"BOOLEAN".equals(transformType))) {
                // CHECK_BOX 来源必须保持布尔语义，不能让旧页面将 true/false 当普通文本保存。
                throw new ServiceException("布尔业务字段须使用布尔值类型和布尔转换：" + dto.getSourceKey().trim());
            }
            String enabled = StringUtils.hasText(dto.getEnabled()) ? dto.getEnabled().trim() : "1";
            if (!"0".equals(enabled) && !"1".equals(enabled)) {
                throw new ServiceException("模板字段启用状态只能是 0 或 1");
            }
            DistContractTemplateFieldMapping entity = new DistContractTemplateFieldMapping();
            entity.setTemplateId(templateId);
            entity.setComponentId(componentId);
            entity.setFixedValueId(fixedValue ? dto.getFixedValueId() : null);
            entity.setSourceKey(dynamicValue ? dto.getSourceKey().trim() : null);
            if (optionValue) {
                try {
                    List<Map<String, String>> normalizedOptions = optionMappings.stream().map(option -> {
                        Map<String, String> item = new LinkedHashMap<>();
                        item.put("sourceValue", option.getSourceValue().trim());
                        item.put("optionName", option.getOptionName().trim());
                        return item;
                    }).toList();
                    entity.setOptionMappings(objectMapper.writeValueAsString(normalizedOptions));
                } catch (Exception exception) {
                    throw new ServiceException("单选选项映射格式无效");
                }
            } else {
                entity.setOptionMappings(null);
            }
            if (relativeDate) {
                DistContractTemplateDateRule rule = dateRuleService.require(dto.getDateRuleId(), template.getTemplateKey());
                String part = dto.getDatePart() == null ? "" : dto.getDatePart().trim().toUpperCase(java.util.Locale.ROOT);
                if (!List.of("YEAR", "MONTH", "DAY", "FULL_DATE").contains(part)) {
                    throw new ServiceException("相对日期须选择年、月、日或完整日期");
                }
                if (!"TEXT".equals(valueType) || (!"TEXT".equals(transformType) && !"DATE".equals(transformType))
                    || (!"FULL_DATE".equals(part) && !"TEXT".equals(transformType))) {
                    throw new ServiceException("分开的年月日文本控件须使用文本转换");
                }
                entity.setDateRuleId(rule.getId());
                entity.setDatePart(part);
                entity.setDateYearOffset(rule.getYearOffset());
                entity.setDateMonthOffset(rule.getMonthOffset());
                entity.setDateDayOffset(rule.getDayOffset());
            }
            entity.setValueType(valueType);
            entity.setTransformType(transformType);
            entity.setRequired(relativeDate || Boolean.TRUE.equals(dto.getRequired()));
            if (fixedValue) {
                DistContractTemplateFixedValue fixed = templateFixedValueMapper.selectById(dto.getFixedValueId());
                if (fixed == null) throw new ServiceException("所选固定值不存在");
                if (!template.getTemplateKey().equals(fixed.getTemplateKey())) {
                    throw new ServiceException("固定值不属于当前合同模板类型");
                }
                // 固定值按后台原文发送给企宗，不能擅自裁剪可能有业务含义的首尾空格。
                entity.setDefaultValue(fixed.getFixedValue());
            } else {
                entity.setDefaultValue(null);
            }
            entity.setEnabled(enabled);
            entity.setCreateBy(SecurityUtils.getUsername());
            entity.setUpdateBy(SecurityUtils.getUsername());
            templateFieldMappingMapper.insert(entity);
        }
    }

    @Override
    public List<DistContractTemplateFieldSourceVO> listTemplateFieldSources(Long templateId) {
        DistContractTemplate template = templateMapper.selectById(templateId);
        if (template == null) {
            throw new ServiceException("合同模板不存在");
        }
        ContractType contractType = ContractType.getByValue(template.getTemplateKey());
        Map<String, FieldSourceDefinition> definitions = fieldSourceDefinitions(contractType);
        Map<String, String> preview = loadLatestFieldPreview(contractType);
        if (!preview.containsKey("partyAName")) {
            DistCompany group = companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "group")
                .eq(DistCompany::getStatus, "0")
                .orderByAsc(DistCompany::getId)
                .last("LIMIT 1"), false);
            if (group != null && StringUtils.hasText(group.getCompanyName())) {
                preview.put("partyAName", group.getCompanyName());
            }
        }
        return definitions.entrySet().stream()
            .map(entry -> new DistContractTemplateFieldSourceVO(
                entry.getKey(), entry.getValue().label(), entry.getValue().transformType(),
                preview.get(entry.getKey()), StringUtils.hasText(preview.get(entry.getKey()))))
            .toList();
    }

    /** 同级同区域允许不同工商主体，但同名主体通常是重复提交；保留原主体供申请继续绑定。 */
    private void validateUniqueRegionalName(DistCompanySaveDTO dto, Long currentId) {
        String level = dto.getCompanyType().trim();
        if (!List.of("province", "city", "district").contains(level)) return;
        List<DistCompany> sameName = companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, level)
            .eq(DistCompany::getCompanyName, dto.getCompanyName().trim())
            .ne(currentId != null, DistCompany::getId, currentId));
        for (DistCompany existing : sameName) {
            if (!Objects.equals(normalizeNullableText(existing.getProvinceName()),
                    normalizeNullableText(dto.getProvinceName()))) continue;
            if (!"province".equals(level) && !Objects.equals(normalizeNullableText(existing.getCityName()),
                    normalizeNullableText(dto.getCityName()))) continue;
            if ("district".equals(level) && !Objects.equals(normalizeNullableText(existing.getDistrictName()),
                    normalizeNullableText(dto.getDistrictName()))) continue;
            throw new ServiceException("同一区域已存在同名分公司主体（ID " + existing.getId() + "），请直接使用或维护原主体");
        }
    }

    @Override
    public Map<String, Object> describeQizongRemoteTemplates(Long companyId, String templateId,
                                                               Integer offset, Integer limit) {
        return qizongProvider.describeRemoteTemplates(getRequired(companyId), templateId, offset, limit);
    }

    /** 读取模板已关联的签约主体，供后台模板表一次性展示。 */
    private Map<Long, List<Long>> loadTemplateCompanyIds(List<DistContractTemplate> templates) {
        if (templates == null || templates.isEmpty()) {
            return Map.of();
        }
        List<Long> templateIds = templates.stream().map(DistContractTemplate::getId).toList();
        Map<Long, List<Long>> result = new HashMap<>();
        for (DistCompanyContractTemplate binding : companyContractTemplateMapper.selectList(
            new LambdaQueryWrapper<DistCompanyContractTemplate>()
                .in(DistCompanyContractTemplate::getTemplateId, templateIds)
                .orderByAsc(DistCompanyContractTemplate::getCompanyId))) {
            result.computeIfAbsent(binding.getTemplateId(), ignored -> new java.util.ArrayList<>())
                .add(binding.getCompanyId());
        }
        return result;
    }

    private List<Long> loadTemplateCompanyIds(Long templateId) {
        if (templateId == null) {
            return List.of();
        }
        return companyContractTemplateMapper.selectList(new LambdaQueryWrapper<DistCompanyContractTemplate>()
                .eq(DistCompanyContractTemplate::getTemplateId, templateId)
                .orderByAsc(DistCompanyContractTemplate::getCompanyId))
            .stream().map(DistCompanyContractTemplate::getCompanyId).toList();
    }

    /** 模板联机校验只能针对已明确关联的签约主体，避免“校验通过但无法发起”的假状态。 */
    private void assertTemplateAssignedToCompany(Long companyId, Long templateId) {
        long count = companyContractTemplateMapper.selectCount(new LambdaQueryWrapper<DistCompanyContractTemplate>()
            .eq(DistCompanyContractTemplate::getCompanyId, companyId)
            .eq(DistCompanyContractTemplate::getTemplateId, templateId)
            .eq(DistCompanyContractTemplate::getEnabled, "1"));
        if (count != 1) {
            throw new ServiceException("请先在合同模板中将该模板关联到当前签约主体");
        }
    }

    /**
     * 保存主体关联，并把同一“主体 + 合同类型”的旧模板替换掉，保证运行时最多找到一个启用模板。
     * 已签合同已经冻结 templateId，不会受这里的配置替换影响。
     */
    private void replaceTemplateCompanyBindings(DistContractTemplate template, List<Long> requestedCompanyIds) {
        List<Long> companyIds = requestedCompanyIds == null
            ? loadTemplateCompanyIds(template.getId()) : requestedCompanyIds;
        companyIds = companyIds.stream().filter(Objects::nonNull).distinct().toList();
        if (companyIds.isEmpty()) {
            companyIds = List.of(resolveActiveHeadquartersId());
        }
        for (Long companyId : companyIds) {
            DistCompany company = getRequired(companyId);
            if (!"0".equals(company.getStatus())) {
                throw new ServiceException("签约主体已停用，不能关联合同模板：" + company.getCompanyName());
            }
            if (!"group".equals(company.getCompanyType()) || company.getParentId() != null) {
                throw new ServiceException("当前电子合同模板只能关联集团类型总公司：" + company.getCompanyName());
            }
        }

        // 模板自身不再选中的主体立即解除关联；合同历史快照不读取本表，因此不会被影响。
        companyContractTemplateMapper.delete(new LambdaQueryWrapper<DistCompanyContractTemplate>()
            .eq(DistCompanyContractTemplate::getTemplateId, template.getId()));
        for (Long companyId : companyIds) {
            DistCompanyContractTemplate binding = companyContractTemplateMapper.selectOne(
                new LambdaQueryWrapper<DistCompanyContractTemplate>()
                    .eq(DistCompanyContractTemplate::getCompanyId, companyId)
                    .eq(DistCompanyContractTemplate::getTemplateKey, template.getTemplateKey())
                    .last("LIMIT 1"), false);
            if (binding == null) {
                binding = new DistCompanyContractTemplate();
                binding.setCompanyId(companyId);
                binding.setTemplateKey(template.getTemplateKey());
                binding.setCreateBy(SecurityUtils.getUsername());
            }
            binding.setTemplateId(template.getId());
            binding.setEnabled(template.getEnabled());
            binding.setUpdateBy(SecurityUtils.getUsername());
            if (binding.getId() == null) {
                companyContractTemplateMapper.insert(binding);
            } else {
                companyContractTemplateMapper.updateById(binding);
            }
        }
    }

    private Long resolveActiveHeadquartersId() {
        List<DistCompany> headquarters = companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "group")
            .isNull(DistCompany::getParentId)
            .eq(DistCompany::getStatus, "0")
            .orderByAsc(DistCompany::getId));
        if (headquarters.size() != 1) {
            throw new ServiceException(headquarters.isEmpty()
                ? "请先维护一个启用的集团类型总公司，再关联合同模板"
                : "存在多个启用的集团类型总公司，请先完成主体资料核对");
        }
        return headquarters.get(0).getId();
    }

    private Map<String, String> loadLatestFieldPreview(ContractType contractType) {
        Map<String, String> result = new HashMap<>();
        if (contractType == null) return result;
        DistContractSignRecord record = contractMapper.selectOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractType, contractType)
            .orderByDesc(DistContractSignRecord::getId)
            .last("LIMIT 1"), false);
        if (record == null) return result;
        if (StringUtils.hasText(record.getContentSnapshot())) {
            try {
                JsonNode root = objectMapper.readTree(record.getContentSnapshot());
                root.fields().forEachRemaining(entry -> {
                    JsonNode value = entry.getValue();
                    if (value != null && !value.isNull() && !value.isContainerNode()) {
                        result.put(entry.getKey(), value.asText());
                    }
                });
            } catch (Exception ignored) {
                // 示例值只辅助后台配置，历史快照损坏不应阻止打开映射弹窗。
            }
        }
        putPreview(result, "contractNo", record.getContractNo());
        putPreview(result, "contractTitle", record.getContractTitle());
        putPreview(result, "partyAName", record.getPartyAName());
        putPreview(result, "partyBName", record.getPartyBName());
        putPreview(result, "signerName", record.getSignerName());
        putPreview(result, "signerPhone", record.getSignerPhone());
        // 身份证号属于敏感资料；映射配置只需要知道字段是否可用和脱敏示例，不应把原文带到后台页面。
        if (StringUtils.hasText(record.getSignerIdCardNo())) {
            result.put("signerIdCardNo", maskIdCard(record.getSignerIdCardNo()));
        }
        return result;
    }

    private void putPreview(Map<String, String> result, String key, Object value) {
        if (value != null && StringUtils.hasText(String.valueOf(value))) {
            result.put(key, String.valueOf(value));
        }
    }

    private Map<String, FieldSourceDefinition> fieldSourceDefinitions(ContractType contractType) {
        Map<String, FieldSourceDefinition> result = new LinkedHashMap<>();
        addSources(result,
            source("contractNo", "合同编号"), source("contractTitle", "合同标题"),
            source("partyAName", "甲方名称"), source("partyBName", "乙方名称"),
            source("signerName", "签署人姓名"), source("signerPhone", "签署人手机号"),
            source("signerIdCardNo", "签署人身份证号"));
        if (contractType == ContractType.CAR_PURCHASE) {
            addSources(result,
                source("orderId", "订单 ID"), source("orderNo", "订单编号"), source("storeId", "门店 ID"),
                source("buyerUserId", "购车人 ID"), source("buyerName", "购车人姓名"), source("purchaseMode", "购车方式"),
                source("fullPaymentSelected", "是否全款", "BOOLEAN"), source("loanSelected", "是否贷款", "BOOLEAN"),
                source("freeCarSelected", "是否赠车", "BOOLEAN"), source("totalAmountCents", "合同总金额", "MONEY_CENTS"),
                source("depositAmountCents", "购车定金（后台已确认，分转元）", "MONEY_CENTS"), source("vehiclePriceCents", "车辆价格", "MONEY_CENTS"),
                source("totalAmountUppercase", "落地总价大写"), source("vehiclePriceUppercase", "裸车价大写"),
                source("vehicleBrandModel", "车辆品牌型号"), source("vehicleBrand", "车辆品牌"),
                source("vehicleModelName", "车辆车型"), source("vehicleVariantName", "车辆配置版本"),
                source("vehicleColor", "车身颜色"), source("customerServiceFeeCents", "客户服务费", "MONEY_CENTS"),
                source("gpsFeeCents", "GPS费", "MONEY_CENTS"), source("otherFeeCents", "其他综合杂费（客户服务费+GPS费）", "MONEY_CENTS"),
                source("baseVehiclePriceCents", "基础车价", "MONEY_CENTS"), source("packageAdjustmentCents", "套餐调整金额", "MONEY_CENTS"),
                source("purchaseTaxCents", "购置税", "MONEY_CENTS"), source("insuranceCents", "保险费", "MONEY_CENTS"),
                source("licenseServiceFeeCents", "上牌服务费", "MONEY_CENTS"), source("downPaymentCents", "首付款", "MONEY_CENTS"),
                source("vehicleDownPaymentCents", "车辆首付款", "MONEY_CENTS"), source("upfrontPaymentCents", "前期付款", "MONEY_CENTS"),
                source("financedPrincipalCents", "融资本金", "MONEY_CENTS"), source("loanYears", "贷款年限"));
        } else if (contractType == ContractType.DISTRIBUTOR_AUTHORIZATION) {
            addSources(result,
                source("orderId", "订单 ID"), source("orderNo", "订单编号"),
                source("buyerUserId", "购车人 ID"), source("buyerName", "购车人姓名"),
                source("purchaseMode", "购车方式"), source("authorizationScope", "授权内容"),
                source("effectiveCondition", "权益生效条件"));
        } else if (contractType == ContractType.MARKETING_MANAGER) {
            addSources(result,
                source("applicantUserId", "申请人 ID"), source("applicantName", "申请人姓名"), source("promotionCode", "推广码"),
                source("companyId", "主体 ID"), source("companyName", "主体名称"), source("unifiedSocialCreditCode", "统一社会信用代码"),
                source("registeredAddress", "注册地址"), source("storeId", "门店 ID"), source("storeName", "门店名称"),
                source("storeLocation", "门店地址"), source("qualifiedOrderCount", "达标订单数"), source("targetOrderCount", "目标订单数"),
                source("termMonths", "协议期限（月）"), source("managerRewardCents", "经理奖励", "MONEY_CENTS"));
        } else if (contractType == ContractType.STORE_COOPERATION) {
            addSources(result, source("storeId", "门店 ID"), source("storeName", "门店名称"),
                source("location", "门店地址"), source("referrerUserId", "推荐人 ID"));
        } else if (contractType == ContractType.AREA_AUTHORIZATION) {
            addSources(result, source("qualificationId", "资格 ID"), source("agentUserId", "代理人 ID"),
                source("provinceName", "省份"), source("effectiveStoreCount", "有效门店数"),
                source("thresholdStoreCount", "达标门店数"), source("noAutomaticDowngrade", "不自动降级", "BOOLEAN"));
        } else if (ContractType.isRegionalOperation(contractType)) {
            addSources(result, source("applicationId", "区域申请 ID"), source("agentUserId", "代理人 ID"),
                source("companyId", "分公司主体 ID"), source("companyName", "分公司主体名称"),
                source("targetCompanyId", "目标分公司 ID"), source("targetCompanyName", "目标分公司名称"),
                source("targetLevel", "申请层级"), source("organizationLevel", "主体层级"),
                source("provinceName", "省份"), source("cityName", "城市"), source("districtName", "区县"));
        }
        return result;
    }

    private FieldSourceDefinition source(String key, String label) {
        return source(key, label, "TEXT");
    }

    private FieldSourceDefinition source(String key, String label, String transformType) {
        return new FieldSourceDefinition(key, label, transformType);
    }

    private void addSources(Map<String, FieldSourceDefinition> target, FieldSourceDefinition... sources) {
        for (FieldSourceDefinition source : sources) target.put(source.key(), source);
    }

    private record FieldSourceDefinition(String key, String label, String transformType) {
    }

    private DistCompanyTemplateValidation findTemplateValidation(Long companyId, Long templateId) {
        return templateValidationMapper.selectOne(new LambdaQueryWrapper<DistCompanyTemplateValidation>()
            .eq(DistCompanyTemplateValidation::getCompanyId, companyId)
            .eq(DistCompanyTemplateValidation::getTemplateId, templateId)
            .last("LIMIT 1"), false);
    }

    private void saveTemplateValidation(DistCompanyTemplateValidation entity, Long companyId, Long templateId,
                                        String status, String message, String subjectFingerprint,
                                        String templateFingerprint) {
        if (entity == null) {
            entity = new DistCompanyTemplateValidation();
            entity.setCompanyId(companyId);
            entity.setTemplateId(templateId);
            entity.setCreateBy(SecurityUtils.getUsername());
        }
        entity.setValidationStatus(status);
        entity.setValidationMessage(message);
        entity.setSubjectFingerprint(subjectFingerprint);
        entity.setTemplateFingerprint(templateFingerprint);
        entity.setValidatedAt(java.time.LocalDateTime.now());
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) templateValidationMapper.insert(entity);
        else templateValidationMapper.updateById(entity);
    }

    private DistCompanyTemplateValidationVO toTemplateValidationVo(DistContractTemplate template,
                                                                     DistCompanyTemplateValidation validation) {
        DistCompanyTemplateValidationVO vo = new DistCompanyTemplateValidationVO();
        vo.setCompanyId(validation == null ? null : validation.getCompanyId());
        vo.setTemplateId(template.getId());
        vo.setTemplateKey(template.getTemplateKey());
        vo.setTemplateName(template.getTemplateName());
        vo.setTemplateCode(template.getTemplateCode());
        vo.setTemplateVersion(template.getTemplateVersion());
        vo.setApplicableCompanyType(template.getApplicableCompanyType());
        vo.setEnabled(template.getEnabled());
        if (validation != null) {
            vo.setValidationStatus(validation.getValidationStatus());
            vo.setValidationMessage(validation.getValidationMessage());
            vo.setSubjectFingerprint(validation.getSubjectFingerprint());
            vo.setTemplateFingerprint(validation.getTemplateFingerprint());
            vo.setValidatedAt(validation.getValidatedAt());
        }
        return vo;
    }

    private String truncateValidationMessage(String message) {
        if (!StringUtils.hasText(message)) return "企宗电子签模板联机校验失败";
        String text = message.trim();
        return text.length() <= 500 ? text : text.substring(0, 500);
    }

    private void updateQizongStatus(DistCompany company, String status) {
        company.setQizongStatus(status);
        company.setUpdateBy(SecurityUtils.getUsername());
        companyMapper.updateById(company);
    }

    private String qizongFingerprint(DistCompany company) {
        return String.join("\u001f",
            Objects.toString(company.getQizongOrganizationOpenId(), ""),
            Objects.toString(company.getQizongOrganizationName(), ""),
            Objects.toString(company.getQizongOperatorOpenId(), ""),
            Objects.toString(company.getQizongSignerName(), ""),
            Objects.toString(company.getQizongSignerMobile(), ""),
            Objects.toString(company.getQizongSealId(), ""));
    }

    private DistCompanyManageVO toManageVo(DistCompany company, Map<Long, String> parentNames) {
        DistCompanyManageVO vo = new DistCompanyManageVO();
        BeanUtils.copyTo(company, vo);
        vo.setMaskedLegalPersonIdCardNo(maskIdCard(company.getLegalPersonIdCardNo()));
        vo.setParentName(parentNames.getOrDefault(company.getParentId(), ""));
        return vo;
    }

    private DistCompanyOptionVO toOptionVo(DistCompany company) {
        DistCompanyOptionVO vo = new DistCompanyOptionVO();
        BeanUtils.copyTo(company, vo);
        vo.setLabel(company.getCompanyName() + "（" + companyTypeLabel(company.getCompanyType()) + "）");
        return vo;
    }

    private String companyTypeLabel(String type) {
        return switch (type) {
            case "group" -> "集团";
            case "province" -> "省代";
            case "city" -> "市代";
            case "district" -> "区县";
            case "store" -> "门店";
            default -> type == null ? "" : type;
        };
    }

    private String maskIdCard(String value) {
        if (!StringUtils.hasText(value)) return "";
        String text = value.trim();
        if (text.length() <= 8) return "******";
        return text.substring(0, 4) + "********" + text.substring(text.length() - 4);
    }

    private long normalizePage(Integer value) { return value == null || value < 1 ? 1 : value; }
    private long normalizeSize(Integer value) { return value == null || value < 1 ? 10 : Math.min(value, 100); }
}
