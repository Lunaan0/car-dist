package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.dto.DistContractFlowConfigSaveDTO;
import com.ruoyi.server.entity.vo.DistContractFlowConfigVO;
import com.ruoyi.server.service.IDistContractFlowConfigService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 历史电子签流程配置的只读接口。
 *
 * <p>当前合同由企宗模板直接发起，流程、签署顺序和控件不在本系统重复维护。保留读取能力仅为
 * 历史合同快照审计，写入入口统一迁移到“分公司管理 → 电子合同模板”。</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-contract-flow-config")
public class DistContractFlowConfigController {
    private final IDistContractFlowConfigService service;

    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:list')")
    @GetMapping("/page")
    public Result<IPage<DistContractFlowConfigVO>> page(Integer pageNum, Integer pageSize,
                                                        String contractType, String scopeType,
                                                        String status, Long companyId) {
        return Result.success(service.page(pageNum, pageSize, contractType, scopeType, status, companyId));
    }

    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:query')")
    @GetMapping("/{id}")
    public Result<DistContractFlowConfigVO> get(@PathVariable Long id) {
        return Result.success(service.get(id));
    }

    @Log(title = "电子签流程配置", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:add')")
    @PostMapping
    public Result<Long> add(@Valid @RequestBody DistContractFlowConfigSaveDTO dto) {
        throw migrated();
    }

    @Log(title = "电子签流程配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:edit')")
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistContractFlowConfigSaveDTO dto) {
        throw migrated();
    }

    @Log(title = "复制电子签流程配置", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:copy')")
    @PostMapping("/{id}/copy")
    public Result<Long> copy(@PathVariable Long id) {
        throw migrated();
    }

    @Log(title = "校验电子签流程配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:validate')")
    @PostMapping("/{id}/validate")
    public Result<Map<String, Object>> validate(@PathVariable Long id) {
        throw migrated();
    }

    @Log(title = "发布电子签流程配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:publish')")
    @PostMapping("/{id}/publish")
    public Result<Void> publish(@PathVariable Long id) {
        throw migrated();
    }

    @Log(title = "停用电子签流程配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:disable')")
    @PostMapping("/{id}/disable")
    public Result<Void> disable(@PathVariable Long id) {
        throw migrated();
    }

    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:query')")
    @GetMapping("/template-options")
    public Result<List<DistContractTemplate>> templateOptions(@RequestParam(required = false) String providerCode) {
        return Result.success(service.templateOptions(providerCode));
    }

    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:query')")
    @GetMapping("/metadata")
    public Result<Map<String, Object>> metadata() {
        return Result.success(service.metadata());
    }

    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:query')")
    @GetMapping("/field-sources")
    public Result<List<String>> fieldSources() {
        return Result.success(service.fieldSources());
    }

    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:query')")
    @GetMapping("/resolution-preview")
    public Result<Map<String, Object>> resolutionPreview(@RequestParam String contractType,
                                                         Long companyId, String roleType, String bizType) {
        return Result.success(service.resolutionPreview(contractType, companyId, roleType, bizType));
    }

    private ServiceException migrated() {
        return new ServiceException("合同流程配置已迁移到“分公司管理 → 电子合同模板”，请在企宗维护签署流程后在该页面关联模板和字段映射");
    }
}
