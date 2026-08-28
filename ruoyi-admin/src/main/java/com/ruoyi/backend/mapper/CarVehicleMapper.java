package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.backend.entity.vo.CarVehicleAdminVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 实车库存表 Mapper 接口。
 */
public interface CarVehicleMapper extends BaseMapper<CarVehicle> {

    long countGlobalAvailableByVariantId(@Param("variantId") Long variantId);

    List<String> selectGlobalAvailableColors(@Param("variantId") Long variantId);

    long countGlobalAvailableByColor(@Param("variantId") Long variantId,
                                     @Param("vehicleColor") String vehicleColor);

    long countStoreAvailableByColor(@Param("variantId") Long variantId,
                                    @Param("storeId") Long storeId,
                                    @Param("vehicleColor") String vehicleColor);

    long countStoreAvailableByVariantId(@Param("variantId") Long variantId,
                                        @Param("storeId") Long storeId);

    List<String> selectStoreAvailableColors(@Param("variantId") Long variantId,
                                            @Param("storeId") Long storeId);

    CarVehicle selectFirstAvailableForUpdate(@Param("variantId") Long variantId,
                                              @Param("preferredStoreId") Long preferredStoreId,
                                              @Param("vehicleColor") String vehicleColor);

    IPage<CarVehicleAdminVo> selectAdminPage(Page<CarVehicleAdminVo> page,
                                             @Param("query") CarVehicleAdminQueryDTO query);

    CarVehicleAdminVo selectAdminInfoById(@Param("id") Long id);
}
