package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.SalesmanHomeRawVO;

/**
 * 业务员首页原始数据查询服务。
 */
public interface SalesmanHomeService {

    /**
     * 查询业务员首页所需的原始业务记录。
     *
     * @param distUserId 当前 App 登录的分销用户 ID
     * @return 原始业务数据；用户不存在时返回 null
     */
    SalesmanHomeRawVO getHomeRawData(Long distUserId);
}
