package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.CarVariant;

import java.util.List;

/**
 * <p>
 * 车型配置版本 服务类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface ICarVariantService extends IService<CarVariant> {

    List<CarVariant> listByModelId(Long modelId);

    void addCarVariant(CarVariant carVariant);

    void editCarVariant(CarVariant carVariant);

    void removeCarVariants(Long[] ids);
}
