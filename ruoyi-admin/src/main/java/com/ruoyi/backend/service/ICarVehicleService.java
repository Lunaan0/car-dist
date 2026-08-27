package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.backend.entity.dto.CarVehicleAdminSaveDTO;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import com.ruoyi.backend.entity.vo.CarPurchaseOptionsVo;
import com.ruoyi.backend.entity.vo.CarVehicleAdminVo;

import java.util.List;

/**
 * 可售实车库存服务。
 *
 * <p>车辆库存以具体 VIN 为粒度管理，但 App 下单按全国同配置同颜色库存判断，不受车辆当前仓位限制。
 * 查询结果只用于展示，下单不占库存；合同和定金条件满足后的配车事务才锁定具体车辆。</p>
 */
public interface ICarVehicleService extends IService<CarVehicle> {

    List<CarAvailableStoreVo> listAvailableStores(Long modelId, Long variantId);

    CarPurchaseOptionsVo getPurchaseOptions(Long modelId, Long variantId);

    /** 查询指定门店可承接的配置、颜色和库存；免费车选车使用。 */
    CarPurchaseOptionsVo getPurchaseOptions(Long modelId, Long variantId, Long storeId);

    IPage<CarVehicleAdminVo> listAdminPage(CarVehicleAdminQueryDTO queryDTO);

    CarVehicleAdminVo getAdminInfoById(Long id);

    void addCarVehicle(CarVehicle carVehicle);

    void addCarVehicle(CarVehicleAdminSaveDTO saveDTO);

    void editCarVehicle(CarVehicle carVehicle);

    void editCarVehicle(CarVehicleAdminSaveDTO saveDTO);

    void removeCarVehicles(Long[] ids);
}
