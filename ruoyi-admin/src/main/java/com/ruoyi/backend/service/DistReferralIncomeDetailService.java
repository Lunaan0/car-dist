package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.mapper.DistReferralIncomeDetailMapper;
import org.springframework.stereotype.Service;

/**
 * 转介绍收益明细流水 CRUD 服务。
 *
 * <p>流水是收益统计和结算追溯的事实来源；当前只需要通用持久化能力，因此合并原空接口与空实现。</p>
 */
@Service
public class DistReferralIncomeDetailService
    extends ServiceImpl<DistReferralIncomeDetailMapper, DistReferralIncomeDetail> {
}
