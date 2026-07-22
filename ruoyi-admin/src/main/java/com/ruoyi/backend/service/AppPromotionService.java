package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppPromotionOverviewVO;

/** 推广码渠道入口、扫码行为和转化统计服务。 */
public interface AppPromotionService {
    AppPromotionOverviewVO getOverview(Long promoterId, Integer days);
    void recordVisit(String linkToken, Long visitorUserId);
    void recordBind(String linkToken, Long visitorUserId);
    String resolvePromotionCode(String linkToken);
}
