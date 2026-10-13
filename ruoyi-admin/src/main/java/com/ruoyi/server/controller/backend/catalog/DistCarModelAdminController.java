package com.ruoyi.server.controller.backend.catalog;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.CarModelAdminQueryDTO;
import com.ruoyi.server.entity.dto.CarModelAdminSaveDTO;
import com.ruoyi.server.entity.dto.CarVariantAdminSaveDTO;
import com.ruoyi.server.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.server.entity.dto.CarVehicleAdminSaveDTO;
import com.ruoyi.server.entity.dto.CarSalePackageSaveDTO;
import com.ruoyi.server.entity.vo.CarModelAdminVo;
import com.ruoyi.server.entity.vo.CarVariantAdminVo;
import com.ruoyi.server.entity.vo.CarVehicleAdminVo;
import com.ruoyi.server.entity.vo.CarSalePackageVo;
import com.ruoyi.server.service.ICarModelService;
import com.ruoyi.server.service.ICarVariantService;
import com.ruoyi.server.service.ICarVehicleService;
import com.ruoyi.server.service.ICarSalePackageService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-admin/car-model")
@RequiredArgsConstructor
public class DistCarModelAdminController {

    private final ICarModelService carModelService;
    private final ICarVariantService carVariantService;
    private final ICarVehicleService carVehicleService;
    private final ICarSalePackageService carSalePackageService;

    @PreAuthorize("@ss.hasPermi('dist:car:list') or @ss.hasPermi('dist:vehicleMaintenance:list')")
    @GetMapping("/list")
    public Result<IPage<CarModelAdminVo>> list(CarModelAdminQueryDTO queryDTO) {
        return Result.success(carModelService.listAdminPage(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:list')")
    @GetMapping("/brands")
    public Result<IPage<String>> listBrands(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer pageNum,
                                            @RequestParam(required = false) Integer pageSize) {
        return Result.success(carModelService.listDistinctBrands(keyword, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/{id}")
    public Result<CarModelAdminVo> getInfo(@PathVariable Long id) {
        return Result.success(carModelService.getAdminInfoById(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:add')")
    @Log(title = "车型主数据", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@RequestBody @Valid CarModelAdminSaveDTO saveDTO) {
        carModelService.addCarModel(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型主数据", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@RequestBody @Valid CarModelAdminSaveDTO saveDTO) {
        carModelService.editCarModel(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "车型主数据", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        carModelService.removeCarModels(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:query') or @ss.hasPermi('dist:vehicleMaintenance:list')")
    @GetMapping("/{modelId}/variants")
    public Result<List<CarVariantAdminVo>> listVariants(@PathVariable Long modelId) {
        return Result.success(carVariantService.listAdminByModelId(modelId));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型版本配置", businessType = BusinessType.INSERT)
    @PostMapping("/variant")
    public Result<Void> addVariant(@RequestBody @Valid CarVariantAdminSaveDTO saveDTO) {
        carVariantService.addCarVariant(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型版本配置", businessType = BusinessType.UPDATE)
    @PutMapping("/variant")
    public Result<Void> editVariant(@RequestBody @Valid CarVariantAdminSaveDTO saveDTO) {
        carVariantService.editCarVariant(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "车型版本配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/variant/{ids}")
    public Result<Void> removeVariant(@PathVariable Long[] ids) {
        carVariantService.removeCarVariants(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/variant/{variantId}/package/list")
    public Result<List<CarSalePackageVo>> listPackages(@PathVariable Long variantId) {
        return Result.success(carSalePackageService.listByVariantId(variantId, false));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型销售套餐", businessType = BusinessType.INSERT)
    @PostMapping("/package")
    public Result<Void> addPackage(@RequestBody @Valid CarSalePackageSaveDTO saveDTO) {
        carSalePackageService.addCarSalePackage(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型销售套餐", businessType = BusinessType.UPDATE)
    @PutMapping("/package")
    public Result<Void> editPackage(@RequestBody @Valid CarSalePackageSaveDTO saveDTO) {
        carSalePackageService.editCarSalePackage(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "车型销售套餐", businessType = BusinessType.DELETE)
    @DeleteMapping("/package/{ids}")
    public Result<Void> removePackage(@PathVariable Long[] ids) {
        carSalePackageService.removeCarSalePackages(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:list')")
    @GetMapping("/vehicle/list")
    public Result<IPage<CarVehicleAdminVo>> listVehicles(CarVehicleAdminQueryDTO queryDTO) {
        return Result.success(carVehicleService.listAdminPage(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/vehicle/{id}")
    public Result<CarVehicleAdminVo> getVehicleInfo(@PathVariable Long id) {
        return Result.success(carVehicleService.getAdminInfoById(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:car:add')")
    @Log(title = "实车库存", businessType = BusinessType.INSERT)
    @PostMapping("/vehicle")
    public Result<Void> addVehicle(@RequestBody @Valid CarVehicleAdminSaveDTO saveDTO) {
        carVehicleService.addCarVehicle(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "实车库存", businessType = BusinessType.UPDATE)
    @PutMapping("/vehicle")
    public Result<Void> editVehicle(@RequestBody @Valid CarVehicleAdminSaveDTO saveDTO) {
        carVehicleService.editCarVehicle(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "实车库存", businessType = BusinessType.DELETE)
    @DeleteMapping("/vehicle/{ids}")
    public Result<Void> removeVehicle(@PathVariable Long[] ids) {
        carVehicleService.removeCarVehicles(ids);
        return Result.success();
    }

}
