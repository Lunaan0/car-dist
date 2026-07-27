package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.dto.CarSalePackageSaveDTO;
import com.ruoyi.backend.entity.dto.CarSalePackageAdminQueryDTO;
import com.ruoyi.backend.entity.vo.CarSalePackageAdminVo;
import com.ruoyi.backend.entity.vo.CarSalePackageVo;
import com.ruoyi.backend.entity.vo.CarSalePackageVariantOptionVo;

import java.util.List;

/** 车型销售套餐服务。 */
public interface ICarSalePackageService extends IService<CarSalePackage> {
    List<CarSalePackageVo> listByVariantId(Long variantId, boolean onlyActive);
    IPage<CarSalePackageAdminVo> listAdminPage(CarSalePackageAdminQueryDTO queryDTO);
    List<CarSalePackageVariantOptionVo> listVariantOptions();
    CarSalePackage getAvailablePackage(Long packageId, Long variantId);
    void addCarSalePackage(CarSalePackage salePackage);
    void addCarSalePackage(CarSalePackageSaveDTO saveDTO);
    void editCarSalePackage(CarSalePackage salePackage);
    void editCarSalePackage(CarSalePackageSaveDTO saveDTO);
    void removeCarSalePackages(Long[] ids);
}
