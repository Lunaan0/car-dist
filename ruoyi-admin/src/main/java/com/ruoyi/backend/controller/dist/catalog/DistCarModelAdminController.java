package com.ruoyi.backend.controller.dist.catalog;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.dto.CarModelAdminQueryDTO;
import com.ruoyi.backend.entity.dto.CarModelAdminSaveDTO;
import com.ruoyi.backend.entity.dto.CarVariantAdminSaveDTO;
import com.ruoyi.backend.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.backend.entity.dto.CarVehicleAdminSaveDTO;
import com.ruoyi.backend.entity.dto.CarSalePackageSaveDTO;
import com.ruoyi.backend.entity.vo.CarModelAdminVo;
import com.ruoyi.backend.entity.vo.CarVariantAdminVo;
import com.ruoyi.backend.entity.vo.CarVehicleAdminVo;
import com.ruoyi.backend.entity.vo.CarSalePackageVo;
import com.ruoyi.backend.enums.BaseEnum;
import com.ruoyi.backend.enums.CarCategory;
import com.ruoyi.backend.enums.CarStatus;
import com.ruoyi.backend.enums.DriveType;
import com.ruoyi.backend.enums.EnergyType;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.ICarVehicleService;
import com.ruoyi.backend.service.ICarSalePackageService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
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
import java.util.stream.Collectors;

@RestController
@RequestMapping("/dist-admin/car-model")
@RequiredArgsConstructor
public class DistCarModelAdminController {

    private final ICarModelService carModelService;
    private final ICarVariantService carVariantService;
    private final ICarVehicleService carVehicleService;
    private final ICarSalePackageService carSalePackageService;

    @PreAuthorize("@ss.hasPermi('dist:car:list')")
    @GetMapping("/list")
    public Result<IPage<CarModelAdminVo>> list(CarModelAdminQueryDTO queryDTO) {
        return Result.success(carModelService.listAdminPage(queryDTO));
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
        carModelService.addCarModel(toCarModel(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型主数据", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@RequestBody @Valid CarModelAdminSaveDTO saveDTO) {
        carModelService.editCarModel(toCarModel(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "车型主数据", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        carModelService.removeCarModels(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/{modelId}/variants")
    public Result<List<CarVariantAdminVo>> listVariants(@PathVariable Long modelId) {
        List<CarVariantAdminVo> list = carVariantService.listByModelId(modelId).stream()
            .map(this::toVariantVo)
            .collect(Collectors.toList());
        return Result.success(list);
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型版本配置", businessType = BusinessType.INSERT)
    @PostMapping("/variant")
    public Result<Void> addVariant(@RequestBody @Valid CarVariantAdminSaveDTO saveDTO) {
        carVariantService.addCarVariant(toCarVariant(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型版本配置", businessType = BusinessType.UPDATE)
    @PutMapping("/variant")
    public Result<Void> editVariant(@RequestBody @Valid CarVariantAdminSaveDTO saveDTO) {
        carVariantService.editCarVariant(toCarVariant(saveDTO));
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
        carSalePackageService.addCarSalePackage(toCarSalePackage(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "车型销售套餐", businessType = BusinessType.UPDATE)
    @PutMapping("/package")
    public Result<Void> editPackage(@RequestBody @Valid CarSalePackageSaveDTO saveDTO) {
        carSalePackageService.editCarSalePackage(toCarSalePackage(saveDTO));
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
        carVehicleService.addCarVehicle(toCarVehicle(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @Log(title = "实车库存", businessType = BusinessType.UPDATE)
    @PutMapping("/vehicle")
    public Result<Void> editVehicle(@RequestBody @Valid CarVehicleAdminSaveDTO saveDTO) {
        carVehicleService.editCarVehicle(toCarVehicle(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car:remove')")
    @Log(title = "实车库存", businessType = BusinessType.DELETE)
    @DeleteMapping("/vehicle/{ids}")
    public Result<Void> removeVehicle(@PathVariable Long[] ids) {
        carVehicleService.removeCarVehicles(ids);
        return Result.success();
    }

    private CarVariantAdminVo toVariantVo(CarVariant carVariant) {
        CarVariantAdminVo vo = new CarVariantAdminVo();
        vo.setId(carVariant.getId());
        vo.setModelId(carVariant.getModelId());
        vo.setName(carVariant.getName());
        vo.setPriceCents(carVariant.getPriceCents());
        vo.setRangeKm(carVariant.getRangeKm());
        vo.setDriveType(carVariant.getDriveType() == null ? null : carVariant.getDriveType().getCode());
        vo.setEnergyType(carVariant.getEnergyType() == null ? null : carVariant.getEnergyType().getCode());
        vo.setSeats(carVariant.getSeats());
        vo.setFeatures(carVariant.getFeatures());
        vo.setIsDefault(carVariant.getIsDefault());
        vo.setWarrantyYears(carVariant.getWarrantyYears());
        vo.setWarrantyScope(carVariant.getWarrantyScope());
        vo.setRemark(carVariant.getRemark());
        return vo;
    }

    private CarModel toCarModel(CarModelAdminSaveDTO saveDTO) {
        CarModel carModel = new CarModel();
        BeanUtils.copyProperties(saveDTO, carModel);
        carModel.setCategory(resolveCarCategory(saveDTO.getCategory()));
        carModel.setStatus(resolveCarStatus(saveDTO.getStatus()));
        return carModel;
    }

    private CarVariant toCarVariant(CarVariantAdminSaveDTO saveDTO) {
        CarVariant carVariant = new CarVariant();
        BeanUtils.copyProperties(saveDTO, carVariant);
        carVariant.setDriveType(resolveEnum(DriveType.class, saveDTO.getDriveType(), "驱动形式不合法"));
        carVariant.setEnergyType(resolveEnum(EnergyType.class, saveDTO.getEnergyType(), "能源类型不合法"));
        return carVariant;
    }

    private CarVehicle toCarVehicle(CarVehicleAdminSaveDTO saveDTO) {
        CarVehicle carVehicle = new CarVehicle();
        BeanUtils.copyProperties(saveDTO, carVehicle);
        return carVehicle;
    }

    private CarSalePackage toCarSalePackage(CarSalePackageSaveDTO saveDTO) {
        CarSalePackage salePackage = new CarSalePackage();
        BeanUtils.copyProperties(saveDTO, salePackage);
        return salePackage;
    }

    private CarCategory resolveCarCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        CarCategory value = CarCategory.getByName(category);
        if (value == null) {
            throw new ServiceException("车型类别不合法");
        }
        return value;
    }

    private CarStatus resolveCarStatus(Integer status) {
        if (status == null) {
            return null;
        }
        CarStatus value = EnumUtils.getByCode(CarStatus.class,status);
        if (value == null) {
            throw new ServiceException("车源状态不合法");
        }
        return value;
    }

    private <E extends Enum<E> & BaseEnum<Integer>> E resolveEnum(Class<E> enumClass, Integer code, String errorMessage) {
        if (code == null) {
            return null;
        }
        E value = EnumUtils.getByCode(enumClass, code);
        if (value == null) {
            throw new ServiceException(errorMessage);
        }
        return value;
    }
}
