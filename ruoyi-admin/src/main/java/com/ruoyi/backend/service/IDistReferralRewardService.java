package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 推广收益汇总表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface IDistReferralRewardService extends IService<DistReferralReward> {

    AppReferralIncomeVO getIncomeInfo(Long distUserId);

    AppReferralManagerVO getManagerInfo(Long distUserId);
}
