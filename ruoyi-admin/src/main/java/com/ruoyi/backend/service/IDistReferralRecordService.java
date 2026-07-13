package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 车主转介绍业务事件记录服务。
 *
 * <p>记录“推荐客户购车”与“推荐门店签约”等业务事实及其完成状态，是奖励资格判定的业务来源。
 * 它不等同于收益流水：同一条转介绍记录可在不同里程碑产生多笔收益，奖励金额应以收益流水为准。</p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface IDistReferralRecordService extends IService<DistReferralRecord> {

}
