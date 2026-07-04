package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppWorkbenchVO;

/**
 * App 工作台首页聚合服务
 */
public interface AppWorkbenchService {

    /**
     * 查询当前业务员工作台首页数据
     *
     * @param distUserId 当前分销用户ID
     * @return 首页聚合数据
     */
    AppWorkbenchVO getWorkbench(Long distUserId);
}
