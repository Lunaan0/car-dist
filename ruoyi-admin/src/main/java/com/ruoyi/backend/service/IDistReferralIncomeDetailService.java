package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 转介绍收益明细流水服务。
 *
 * <p>流水记录奖励生成、冻结、可领取、结算或失效等资金状态变化，是收益统计和结算追溯的事实来源。
 * 不得通过修改转介绍记录直接修正收益金额；涉及资金修正时应新增或按既定规则更新流水。</p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface IDistReferralIncomeDetailService extends IService<DistReferralIncomeDetail> {

}
