package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.dto.DistMaintenanceServicePageDTO;

public interface IDistMaintenanceServiceService extends IService<DistMaintenanceService> {

    IPage<DistMaintenanceService> listPage(DistMaintenanceServicePageDTO pageDTO);

    void addDistMaintenanceService(DistMaintenanceService distMaintenanceService);

    void editDistMaintenanceService(DistMaintenanceService distMaintenanceService);

    void removeDistMaintenanceService(Long[] ids);
}