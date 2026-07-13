package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.ICarVehicleService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CarVehicleServiceImpl extends ServiceImpl<CarVehicleMapper, CarVehicle> implements ICarVehicleService {

    private final ICarVariantService carVariantService;

    @Override
    public List<CarAvailableStoreVo> listAvailableStores(Long modelId, Long variantId) {
        Long resolvedVariantId = resolveVariantId(modelId, variantId);
        return baseMapper.selectAvailableStoresByVariantId(resolvedVariantId);
    }

    private Long resolveVariantId(Long modelId, Long variantId) {
        if (variantId != null) {
            CarVariant variant = carVariantService.getById(variantId);
            if (variant == null) {
                throw new ServiceException("车型配置不存在");
            }
            if (modelId != null && !Objects.equals(modelId, variant.getModelId())) {
                throw new ServiceException("车型与配置不匹配");
            }
            return variantId;
        }

        if (modelId == null) {
            throw new ServiceException("请选择车型或配置");
        }

        List<CarVariant> variants = carVariantService.listByModelId(modelId);
        if (CollectionUtils.isEmpty(variants)) {
            throw new ServiceException("当前车型暂无可售配置");
        }
        return variants.get(0).getId();
    }
}
