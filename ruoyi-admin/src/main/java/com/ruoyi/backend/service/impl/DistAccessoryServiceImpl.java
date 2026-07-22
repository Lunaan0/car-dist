package com.ruoyi.backend.service.impl;

import java.util.Arrays;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.service.IDistAccessoryService;
import org.springframework.stereotype.Service;

@Service
public class DistAccessoryServiceImpl extends ServiceImpl<DistAccessoryMapper, DistAccessory> implements IDistAccessoryService {

    @Override
    public IPage<DistAccessory> listPage(DistAccessoryPageDTO pageDTO) {
        int pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
        Page<DistAccessory> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DistAccessory> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getAccessoryName()), DistAccessory::getAccessoryName, pageDTO.getAccessoryName());
        queryWrapper.eq(pageDTO.getCategoryType() != null, DistAccessory::getCategoryType, pageDTO.getCategoryType() != null ? pageDTO.getCategoryType().getCode() : null);
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStatus()), DistAccessory::getStatus, pageDTO.getStatus());
        queryWrapper.orderByAsc(DistAccessory::getSortOrder);
        queryWrapper.orderByDesc(DistAccessory::getCreateTime);
        return page(page, queryWrapper);
    }

    @Override
    public void addDistAccessory(DistAccessory distAccessory) {
        validateAccessory(distAccessory);
        if (!checkAccessoryNameUnique(distAccessory)) {
            throw new ServiceException("新增配件'" + distAccessory.getAccessoryName() + "'失败，配件名称已存在");
        }
        distAccessory.setCreateBy(SecurityUtils.getUsername());
        if (StringUtils.isEmpty(distAccessory.getStatus())) {
            distAccessory.setStatus("0");
        }
        boolean success = save(distAccessory);
        if (!success) {
            throw new ServiceException("新增配件失败");
        }
    }

    @Override
    public void editDistAccessory(DistAccessory distAccessory) {
        validateAccessory(distAccessory);
        if (!checkAccessoryNameUnique(distAccessory)) {
            throw new ServiceException("修改配件'" + distAccessory.getAccessoryName() + "'失败，配件名称已存在");
        }
        distAccessory.setUpdateBy(SecurityUtils.getUsername());
        boolean success = updateById(distAccessory);
        if (!success) {
            throw new ServiceException("修改配件失败");
        }
    }

    @Override
    public void removeDistAccessory(Long[] ids) {
        boolean success = removeByIds(Arrays.asList(ids));
        if (!success) {
            throw new ServiceException("删除配件失败");
        }
    }

    private boolean checkAccessoryNameUnique(DistAccessory distAccessory) {
        Long id = StringUtils.isNull(distAccessory.getId()) ? -1L : distAccessory.getId();
        DistAccessory info = getOne(new LambdaQueryWrapper<DistAccessory>()
            .eq(DistAccessory::getAccessoryName, distAccessory.getAccessoryName())
            .ne(DistAccessory::getId, id));
        return StringUtils.isNull(info);
    }

    private void validateAccessory(DistAccessory distAccessory) {
        if (StringUtils.isEmpty(distAccessory.getAccessoryName())) {
            throw new ServiceException("配件名称不能为空");
        }
        if (distAccessory.getCategoryType() == null) {
            throw new ServiceException("商品分类不能为空");
        }
        if (distAccessory.getPrice() == null) {
            throw new ServiceException("商品价格不能为空");
        }
    }
}
