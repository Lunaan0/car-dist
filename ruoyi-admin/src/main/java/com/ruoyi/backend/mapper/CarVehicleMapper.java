package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 实车库存表 Mapper 接口。
 */
public interface CarVehicleMapper extends BaseMapper<CarVehicle> {

    List<CarAvailableStoreVo> selectAvailableStoresByVariantId(@Param("variantId") Long variantId);

    CarVehicle selectFirstAvailableForUpdate(@Param("variantId") Long variantId,
                                             @Param("storeId") Long storeId,
                                             @Param("vehicleColor") String vehicleColor);
}
