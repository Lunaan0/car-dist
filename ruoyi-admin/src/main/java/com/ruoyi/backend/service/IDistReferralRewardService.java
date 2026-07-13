package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * App 车主转介绍收益与经理晋升信息服务。
 *
 * <p>查询结果基于当前用户的转介绍记录、收益汇总及组织关系聚合。该服务只用于当前登录用户自助查询，
 * 不能作为后台统计或跨用户查询入口。</p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface IDistReferralRewardService extends IService<DistReferralReward> {

    /**
     * 查询车主转介绍收益概览、奖励规则和个人转介绍记录。
     *
     * @param distUserId 当前登录 App 用户主键
     * @return 当前用户的收益与转介绍信息
     */
    AppReferralIncomeVO getIncomeInfo(Long distUserId);

    /**
     * 查询车主经理资格、团队规模和晋升进度。
     *
     * @param distUserId 当前登录 App 用户主键
     * @return 当前用户的经理运营信息
     */
    AppReferralManagerVO getManagerInfo(Long distUserId);
}
