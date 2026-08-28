package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 车型主数据 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface CarModelMapper extends BaseMapper<CarModel> {

    CarModelDetailVo getInfoById(@Param("id") Long id);

    IPage<CarModelVo> getList(Page<CarModelVo> page,
                              @Param("statusCode") Integer statusCode,
                              @Param("storeId") Long storeId);

    IPage<String> selectDistinctBrands(Page<String> page, @Param("keyword") String keyword);
}
