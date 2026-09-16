package com.ruoyi.backend.controller.dist;

import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.backend.service.TencentEssTemplateMappingService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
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

/** 腾讯电子签模板映射后台接口，不提供流程、控件或渠道路由配置。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-tencent-ess-mapping")
public class TencentEssTemplateMappingController {
    private final TencentEssTemplateMappingService mappingService;

    @PreAuthorize("@ss.hasPermi('dist:tencentEssMapping:list')")
    @GetMapping("/list")
    public Result<List<DistContractTemplate>> list(@RequestParam(required = false) String enabled) {
        return Result.success(mappingService.list(enabled));
    }

    @Log(title = "新增腾讯电子签映射", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:tencentEssMapping:add')")
    @PostMapping
    public Result<Long> add(@Valid @RequestBody DistContractTemplateSaveDTO dto) {
        dto.setId(null);
        return Result.success(mappingService.save(dto));
    }

    @Log(title = "编辑腾讯电子签映射", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:tencentEssMapping:edit')")
    @PutMapping
    public Result<Long> edit(@Valid @RequestBody DistContractTemplateSaveDTO dto) {
        return Result.success(mappingService.save(dto));
    }

    @Log(title = "启停腾讯电子签映射", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:tencentEssMapping:toggle')")
    @PutMapping("/{id}/enabled")
    public Result<Void> setEnabled(@PathVariable Long id, @RequestParam boolean enabled) {
        mappingService.setEnabled(id, enabled);
        return Result.success();
    }
}
