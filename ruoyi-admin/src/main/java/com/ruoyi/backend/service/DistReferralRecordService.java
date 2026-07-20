package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import org.springframework.stereotype.Service;

/**
 * 车主转介绍业务事件 CRUD 服务。
 *
 * <p>转介绍记录与收益流水是不同业务事实；该类仅提供记录的通用持久化能力，奖励口径仍由上层服务维护。</p>
 */
@Service
public class DistReferralRecordService extends ServiceImpl<DistReferralRecordMapper, DistReferralRecord> {
}
