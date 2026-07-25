package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.vo.AppStoreEquitySummaryVO;

/**
 * 门店端股权服务。
 *
 * <p>面向店长提供门店股权期权的汇总查询和发放记录分页查询。
 * 所有查询均限定当前店长所属门店，避免跨门店数据泄露。</p>
 */
public interface AppStoreEquityService {

    /**
     * 查询门店股权汇总数据。
     *
     * @param managerUserId 店长用户ID
     * @return 股权、期权、份额总额及发放记录统计
     */
    AppStoreEquitySummaryVO getEquitySummary(Long managerUserId);

    /**
     * 分页查询门店股权发放记录。
     *
     * @param managerUserId 店长用户ID
     * @param pageNum       页码
     * @param pageSize      每页大小
     * @return 发放记录分页数据
     */
    IPage<DistEquityGrant> listGrants(Long managerUserId, Integer pageNum, Integer pageSize);
}
