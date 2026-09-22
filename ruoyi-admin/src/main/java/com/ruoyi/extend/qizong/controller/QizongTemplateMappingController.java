package com.ruoyi.extend.qizong.controller;

import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.extend.qizong.service.QizongTemplateMappingService;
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

/**
 * 旧企宗模板映射的只读兼容接口。
 *
 * <p>新合同必须通过分公司管理中的“公司 × 模板”关联保存，避免此旧入口绕过总部签约主体校验。
 * 已冻结的历史记录仍可查询，写操作会明确提示迁移入口。</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-qizong-mapping")
public class QizongTemplateMappingController {
    private final QizongTemplateMappingService mappingService;

    @PreAuthorize("@ss.hasPermi('dist:qizongMapping:list')")
    @GetMapping("/list")
    public Result<List<DistContractTemplate>> list(@RequestParam(required = false) String enabled) {
        return Result.success(mappingService.list(enabled));
    }

    @Log(title = "新增企宗电子签映射", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:qizongMapping:add')")
    @PostMapping
    public Result<Long> add(@Valid @RequestBody DistContractTemplateSaveDTO dto) {
        throw migrated();
    }

    @Log(title = "编辑企宗电子签映射", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:qizongMapping:edit')")
    @PutMapping
    public Result<Long> edit(@Valid @RequestBody DistContractTemplateSaveDTO dto) {
        throw migrated();
    }

    @Log(title = "启停企宗电子签映射", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:qizongMapping:toggle')")
    @PutMapping("/{id}/enabled")
    public Result<Void> setEnabled(@PathVariable Long id, @RequestParam boolean enabled) {
        throw migrated();
    }

    private ServiceException migrated() {
        return new ServiceException("企宗模板映射已迁移到“分公司管理 → 电子合同模板”，请在那里维护总部主体、模板参数和字段映射");
    }
}
