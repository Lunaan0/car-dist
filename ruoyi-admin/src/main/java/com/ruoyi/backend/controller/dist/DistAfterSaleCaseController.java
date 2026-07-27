package com.ruoyi.backend.controller.dist;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.AfterSaleCaseCreateDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseHandleDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.dto.AfterSaleMaintenanceCompleteDTO;
import com.ruoyi.backend.entity.dto.AfterSaleRescueCompleteDTO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.AfterSaleWorkbenchVO;
import com.ruoyi.backend.service.IAfterSaleCaseService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-after-sale/case")
public class DistAfterSaleCaseController {
    private final IAfterSaleCaseService afterSaleCaseService;
    @PreAuthorize("@ss.hasPermi('dist:after-sale:list')") @GetMapping("/list") public Result<IPage<AfterSaleCaseVO>> list(AfterSaleCaseQueryDTO dto) { return Result.success(afterSaleCaseService.listCases(dto)); }
    @PreAuthorize("@ss.hasPermi('dist:after-sale:query')") @GetMapping("/workbench") public Result<AfterSaleWorkbenchVO> workbench() { return Result.success(afterSaleCaseService.getWorkbench()); }
    @PreAuthorize("@ss.hasPermi('dist:after-sale:query')") @GetMapping("/{id}") public Result<AfterSaleCaseVO> get(@PathVariable Long id) { return Result.success(afterSaleCaseService.getCase(id)); }
    @Log(title = "售后案件", businessType = BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:after-sale:add')") @PostMapping public Result<Long> create(@Valid @RequestBody AfterSaleCaseCreateDTO dto) { return Result.success(afterSaleCaseService.createCase(dto)); }
    @Log(title = "售后案件处理", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('dist:after-sale:edit')") @PutMapping("/handle") public Result<Void> handle(@Valid @RequestBody AfterSaleCaseHandleDTO dto) { afterSaleCaseService.handleCase(dto); return Result.success(); }
    @Log(title = "维保完工回写", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('dist:after-sale:edit')") @PutMapping("/maintenance/complete") public Result<Void> completeMaintenance(@Valid @RequestBody AfterSaleMaintenanceCompleteDTO dto) { afterSaleCaseService.completeMaintenance(dto); return Result.success(); }
    @Log(title = "救援完工回写", businessType = BusinessType.UPDATE) @PreAuthorize("@ss.hasPermi('dist:after-sale:edit')") @PutMapping("/rescue/complete") public Result<Void> completeRescue(@Valid @RequestBody AfterSaleRescueCompleteDTO dto) { afterSaleCaseService.completeRescue(dto); return Result.success(); }
}
