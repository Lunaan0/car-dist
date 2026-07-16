package com.ruoyi.backend.controller.dist.catalog;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.dto.CarSalePackageAdminQueryDTO;
import com.ruoyi.backend.entity.dto.CarSalePackageSaveDTO;
import com.ruoyi.backend.entity.vo.CarSalePackageAdminVo;
import com.ruoyi.backend.entity.vo.CarSalePackageVariantOptionVo;
import com.ruoyi.backend.service.ICarSalePackageService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 全网服务管理下的车辆套餐独立管理入口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-car-sale-package")
public class DistCarSalePackageController {
    private final ICarSalePackageService carSalePackageService;

    @PreAuthorize("@ss.hasPermi('dist:car:list')")
    @GetMapping("/list")
    public Result<IPage<CarSalePackageAdminVo>> list(CarSalePackageAdminQueryDTO queryDTO) {
        return Result.success(carSalePackageService.listAdminPage(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/variant-options")
    public Result<List<CarSalePackageVariantOptionVo>> variantOptions() {
        return Result.success(carSalePackageService.listVariantOptions());
    }

    @PreAuthorize("@ss.hasPermi('dist:car:add')")
    @Log(title = "车辆套餐管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@RequestBody @Valid CarSalePackageSaveDTO saveDTO) {
        carSalePackageService.addCarSalePackage(toEntity(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车辆套餐管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@RequestBody @Valid CarSalePackageSaveDTO saveDTO) {
        carSalePackageService.editCarSalePackage(toEntity(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "车辆套餐管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        carSalePackageService.removeCarSalePackages(ids);
        return Result.success();
    }

    private CarSalePackage toEntity(CarSalePackageSaveDTO saveDTO) {
        CarSalePackage salePackage = new CarSalePackage();
        BeanUtils.copyProperties(saveDTO, salePackage);
        return salePackage;
    }
}
