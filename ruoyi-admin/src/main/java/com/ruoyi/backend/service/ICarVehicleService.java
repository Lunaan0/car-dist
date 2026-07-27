package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.backend.entity.dto.CarVehicleAdminSaveDTO;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import com.ruoyi.backend.entity.vo.CarVehicleAdminVo;

import java.util.List;

/**
 * 可售实车库存服务。
 *
 * <p>车辆库存以具体 VIN 为粒度管理。查询可售门店仅用于用户选择，真正下单必须在事务中加锁并更新车辆状态，
 * 不能依赖查询结果保证库存仍然可用。</p>
 */
public interface ICarVehicleService extends IService<CarVehicle> {

    List<CarAvailableStoreVo> listAvailableStores(Long modelId, Long variantId);

    IPage<CarVehicleAdminVo> listAdminPage(CarVehicleAdminQueryDTO queryDTO);

    CarVehicleAdminVo getAdminInfoById(Long id);

    void addCarVehicle(CarVehicle carVehicle);

    void addCarVehicle(CarVehicleAdminSaveDTO saveDTO);

    void editCarVehicle(CarVehicle carVehicle);

    void editCarVehicle(CarVehicleAdminSaveDTO saveDTO);

    void removeCarVehicles(Long[] ids);
}
