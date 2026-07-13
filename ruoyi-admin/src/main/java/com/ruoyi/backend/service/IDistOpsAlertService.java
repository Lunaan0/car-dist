package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistOpsWarningRecord;
import com.ruoyi.backend.entity.dto.DistOpsTracePageDTO;
import com.ruoyi.backend.entity.dto.DistOpsWarningPageDTO;
import com.ruoyi.backend.entity.vo.DistOpsTraceVO;
import com.ruoyi.backend.entity.vo.DistOpsWarningSummaryVO;

/**
 * 运营预警与处理轨迹查询服务。
 *
 * <p>预警记录反映当前规则扫描结果，处理轨迹记录人工或自动处置过程。刷新操作重算预警，
 * 不应被用作修改历史处置事实的入口。</p>
 */
public interface IDistOpsAlertService {

    /** @return 当前有效预警的汇总统计 */
    DistOpsWarningSummaryVO getWarningSummary();

    /** @param query 预警类型、状态及分页条件 @return 预警记录分页数据 */
    IPage<DistOpsWarningRecord> listWarningPage(DistOpsWarningPageDTO query);

    /** @param query 预警处理轨迹筛选与分页条件 @return 处理轨迹分页数据 */
    IPage<DistOpsTraceVO> listTracePage(DistOpsTracePageDTO query);

    /** 重新扫描业务数据并刷新当前预警状态。 */
    void refreshWarnings();
}
