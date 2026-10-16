package com.ruoyi.server.controller.backend;

import java.util.List;

import com.ruoyi.server.entity.dto.DistStoreContractProofUpdateDTO;
import com.ruoyi.server.entity.dto.DistStoreContractProofAppendDTO;
import com.ruoyi.server.entity.dto.DistStoreContractProofAuditDTO;
import com.ruoyi.server.entity.dto.DistStoreRegionUpdateDTO;
import com.ruoyi.server.entity.vo.DistStoreManageVo;
import com.ruoyi.server.entity.vo.DistStoreManageExportVO;
import com.ruoyi.server.entity.vo.DistStoreDetailVO;
import com.ruoyi.server.entity.vo.DistStoreOptionVO;
import jakarta.servlet.http.HttpServletResponse;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.StoreContractProofAuditService;
import com.ruoyi.server.service.StoreReferralDiagnosticService;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist-store")
@RequiredArgsConstructor
public class DistStoreController {

    private final IDistStoreService distStoreService;
    private final StoreContractProofAuditService storeContractProofAuditService;
    private final StoreReferralDiagnosticService storeReferralDiagnosticService;

    @PreAuthorize("@ss.hasPermi('dist:store:list')")
    @PostMapping("/list")
    public Result<IPage<DistStoreManageVo>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                 @RequestParam(defaultValue = "10") Integer pageSize,
                                                 @RequestParam(required = false) String storeName,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String contractStatus) {
        IPage<DistStoreManageVo> result = distStoreService.listPage(pageNum, pageSize, storeName, status, contractStatus);
        return Result.success(result);
    }

    @Log(title = "分销门店管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:store:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response,
                       @RequestParam(required = false) String storeName,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) String contractStatus) {
        List<DistStoreManageExportVO> list = distStoreService.listExportData(storeName, status, contractStatus);
        ExcelUtil<DistStoreManageExportVO> util = new ExcelUtil<>(DistStoreManageExportVO.class);
        util.exportExcel(response, list, "分销门店数据");
    }

    @PreAuthorize("@ss.hasPermi('dist:store:query')")
    @GetMapping("/{id}")
    public Result<DistStoreDetailVO> getInfo(@PathVariable Long id) {
        return Result.success(distStoreService.getManageInfo(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:store:query')")
    @GetMapping("/{id}/promotion-diagnostic")
    public Result<java.util.Map<String, Object>> promotionDiagnostic(@PathVariable Long id) {
        return Result.success(storeReferralDiagnosticService.diagnose(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:store:edit')")
    @Log(title = "分销门店管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody DistStoreContractProofUpdateDTO dto) {
        distStoreService.updateContractProof(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:edit')")
    @Log(title = "续传门店签约证明", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/contract-proof/append")
    public Result<Void> appendContractProof(@PathVariable Long id,
                                            @Validated @RequestBody DistStoreContractProofAppendDTO dto) {
        distStoreService.appendContractProof(id, dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:edit')")
    @Log(title = "门店行政区域", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/region")
    public Result<Void> updateRegion(@PathVariable Long id, @RequestBody DistStoreRegionUpdateDTO dto) {
        distStoreService.updateRegion(id, dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:audit')")
    @Log(title = "门店签约证明审核", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/audit")
    public Result<Void> audit(@PathVariable Long id,
                              @Validated @RequestBody DistStoreContractProofAuditDTO dto) {
        storeContractProofAuditService.audit(id, dto, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:remove')")
    @Log(title = "分销门店管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distStoreService.removeDistStore(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:query')")
    @GetMapping("/all")
    public Result<List<DistStoreOptionVO>> getAll() {
        return Result.success(distStoreService.listOptions());
    }
}
