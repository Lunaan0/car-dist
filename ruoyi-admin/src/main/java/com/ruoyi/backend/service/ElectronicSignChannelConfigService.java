package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistElectronicSignChannelConfig;
import com.ruoyi.backend.entity.dto.DistElectronicSignChannelConfigSaveDTO;
import com.ruoyi.backend.entity.vo.ElectronicSignChannelConfigVO;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractFlowConfigMapper;
import com.ruoyi.backend.mapper.DistElectronicSignChannelConfigMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 后台渠道启停、版本和就绪校验。所有状态变更均由 Controller 操作日志审计。 */
@Service
@RequiredArgsConstructor
public class ElectronicSignChannelConfigService {
    private final DistElectronicSignChannelConfigMapper mapper;
    private final DistContractFlowConfigMapper flowConfigMapper;
    private final DistCompanyMapper companyMapper;
    private final ElectronicSignChannelRoutingService routingService;

    public IPage<ElectronicSignChannelConfigVO> page(Integer pageNum, Integer pageSize, String providerCode,
                                                     String contractType, Long companyId, String status) {
        Page<DistElectronicSignChannelConfig> page = mapper.selectPage(new Page<>(safePage(pageNum), safeSize(pageSize)),
            new LambdaQueryWrapper<DistElectronicSignChannelConfig>()
                .eq(StringUtils.isNotEmpty(providerCode), DistElectronicSignChannelConfig::getProviderCode, providerCode)
                .eq(StringUtils.isNotEmpty(contractType), DistElectronicSignChannelConfig::getContractType, contractType)
                .eq(companyId != null, DistElectronicSignChannelConfig::getCompanyId, companyId)
                .eq(StringUtils.isNotEmpty(status), DistElectronicSignChannelConfig::getStatus, status)
                .orderByDesc(DistElectronicSignChannelConfig::getUpdateTime)
                .orderByDesc(DistElectronicSignChannelConfig::getVersionNo));
        Page<ElectronicSignChannelConfigVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toVo).toList());
        return result;
    }

    public ElectronicSignChannelConfigVO detail(Long id) {
        return toVo(require(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createDraft(DistElectronicSignChannelConfigSaveDTO dto) {
        validateDraft(dto, null);
        if (mapper.selectCount(new LambdaQueryWrapper<DistElectronicSignChannelConfig>()
            .eq(DistElectronicSignChannelConfig::getConfigCode, dto.getConfigCode())) > 0) {
            throw new ServiceException("渠道配置编码已存在");
        }
        DistElectronicSignChannelConfig entity = new DistElectronicSignChannelConfig();
        copy(dto, entity);
        entity.setVersionNo(nextVersion(dto.getConfigCode()));
        entity.setStatus("DRAFT");
        entity.setValidationStatus("UNVALIDATED");
        entity.setCreateBy(SecurityUtils.getUsername());
        entity.setCreateTime(new Date());
        if (mapper.insert(entity) != 1) throw new ServiceException("新建电子签渠道配置失败");
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateDraft(DistElectronicSignChannelConfigSaveDTO dto) {
        DistElectronicSignChannelConfig entity = require(dto.getId());
        if (!"DRAFT".equals(entity.getStatus()) && !"VALIDATED".equals(entity.getStatus())) {
            throw new ServiceException("只有草稿或已校验渠道配置可以编辑，请复制后修改");
        }
        validateDraft(dto, entity.getId());
        copy(dto, entity);
        entity.setValidationStatus("UNVALIDATED");
        entity.setValidationReport(null);
        entity.setValidatedAt(null);
        entity.setUpdateBy(SecurityUtils.getUsername());
        entity.setUpdateTime(new Date());
        if (mapper.updateById(entity) != 1) throw new ServiceException("更新电子签渠道配置失败");
    }

    @Transactional(rollbackFor = Exception.class)
    public Long copy(Long id) {
        DistElectronicSignChannelConfig source = require(id);
        DistElectronicSignChannelConfig copy = new DistElectronicSignChannelConfig();
        org.springframework.beans.BeanUtils.copyProperties(source, copy, "id", "status", "versionNo", "validationStatus",
            "validationReport", "validatedAt", "enabledBy", "enabledAt", "stoppedBy", "stoppedAt", "createTime", "updateTime");
        copy.setConfigCode(source.getConfigCode() + "-v" + nextVersion(source.getConfigCode()));
        copy.setVersionNo(nextVersion(source.getConfigCode()));
        copy.setStatus("DRAFT");
        copy.setValidationStatus("UNVALIDATED");
        copy.setCreateBy(SecurityUtils.getUsername());
        copy.setCreateTime(new Date());
        if (mapper.insert(copy) != 1) throw new ServiceException("复制电子签渠道配置失败");
        return copy.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> validate(Long id) {
        DistElectronicSignChannelConfig entity = require(id);
        List<String> blockers = validateEntity(entity);
        entity.setValidationStatus(blockers.isEmpty() ? "PASSED" : "FAILED");
        entity.setValidationReport(String.join("；", blockers));
        entity.setValidatedAt(LocalDateTime.now());
        entity.setStatus(blockers.isEmpty() ? "VALIDATED" : "DRAFT");
        entity.setUpdateBy(SecurityUtils.getUsername());
        entity.setUpdateTime(new Date());
        mapper.updateById(entity);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", blockers.isEmpty()); result.put("blockers", blockers);
        result.put("message", blockers.isEmpty() ? "渠道、部署配置和流程版本校验通过" : "渠道校验未通过");
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void enable(Long id) {
        DistElectronicSignChannelConfig entity = require(id);
        Map<String, Object> report = validate(id);
        if (!Boolean.TRUE.equals(report.get("ok"))) throw new ServiceException("渠道校验未通过，不能启动");
        // 同一“渠道 + 合同类型 + 业务类型 + 主体范围”只保留一个启用版本。
        // 业务类型不同的渠道（例如区域代理申请与普通经营协议）必须并存，不能相互归档。
        mapper.update(null, new LambdaUpdateWrapper<DistElectronicSignChannelConfig>()
            .eq(DistElectronicSignChannelConfig::getProviderCode, entity.getProviderCode())
            .eq(DistElectronicSignChannelConfig::getContractType, entity.getContractType())
            .eq(DistElectronicSignChannelConfig::getMatchBizType, entity.getMatchBizType())
            .eq(DistElectronicSignChannelConfig::getScopeType, entity.getScopeType())
            .eq(entity.getCompanyId() != null, DistElectronicSignChannelConfig::getCompanyId, entity.getCompanyId())
            .ne(DistElectronicSignChannelConfig::getId, entity.getId())
            .eq(DistElectronicSignChannelConfig::getStatus, "ENABLED")
            .set(DistElectronicSignChannelConfig::getStatus, "ARCHIVED")
            .set(DistElectronicSignChannelConfig::getStoppedBy, SecurityUtils.getUsername())
            .set(DistElectronicSignChannelConfig::getStoppedAt, LocalDateTime.now()));
        entity.setStatus("ENABLED"); entity.setEnabledBy(SecurityUtils.getUsername()); entity.setEnabledAt(LocalDateTime.now());
        entity.setUpdateBy(SecurityUtils.getUsername()); entity.setUpdateTime(new Date());
        mapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void stop(Long id) {
        DistElectronicSignChannelConfig entity = require(id);
        if (!"ENABLED".equals(entity.getStatus())) throw new ServiceException("只有已启用渠道可以停止");
        entity.setStatus("STOPPED"); entity.setStoppedBy(SecurityUtils.getUsername()); entity.setStoppedAt(LocalDateTime.now());
        entity.setUpdateBy(SecurityUtils.getUsername()); entity.setUpdateTime(new Date());
        mapper.updateById(entity);
    }

    public Map<String, Object> resolutionPreview(String contractType, Long companyId) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<DistElectronicSignChannelConfig> candidates = mapper.selectList(new LambdaQueryWrapper<DistElectronicSignChannelConfig>()
            .eq(DistElectronicSignChannelConfig::getContractType, contractType).eq(DistElectronicSignChannelConfig::getStatus, "ENABLED"));
        DistElectronicSignChannelConfig match = candidates.stream().filter(item -> "GLOBAL".equals(item.getScopeType())
            || ("COMPANY".equals(item.getScopeType()) && java.util.Objects.equals(companyId, item.getCompanyId())))
            .sorted((left, right) -> Boolean.compare("COMPANY".equals(right.getScopeType()), "COMPANY".equals(left.getScopeType()))).findFirst().orElse(null);
        result.put("contractType", contractType); result.put("companyId", companyId);
        if (match == null) {
            result.put("mode", routingService.isSimulationPermitted() ? "SIMULATION" : "BLOCKED");
            result.put("reason", routingService.isSimulationPermitted() ? "未启用腾讯渠道，非生产测试环境将走模拟签署" : "未匹配到已启用腾讯渠道");
        } else {
            List<String> blockers = routingService.tencentReadinessBlockers();
            result.put("mode", blockers.isEmpty() ? "TENCENT_H5" : "BLOCKED");
            result.put("configId", match.getId()); result.put("configVersion", match.getVersionNo());
            result.put("reason", blockers.isEmpty() ? "将使用腾讯电子签" : String.join("；", blockers));
        }
        return result;
    }

    private List<String> validateEntity(DistElectronicSignChannelConfig entity) {
        List<String> blockers = new java.util.ArrayList<>();
        if (!ElectronicSignChannelRoutingService.TENCENT_ESS.equals(entity.getProviderCode())) blockers.add("当前版本仅允许配置腾讯电子签渠道");
        if ("COMPANY".equals(entity.getScopeType()) && entity.getCompanyId() == null) blockers.add("主体范围必须选择公司主体");
        if (!"GLOBAL".equals(entity.getScopeType()) && !"COMPANY".equals(entity.getScopeType())) blockers.add("适用范围必须为 GLOBAL 或 COMPANY");
        if (entity.getCompanyId() != null && companyMapper.selectById(entity.getCompanyId()) == null) blockers.add("适用公司主体不存在");
        DistContractFlowConfig flow = entity.getFlowConfigId() == null ? null : flowConfigMapper.selectById(entity.getFlowConfigId());
        if (flow == null) blockers.add("关联流程配置不存在");
        else {
            if (!"PUBLISHED".equals(flow.getStatus())) blockers.add("关联流程配置尚未发布");
            if (!ElectronicSignChannelRoutingService.TENCENT_ESS.equals(flow.getProviderCode())) blockers.add("关联流程配置不是腾讯电子签流程");
            if (!entity.getContractType().equals(flow.getContractType())) blockers.add("渠道与流程配置的合同类型不一致");
            if (!StringUtils.equals(entity.getMatchBizType(), flow.getMatchBizType())) blockers.add("渠道与流程配置的业务类型匹配条件不一致");
        }
        blockers.addAll(routingService.tencentReadinessBlockers());
        return blockers;
    }

    private void validateDraft(DistElectronicSignChannelConfigSaveDTO dto, Long selfId) {
        if (dto == null) throw new ServiceException("渠道配置不能为空");
        if (!"GLOBAL".equals(dto.getScopeType()) && !"COMPANY".equals(dto.getScopeType())) throw new ServiceException("适用范围必须为 GLOBAL 或 COMPANY");
        if ("COMPANY".equals(dto.getScopeType()) && dto.getCompanyId() == null) throw new ServiceException("主体范围必须选择公司主体");
        if (!ElectronicSignChannelRoutingService.TENCENT_ESS.equals(dto.getProviderCode())) throw new ServiceException("当前仅允许维护腾讯电子签渠道配置");
    }

    private void copy(DistElectronicSignChannelConfigSaveDTO source, DistElectronicSignChannelConfig target) {
        target.setConfigCode(source.getConfigCode().trim()); target.setProviderCode(source.getProviderCode());
        target.setContractType(source.getContractType()); target.setScopeType(source.getScopeType()); target.setCompanyId(source.getCompanyId()); target.setMatchBizType(StringUtils.trimToNull(source.getMatchBizType()));
        target.setPriority(source.getPriority() == null ? 0 : source.getPriority()); target.setFlowConfigId(source.getFlowConfigId());
        target.setRemark(source.getRemark());
        DistContractFlowConfig flow = flowConfigMapper.selectById(source.getFlowConfigId());
        target.setFlowConfigVersion(flow == null ? null : flow.getVersionNo());
    }

    private int nextVersion(String code) {
        Integer max = mapper.selectList(new LambdaQueryWrapper<DistElectronicSignChannelConfig>()
            .likeRight(DistElectronicSignChannelConfig::getConfigCode, rootCode(code))).stream()
            .map(DistElectronicSignChannelConfig::getVersionNo).filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(0);
        return max + 1;
    }

    private String rootCode(String code) { return code == null ? "" : code.replaceFirst("-v\\d+$", ""); }
    private int safePage(Integer value) { return value == null || value < 1 ? 1 : value; }
    private int safeSize(Integer value) { return value == null ? 20 : Math.max(1, Math.min(value, 100)); }
    private DistElectronicSignChannelConfig require(Long id) { DistElectronicSignChannelConfig item = id == null ? null : mapper.selectById(id); if (item == null) throw new ServiceException("电子签渠道配置不存在"); return item; }
    private ElectronicSignChannelConfigVO toVo(DistElectronicSignChannelConfig config) {
        ElectronicSignChannelConfigVO vo = new ElectronicSignChannelConfigVO(); vo.setConfig(config);
        DistCompany company = config.getCompanyId() == null ? null : companyMapper.selectById(config.getCompanyId()); vo.setCompanyName(company == null ? "全局" : company.getCompanyName());
        DistContractFlowConfig flow = config.getFlowConfigId() == null ? null : flowConfigMapper.selectById(config.getFlowConfigId());
        if (flow != null) { vo.setFlowConfigCode(flow.getConfigCode()); vo.setTemplateCode(flow.getTemplateCode()); vo.setTemplateVersion(flow.getTemplateVersion()); }
        vo.setVersions(mapper.selectList(new LambdaQueryWrapper<DistElectronicSignChannelConfig>().likeRight(DistElectronicSignChannelConfig::getConfigCode, rootCode(config.getConfigCode())).orderByDesc(DistElectronicSignChannelConfig::getVersionNo)));
        return vo;
    }
}
