package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.vo.SalesmanAccessoryOrderStatisticsVO;
import com.ruoyi.backend.entity.vo.SalesmanAccessoryOrderCommissionVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * <p>
 * 订单主表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface DistAccessoryOrderMapper extends BaseMapper<DistAccessoryOrder> {

    IPage<DistAccessoryOrder> selectSalesmanCommissionOrderPage(Page<DistAccessoryOrder> page,
                                                                @Param("salesmanId") Long salesmanId,
                                                                @Param("orderStatus") Integer orderStatus,
                                                                @Param("keyword") String keyword);

    SalesmanAccessoryOrderStatisticsVO selectSalesmanCommissionOrderStatistics(
        @Param("salesmanId") Long salesmanId,
        @Param("todayStart") LocalDateTime todayStart,
        @Param("tomorrowStart") LocalDateTime tomorrowStart,
        @Param("monthStart") LocalDateTime monthStart);

    boolean existsSalesmanCommissionOrder(@Param("salesmanId") Long salesmanId,
                                           @Param("orderId") Long orderId);

    List<SalesmanAccessoryOrderCommissionVO> selectSalesmanCommissionAmounts(
        @Param("salesmanId") Long salesmanId,
        @Param("orderIds") List<Long> orderIds);
}
