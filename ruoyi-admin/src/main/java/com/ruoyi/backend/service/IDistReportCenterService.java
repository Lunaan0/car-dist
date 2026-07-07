package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DistReportQueryDTO;
import com.ruoyi.backend.entity.vo.DistReportExportVO;
import com.ruoyi.backend.entity.vo.DistReportOverviewVO;

import java.util.List;

public interface IDistReportCenterService {

    DistReportOverviewVO getOverview(DistReportQueryDTO queryDTO);

    List<DistReportExportVO> listExportData(DistReportQueryDTO queryDTO);
}
