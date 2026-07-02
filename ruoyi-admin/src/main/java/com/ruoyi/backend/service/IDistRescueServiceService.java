package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import java.util.List;

public interface IDistRescueServiceService extends IService<DistRescueService> {

    IPage<DistRescueService> listPage(Integer pageNum, Integer pageSize, String serviceName, String status);

    List<DistRescueService> listAll(String serviceName, String status);

    DistRescueService getByServiceName(String serviceName);

    void addService(DistRescueService entity);

    void editService(DistRescueService entity);

    void removeService(Long[] ids);
}