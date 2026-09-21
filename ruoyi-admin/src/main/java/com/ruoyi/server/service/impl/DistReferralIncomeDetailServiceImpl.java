package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistReferralIncomeDetailService;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.mapper.DistReferralIncomeDetailMapper;
import org.springframework.stereotype.Service;

/**
 * 转介绍收益明细流水 CRUD 服务。
 *
 * <p>流水是收益统计和结算追溯的事实来源；当前只需要通用持久化能力，因此合并原空接口与空实现。</p>
 */
@Service
public class DistReferralIncomeDetailServiceImpl
    extends ServiceImpl<DistReferralIncomeDetailMapper, DistReferralIncomeDetail> implements IDistReferralIncomeDetailService {
}
