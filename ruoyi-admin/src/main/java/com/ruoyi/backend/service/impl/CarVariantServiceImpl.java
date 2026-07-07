package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * <p>
 * 车型配置版本 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Service
@RequiredArgsConstructor
public class CarVariantServiceImpl extends ServiceImpl<CarVariantMapper, CarVariant> implements ICarVariantService {

    private final CarModelMapper carModelMapper;

    @Override
    public List<CarVariant> listByModelId(Long modelId) {
        return list(new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, modelId)
            .orderByDesc(CarVariant::getIsDefault)
            .orderByAsc(CarVariant::getPriceCents)
            .orderByAsc(CarVariant::getId));
    }

    @Override
    public void addCarVariant(CarVariant carVariant) {
        validateCarVariant(carVariant);
        if (carVariant.getIsDefault() == null) {
            carVariant.setIsDefault(count(new LambdaQueryWrapper<CarVariant>()
                .eq(CarVariant::getModelId, carVariant.getModelId())) == 0);
        }
        if (Boolean.TRUE.equals(carVariant.getIsDefault())) {
            clearDefaultVariant(carVariant.getModelId(), null);
        }
        carVariant.setCreateBy(SecurityUtils.getUsername());
        if (!save(carVariant)) {
            throw new ServiceException("新增车型套餐失败");
        }
    }

    @Override
    public void editCarVariant(CarVariant carVariant) {
        if (carVariant.getId() == null) {
            throw new ServiceException("套餐ID不能为空");
        }
        validateCarVariant(carVariant);
        if (Boolean.TRUE.equals(carVariant.getIsDefault())) {
            clearDefaultVariant(carVariant.getModelId(), carVariant.getId());
        }
        carVariant.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(carVariant)) {
            throw new ServiceException("修改车型套餐失败");
        }
    }

    @Override
    public void removeCarVariants(Long[] ids) {
        List<CarVariant> variants = listByIds(Arrays.asList(ids));
        if (variants.isEmpty()) {
            return;
        }
        Long modelId = variants.get(0).getModelId();
        boolean removedDefault = variants.stream().anyMatch(item -> Boolean.TRUE.equals(item.getIsDefault()));
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除车型套餐失败");
        }
        if (removedDefault) {
            CarVariant nextDefault = getOne(new LambdaQueryWrapper<CarVariant>()
                .eq(CarVariant::getModelId, modelId)
                .orderByAsc(CarVariant::getPriceCents)
                .orderByAsc(CarVariant::getId)
                .last("limit 1"));
            if (nextDefault != null) {
                nextDefault.setIsDefault(Boolean.TRUE);
                updateById(nextDefault);
            }
        }
    }

    private void validateCarVariant(CarVariant carVariant) {
        if (carVariant.getModelId() == null) {
            throw new ServiceException("所属车型不能为空");
        }
        if (carModelMapper.selectById(carVariant.getModelId()) == null) {
            throw new ServiceException("所属车型不存在");
        }
        if (carVariant.getName() == null || carVariant.getName().trim().isEmpty()) {
            throw new ServiceException("套餐名称不能为空");
        }
        if (carVariant.getPriceCents() == null || carVariant.getPriceCents() < 0) {
            throw new ServiceException("套餐售价不能为空");
        }
        Long currentId = carVariant.getId() == null ? -1L : carVariant.getId();
        boolean nameExists = count(new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, carVariant.getModelId())
            .eq(CarVariant::getName, carVariant.getName())
            .ne(CarVariant::getId, currentId)) > 0;
        if (nameExists) {
            throw new ServiceException("同一车型下套餐名称已存在");
        }
    }

    private void clearDefaultVariant(Long modelId, Long excludeId) {
        LambdaQueryWrapper<CarVariant> queryWrapper = new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, modelId)
            .eq(CarVariant::getIsDefault, true);
        if (excludeId != null) {
            queryWrapper.ne(CarVariant::getId, excludeId);
        }
        List<CarVariant> currentDefaults = list(queryWrapper);
        for (CarVariant currentDefault : currentDefaults) {
            currentDefault.setIsDefault(Boolean.FALSE);
            updateById(currentDefault);
        }
    }
}
