package com.ruoyi.backend.service.impl;

import java.util.Arrays;
import java.util.List;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import org.springframework.stereotype.Service;

@Service
public class DistStoreServiceImpl extends ServiceImpl<DistStoreMapper, DistStore> implements IDistStoreService {

    @Override
    public IPage<DistStore> listPage(Integer pageNum, Integer pageSize, String storeName, String status) {
        Page<DistStore> page = new Page<>(pageNum != null ? pageNum : 1, pageSize != null ? pageSize : 10);
        LambdaQueryWrapper<DistStore> qw = new LambdaQueryWrapper<>();
        qw.like(StringUtils.isNotEmpty(storeName), DistStore::getStoreName, storeName);
        qw.eq(StringUtils.isNotEmpty(status), DistStore::getStatus, status);
        qw.orderByDesc(DistStore::getCreateTime);
        return page(page, qw);
    }

    @Override
    public void addDistStore(DistStore distStore) {
        if (!checkStoreNameUnique(distStore)) {
            throw new ServiceException("新增门店失败，门店名称'" + distStore.getStoreName() + "'已存在");
        }
        distStore.setCreateBy(SecurityUtils.getUsername());
        if (!save(distStore)) {
            throw new ServiceException("新增门店失败");
        }
    }

    @Override
    public void editDistStore(DistStore distStore) {
        if (!checkStoreNameUnique(distStore)) {
            throw new ServiceException("修改门店失败，门店名称'" + distStore.getStoreName() + "'已存在");
        }
        distStore.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distStore)) {
            throw new ServiceException("修改门店失败");
        }
    }

    @Override
    public void removeDistStore(Long[] ids) {
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除门店失败");
        }
    }

    @Override
    public List<DistStore> getAll() {
        LambdaQueryWrapper<DistStore> qw = new LambdaQueryWrapper<>();
        qw.eq(DistStore::getStatus, "0");
        qw.orderByDesc(DistStore::getCreateTime);
        return list(qw);
    }

    private boolean checkStoreNameUnique(DistStore distStore) {
        Long id = distStore.getId() != null ? distStore.getId() : -1L;
        return !exists(new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getStoreName, distStore.getStoreName())
            .ne(id != -1L, DistStore::getId, id));
    }
}