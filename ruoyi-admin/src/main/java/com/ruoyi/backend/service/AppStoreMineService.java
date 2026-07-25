package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppStoreMineVO;

/**
 * 门店端个人中心服务。
 */
public interface AppStoreMineService {

    /**
     * 查询门店个人中心信息。
     *
     * @param managerUserId 店长用户ID
     * @return 聚合的个人信息和门店信息
     */
    AppStoreMineVO getStoreMineInfo(Long managerUserId);
}
