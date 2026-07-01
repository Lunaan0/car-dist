package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.service.ICarModelService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 车型主数据 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Service
public class CarModelServiceImpl extends ServiceImpl<CarModelMapper, CarModel> implements ICarModelService {

    @Override
    public CarModelVo getInfoById(Long id) {
        CarModelVo vo = baseMapper.getInfoById(id);
        return vo;
    }

    @Override
    public List<CarModelVo> getList(Integer statusCode) {
        List<CarModelVo> list = baseMapper.getList(statusCode);
        return list;
    }
}
