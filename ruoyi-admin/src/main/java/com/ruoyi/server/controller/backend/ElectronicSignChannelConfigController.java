package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.DistElectronicSignChannelConfigSaveDTO;
import com.ruoyi.server.entity.vo.ElectronicSignChannelConfigVO;
import com.ruoyi.server.service.ElectronicSignChannelConfigService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 历史电子签渠道版本的只读台账。
 *
 * <p>当前产品固定采用企宗企业自有应用集成和 App 跳企宗小程序，渠道不再由后台按合同路由。
 * 新合同配置请使用“分公司管理 → 电子合同模板”。</p>
 */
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
    @PostMapping public Result<Long> create(@Valid @RequestBody DistElectronicSignChannelConfigSaveDTO dto) { throw migrated(); }
    @Log(title = "电子签渠道配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:edit')")
    @PutMapping public Result<Void> update(@Valid @RequestBody DistElectronicSignChannelConfigSaveDTO dto) { throw migrated(); }
    @Log(title = "复制电子签渠道配置", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:copy')")
    @PostMapping("/{id}/copy") public Result<Long> copy(@PathVariable Long id) { throw migrated(); }
    @Log(title = "校验电子签渠道", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:validate')")
    @PostMapping("/{id}/validate") public Result<Map<String, Object>> validate(@PathVariable Long id) { throw migrated(); }
    @Log(title = "启动电子签渠道", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:enable')")
    @PostMapping("/{id}/enable") public Result<Void> enable(@PathVariable Long id) { throw migrated(); }
    @Log(title = "停止电子签渠道", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:stop')")
    @PostMapping("/{id}/stop") public Result<Void> stop(@PathVariable Long id) { throw migrated(); }
    @PreAuthorize("@ss.hasPermi('dist:electronicSignChannel:query')")
    @GetMapping("/resolution-preview") public Result<Map<String, Object>> preview(@RequestParam String contractType, Long companyId) { return Result.success(service.resolutionPreview(contractType, companyId)); }

    private ServiceException migrated() {
        return new ServiceException("电子签渠道配置已迁移为历史只读；当前合同固定使用企宗企业自有应用和 App 小程序签署");
    }
}
