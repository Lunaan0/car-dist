package com.ruoyi.backend.service.impl;

import java.util.Arrays;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.backend.entity.domain.CarBrand;
import com.ruoyi.backend.entity.dto.CarBrandPageDTO;
import com.ruoyi.backend.mapper.CarBrandMapper;
import com.ruoyi.backend.service.ICarBrandService;
import org.springframework.stereotype.Service;

@Service
public class CarBrandServiceImpl extends ServiceImpl<CarBrandMapper, CarBrand> implements ICarBrandService
{
    @Override
    public IPage<CarBrand> listPage(CarBrandPageDTO pageDTO)
    {
        Integer pageNum = pageDTO.getPageNum() != null ? pageDTO.getPageNum() : 1;
        Integer pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<CarBrand> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<CarBrand> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getBrandName()), CarBrand::getBrandName, pageDTO.getBrandName());
        queryWrapper.eq(pageDTO.getStatus() != null, CarBrand::getStatus, pageDTO.getStatus());
        queryWrapper.orderByDesc(CarBrand::getCreateTime);
        return page(page, queryWrapper);
    }

    @Override
    public void addCarBrand(CarBrand carBrand)
    {
        if (!checkBrandNameUnique(carBrand))
        {
            throw new ServiceException("新增品牌'" + carBrand.getBrandName() + "'失败，品牌名称已存在");
        }
        carBrand.setCreateBy(SecurityUtils.getUsername());
        boolean success = save(carBrand);
        if (!success)
        {
            throw new ServiceException("新增品牌失败");
        }
    }

    @Override
    public void editCarBrand(CarBrand carBrand)
    {
        if (!checkBrandNameUnique(carBrand))
        {
            throw new ServiceException("修改品牌'" + carBrand.getBrandName() + "'失败，品牌名称已存在");
        }
        carBrand.setUpdateBy(SecurityUtils.getUsername());
        boolean success = updateById(carBrand);
        if (!success)
        {
            throw new ServiceException("修改品牌失败");
        }
    }

    @Override
    public void removeCarBrand(Long[] ids)
    {
        boolean success = removeByIds(Arrays.asList(ids));
        if (!success)
        {
            throw new ServiceException("删除品牌失败");
        }
    }

    private boolean checkBrandNameUnique(CarBrand carBrand)
    {
        Long id = StringUtils.isNull(carBrand.getId()) ? -1L : carBrand.getId();
        CarBrand info = getOne(new LambdaQueryWrapper<CarBrand>()
            .eq(CarBrand::getBrandName, carBrand.getBrandName())
            .ne(CarBrand::getId, id));
        if (StringUtils.isNotNull(info))
        {
            return false;
        }
        return true;
    }
}