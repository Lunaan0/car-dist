package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import com.ruoyi.backend.entity.vo.CarVehicleAdminVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 实车库存表 Mapper 接口。
 */
public interface CarVehicleMapper extends BaseMapper<CarVehicle> {

    List<CarAvailableStoreVo> selectAvailableStoresByVariantId(@Param("variantId") Long variantId);

    long countAvailableBySelection(@Param("variantId") Long variantId,
                                   @Param("storeId") Long storeId,
                                   @Param("vehicleColor") String vehicleColor);

    CarVehicle selectFirstAvailableForUpdate(@Param("variantId") Long variantId,
                                             @Param("storeId") Long storeId,
                                             @Param("vehicleColor") String vehicleColor);

    IPage<CarVehicleAdminVo> selectAdminPage(Page<CarVehicleAdminVo> page,
                                             @Param("query") CarVehicleAdminQueryDTO query);

    CarVehicleAdminVo selectAdminInfoById(@Param("id") Long id);
}
