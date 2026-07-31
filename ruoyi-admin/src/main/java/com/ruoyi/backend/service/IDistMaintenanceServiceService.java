package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.dto.DistMaintenanceServicePageDTO;
import com.ruoyi.backend.entity.vo.DistMaintenanceServiceManageVO;

import java.util.List;

public interface IDistMaintenanceServiceService extends IService<DistMaintenanceService> {

    IPage<DistMaintenanceServiceManageVO> listPage(DistMaintenanceServicePageDTO pageDTO);

    DistMaintenanceServiceManageVO getManageInfo(Long id);

    /**
     * 返回 App 端可选的启用服务项。
     * 这里只返回未删除且状态为启用的数据，避免 App 端看到后台已停用的项目。
     */
    List<DistMaintenanceService> listEnabledServices();

    void addDistMaintenanceService(DistMaintenanceService distMaintenanceService);

    void editDistMaintenanceService(DistMaintenanceService distMaintenanceService);

    void removeDistMaintenanceService(Long[] ids);
}
