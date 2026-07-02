package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;

public interface IDistAccessoryService extends IService<DistAccessory> {

    IPage<DistAccessory> listPage(DistAccessoryPageDTO pageDTO);

    void addDistAccessory(DistAccessory distAccessory);

    void editDistAccessory(DistAccessory distAccessory);

    void removeDistAccessory(Long[] ids);
}
