package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppMineVO;

/**
 * "我的"页面聚合服务接口
 *
 * @author codex
 */
public interface AppMineService {

    /**
     * 获取"我的"页面聚合数据
     *
     * @param distUserId 当前分销用户ID
     * @return 聚合数据
     */
    AppMineVO getMineInfo(Long distUserId);
}