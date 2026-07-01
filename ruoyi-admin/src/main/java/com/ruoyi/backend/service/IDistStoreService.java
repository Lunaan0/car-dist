package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistStore;

import java.util.List;

public interface IDistStoreService extends IService<DistStore> {

    IPage<DistStore> listPage(Integer pageNum, Integer pageSize, String storeName, String status);

    void addDistStore(DistStore distStore);

    void editDistStore(DistStore distStore);

    void removeDistStore(Long[] ids);

    List<DistStore> getAll();
}