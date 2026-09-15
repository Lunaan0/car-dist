package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.DistElectronicSignChannelConfigSaveDTO;
import com.ruoyi.backend.entity.vo.ElectronicSignChannelConfigVO;
import com.ruoyi.backend.service.ElectronicSignChannelConfigService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 腾讯电子签渠道的后台启停与版本台账；密钥仍只由部署环境管理。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-electronic-sign-channel")
public class ElectronicSignChannelConfigController {
    private final ElectronicSignChannelConfigService service;

    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:list')")
    @GetMapping("/page") public Result<IPage<ElectronicSignChannelConfigVO>> page(Integer pageNum, Integer pageSize, String providerCode, String contractType, Long companyId, String status) { return Result.success(service.page(pageNum, pageSize, providerCode, contractType, companyId, status)); }
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:query')")
    @GetMapping("/{id}") public Result<ElectronicSignChannelConfigVO> detail(@PathVariable Long id) { return Result.success(service.detail(id)); }
    @Log(title = "电子签渠道配置", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:add')")
    @PostMapping public Result<Long> create(@Valid @RequestBody DistElectronicSignChannelConfigSaveDTO dto) { return Result.success(service.createDraft(dto)); }
    @Log(title = "电子签渠道配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:edit')")
    @PutMapping public Result<Void> update(@Valid @RequestBody DistElectronicSignChannelConfigSaveDTO dto) { service.updateDraft(dto); return Result.success(); }
    @Log(title = "复制电子签渠道配置", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:copy')")
    @PostMapping("/{id}/copy") public Result<Long> copy(@PathVariable Long id) { return Result.success(service.copy(id)); }
    @Log(title = "校验电子签渠道", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:validate')")
    @PostMapping("/{id}/validate") public Result<Map<String, Object>> validate(@PathVariable Long id) { return Result.success(service.validate(id)); }
    @Log(title = "启动电子签渠道", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:enable')")
    @PostMapping("/{id}/enable") public Result<Void> enable(@PathVariable Long id) { service.enable(id); return Result.success(); }
    @Log(title = "停止电子签渠道", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:stop')")
    @PostMapping("/{id}/stop") public Result<Void> stop(@PathVariable Long id) { service.stop(id); return Result.success(); }
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:query')")
    @GetMapping("/resolution-preview") public Result<Map<String, Object>> preview(@RequestParam String contractType, Long companyId) { return Result.success(service.resolutionPreview(contractType, companyId)); }
}
