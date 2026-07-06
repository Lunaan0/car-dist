package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.vo.DistStoreManageVo;

import java.util.List;

public interface IDistStoreService extends IService<DistStore> {

    IPage<DistStoreManageVo> listPage(Integer pageNum, Integer pageSize, String storeName, String status, String contractStatus);

    void addDistStore(DistStore distStore);

    void editDistStore(DistStore distStore);

    void removeDistStore(Long[] ids);

    List<DistStore> getAll();

    DistStore getManageInfo(Long id);
}
