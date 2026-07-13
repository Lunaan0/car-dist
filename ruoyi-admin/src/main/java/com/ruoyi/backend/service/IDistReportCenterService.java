package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DistReportQueryDTO;
import com.ruoyi.backend.entity.vo.DistReportExportVO;
import com.ruoyi.backend.entity.vo.DistReportOverviewVO;

import java.util.List;

/**
 * 分销运营报表聚合服务。
 *
 * <p>总览和导出均使用同一查询范围、时间区间与业务口径。金额字段保持原始金额单位，
 * 不在服务层追加页面展示格式；无权限账号的空范围应返回零值统计，而不是全量统计。</p>
 */
public interface IDistReportCenterService {

    /**
     * 汇总查询范围内的新车、配件、充电、售后、转介绍、分佣和权益指标。
     *
     * @param queryDTO 时间、组织及业务维度筛选条件
     * @return 总览卡片、趋势、构成及筛选摘要
     */
    DistReportOverviewVO getOverview(DistReportQueryDTO queryDTO);

    /**
     * 将总览中的趋势和汇总数据转换为导出行，保证下载结果与页面统计口径一致。
     *
     * @param queryDTO 与总览相同的筛选条件
     * @return 可供导出的明细趋势行和汇总行
     */
    List<DistReportExportVO> listExportData(DistReportQueryDTO queryDTO);
}
