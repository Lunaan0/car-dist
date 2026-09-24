package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.server.entity.domain.DistCompanyTemplateValidation;
import com.ruoyi.server.entity.domain.DistContractTemplateDateRule;
import com.ruoyi.server.entity.domain.DistContractTemplateFieldMapping;
import com.ruoyi.server.entity.dto.DistContractTemplateDateRuleSaveDTO;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistCompanyTemplateValidationMapper;
import com.ruoyi.server.mapper.DistContractTemplateDateRuleMapper;
import com.ruoyi.server.mapper.DistContractTemplateFieldMappingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 复用固定值的“按模板类型维护、映射引用、变更后重校验”配置流程。 */
@Service
@RequiredArgsConstructor
public class ContractTemplateDateRuleService {
    private final DistContractTemplateDateRuleMapper ruleMapper;
    private final DistContractTemplateFieldMappingMapper mappingMapper;
    private final DistCompanyTemplateValidationMapper validationMapper;

    public List<DistContractTemplateDateRule> list(String templateKey) {
        if (templateKey != null && !ContractType.isValid(templateKey)) throw new ServiceException("合同模板类型不支持");
        return ruleMapper.selectList(new LambdaQueryWrapper<DistContractTemplateDateRule>()
            .eq(templateKey != null, DistContractTemplateDateRule::getTemplateKey, templateKey)
            .orderByAsc(DistContractTemplateDateRule::getTemplateKey)
            .orderByAsc(DistContractTemplateDateRule::getDescription));
    }

    public DistContractTemplateDateRule require(Long id, String templateKey) {
        DistContractTemplateDateRule rule = id == null ? null : ruleMapper.selectById(id);
        if (rule == null || !Objects.equals(rule.getTemplateKey(), templateKey)) {
            throw new ServiceException("所选日期规则不存在或不属于当前合同模板类型");
        }
        return rule;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(DistContractTemplateDateRuleSaveDTO dto) {
        if (!ContractType.isValid(dto.getTemplateKey())) throw new ServiceException("合同模板类型不支持");
        Integer yearOffset = dto.getYearOffset();
        Integer monthOffset = dto.getMonthOffset();
        Integer dayOffset = dto.getDayOffset();
        if (yearOffset == null || monthOffset == null || dayOffset == null) {
            throw new ServiceException("日期规则的年、月、日偏移不能为空");
        }
        String description = dto.getDescription().trim();
        long duplicates = ruleMapper.selectCount(new LambdaQueryWrapper<DistContractTemplateDateRule>()
            .eq(DistContractTemplateDateRule::getTemplateKey, dto.getTemplateKey())
            .eq(DistContractTemplateDateRule::getDescription, description)
            .ne(dto.getId() != null, DistContractTemplateDateRule::getId, dto.getId()));
        if (duplicates > 0) throw new ServiceException("同一合同模板类型下日期规则名称不能重复");
        DistContractTemplateDateRule rule = dto.getId() == null ? new DistContractTemplateDateRule() : ruleMapper.selectById(dto.getId());
        if (rule == null) throw new ServiceException("日期规则不存在");
        if (rule.getId() != null && !Objects.equals(rule.getTemplateKey(), dto.getTemplateKey()) && referenced(rule.getId())) {
            throw new ServiceException("已被字段映射使用的日期规则不能更换合同模板类型");
        }
        rule.setTemplateKey(dto.getTemplateKey());
        rule.setDescription(description);
        rule.setYearOffset(yearOffset);
        rule.setMonthOffset(monthOffset);
        rule.setDayOffset(dayOffset);
        rule.setRemark(dto.getRemark());
        rule.setUpdateBy(SecurityUtils.getUsername());
        if (rule.getId() == null) {
            rule.setCreateBy(SecurityUtils.getUsername());
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
            refreshMappings(rule);
        }
        return rule.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void remove(Long id) {
        if (referenced(id)) throw new ServiceException("日期规则已被字段映射引用，请先修改映射");
        if (id == null || ruleMapper.deleteById(id) == 0) throw new ServiceException("日期规则不存在");
    }

    private boolean referenced(Long id) {
        return id != null && mappingMapper.selectCount(new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
            .eq(DistContractTemplateFieldMapping::getDateRuleId, id)) > 0;
    }

    private void refreshMappings(DistContractTemplateDateRule rule) {
        List<DistContractTemplateFieldMapping> mappings = mappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getDateRuleId, rule.getId()));
        Set<Long> templateIds = new HashSet<>();
        for (DistContractTemplateFieldMapping mapping : mappings) {
            mapping.setDateYearOffset(rule.getYearOffset());
            mapping.setDateMonthOffset(rule.getMonthOffset());
            mapping.setDateDayOffset(rule.getDayOffset());
            mapping.setUpdateBy(SecurityUtils.getUsername());
            mappingMapper.updateById(mapping);
            templateIds.add(mapping.getTemplateId());
        }
        if (!templateIds.isEmpty()) validationMapper.update(null,
            new LambdaUpdateWrapper<DistCompanyTemplateValidation>()
                .in(DistCompanyTemplateValidation::getTemplateId, templateIds)
                .set(DistCompanyTemplateValidation::getValidationStatus, "STALE")
                .set(DistCompanyTemplateValidation::getValidationMessage, "日期规则已变更，请重新联机校验")
                .set(DistCompanyTemplateValidation::getValidatedAt, null));
    }
}
