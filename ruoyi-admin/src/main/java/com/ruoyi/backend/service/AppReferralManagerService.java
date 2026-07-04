package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppReferralManagerVO;

/**
 * App 营销主管页面聚合服务
 */
public interface AppReferralManagerService {

    AppReferralManagerVO getManagerInfo(Long distUserId);
}
