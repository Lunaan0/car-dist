package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.CarModel;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.system.domain.vo.CarModelVo;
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

    CarModelVo getInfoById(@Param("id") Long id);

    List<CarModelVo> getList(Integer statusCode);
}
