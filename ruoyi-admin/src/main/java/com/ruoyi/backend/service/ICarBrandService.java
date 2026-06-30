package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.CarBrand;
import com.ruoyi.backend.entity.dto.CarBrandPageDTO;

public interface ICarBrandService extends IService<CarBrand>
{
    IPage<CarBrand> listPage(CarBrandPageDTO pageDTO);

    void addCarBrand(CarBrand carBrand);

    void editCarBrand(CarBrand carBrand);

    void removeCarBrand(Long[] ids);
}