package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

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

    List<CarModelVo> getList(@Param("statusCode") Integer statusCode);
}
