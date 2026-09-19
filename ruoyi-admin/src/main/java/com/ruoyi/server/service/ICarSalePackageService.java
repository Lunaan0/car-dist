package com.ruoyi.server.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.domain.CarSalePackage;
import com.ruoyi.server.entity.dto.CarSalePackageSaveDTO;
import com.ruoyi.server.entity.dto.CarSalePackageAdminQueryDTO;
import com.ruoyi.server.entity.vo.CarSalePackageAdminVo;
import com.ruoyi.server.entity.vo.CarSalePackageVo;
import com.ruoyi.server.entity.vo.CarSalePackageVariantOptionVo;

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
