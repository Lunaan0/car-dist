package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;

/**
 * App 推广收益详情页聚合服务
 */
public interface AppReferralIncomeService {

    AppReferralIncomeVO getIncomeInfo(Long distUserId);
}
