package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialReviewDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialSaveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.backend.entity.dto.OwnerLicenseSelectionReviewDTO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseMaterialVO;
import com.ruoyi.backend.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseStatisticsVO;
import com.ruoyi.backend.service.ICarOrderLicenseService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 后台购车订单牌证办理、台账与统计接口。 */
@RestController
@RequestMapping("/car-order-license")
@RequiredArgsConstructor
public class CarOrderLicenseController {

    private final ICarOrderLicenseService licenseService;

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:list')")
    @GetMapping("/list")
    public Result<IPage<CarOrderLicensePageVO>> list(CarOrderLicensePageDTO query) {
        return Result.success(licenseService.listPage(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:query')")
    @GetMapping("/{id}")
    public Result<CarOrderLicenseDetailVO> detail(@PathVariable Long id) {
        return Result.success(licenseService.getDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:add')")
    @Log(title = "牌证工单", businessType = BusinessType.INSERT)
    @PostMapping("/order/{orderId}")
    public Result<Long> createForOrder(@PathVariable Long orderId) {
        return Result.success(licenseService.createForOrder(orderId));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "上牌资料", businessType = BusinessType.INSERT)
    @PostMapping("/{id}/materials")
    public Result<Long> addMaterial(@PathVariable Long id, @Valid @RequestBody CarOrderLicenseMaterialSaveDTO dto) {
        return Result.success(licenseService.addMaterial(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:query')")
    @GetMapping("/{id}/materials")
    public Result<List<CarOrderLicenseMaterialVO>> listMaterials(@PathVariable Long id) {
        return Result.success(licenseService.listMaterials(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "上牌资料审核", businessType = BusinessType.UPDATE)
    @PutMapping("/material-review")
    public Result<Void> reviewMaterial(@Valid @RequestBody CarOrderLicenseMaterialReviewDTO dto) {
        licenseService.reviewMaterial(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "上牌节点", businessType = BusinessType.UPDATE)
    @PutMapping("/progress")
    public Result<Void> updateProgress(@Valid @RequestBody CarOrderLicenseProgressDTO dto) {
        licenseService.updateProgress(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "车牌选号", businessType = BusinessType.UPDATE)
    @PutMapping("/selection")
    public Result<Void> saveSelection(@Valid @RequestBody CarOrderLicenseSelectionDTO dto) {
        licenseService.saveSelection(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "车主选号结果审核", businessType = BusinessType.UPDATE)
    @PutMapping("/owner-selection-review")
    public Result<Void> reviewOwnerSelection(@Valid @RequestBody OwnerLicenseSelectionReviewDTO dto) {
        licenseService.reviewOwnerSelection(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "牌证归档", businessType = BusinessType.UPDATE)
    @PutMapping("/archive")
    public Result<Void> archive(@Valid @RequestBody CarOrderLicenseArchiveDTO dto) {
        licenseService.archive(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @Log(title = "牌证工单", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/complete")
    public Result<Void> complete(@PathVariable Long id) {
        licenseService.complete(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:stats')")
    @GetMapping("/statistics")
    public Result<CarOrderLicenseStatisticsVO> statistics() {
        return Result.success(licenseService.statistics());
    }
}
