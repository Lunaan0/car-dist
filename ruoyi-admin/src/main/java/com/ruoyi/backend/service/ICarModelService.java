package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;

import java.util.List;

/**
 * <p>
 * 车型主数据 服务类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface ICarModelService extends IService<CarModel> {

    CarModelDetailVo getInfoById(Long id);

    List<CarModelVo> getList(Integer statusCode);


}
