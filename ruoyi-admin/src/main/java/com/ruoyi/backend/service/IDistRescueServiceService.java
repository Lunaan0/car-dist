package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import java.util.List;
import com.ruoyi.backend.entity.vo.DistRescueServiceManageVO;

/**
 * 道路救援服务项目目录服务。
 *
 * <p>维护救援项目的当前名称、费用和启停状态；救援订单创建后必须使用订单快照，
 * 不能因目录修改而改变已下单项目的服务内容或计费依据。</p>
 */
public interface IDistRescueServiceService extends IService<DistRescueService> {

    IPage<DistRescueServiceManageVO> listPage(Integer pageNum, Integer pageSize, String serviceName, String status);

    List<DistRescueService> listAll(String serviceName, String status);

    List<DistRescueServiceManageVO> listManageAll(String serviceName, String status);

    DistRescueServiceManageVO getManageInfo(Long id);

    DistRescueService getByServiceName(String serviceName);

    void addService(DistRescueService entity);

    void editService(DistRescueService entity);

    void removeService(Long[] ids);
}
