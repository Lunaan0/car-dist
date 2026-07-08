package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistOpsWarningRecord;
import com.ruoyi.backend.entity.dto.DistOpsTracePageDTO;
import com.ruoyi.backend.entity.dto.DistOpsWarningPageDTO;
import com.ruoyi.backend.entity.vo.DistOpsTraceVO;
import com.ruoyi.backend.entity.vo.DistOpsWarningSummaryVO;

public interface IDistOpsAlertService {

    DistOpsWarningSummaryVO getWarningSummary();

    IPage<DistOpsWarningRecord> listWarningPage(DistOpsWarningPageDTO query);

    IPage<DistOpsTraceVO> listTracePage(DistOpsTracePageDTO query);

    void refreshWarnings();
}
