package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.vo.SalesmanBusinessDataVO;
import com.ruoyi.backend.entity.vo.SalesmanCommissionIncomeSummaryVO;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/** 业务员营业数据的跨订单类型查询。 */
public interface SalesmanBusinessDataMapper {

    List<SalesmanBusinessDataVO.BusinessTypeStatisticsVO> selectStatistics(@Param("salesmanId") Long salesmanId,
                                                                             @Param("startTime") LocalDateTime startTime,
                                                                             @Param("endTimeExclusive") LocalDateTime endTimeExclusive);

    long countDetails(@Param("salesmanId") Long salesmanId,
                      @Param("startTime") LocalDateTime startTime,
                      @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                      @Param("businessType") String businessType,
                      @Param("ledgerStatus") String ledgerStatus);

    long countDistinctCustomers(@Param("salesmanId") Long salesmanId,
                                @Param("startTime") LocalDateTime startTime,
                                @Param("endTimeExclusive") LocalDateTime endTimeExclusive);

    List<SalesmanBusinessDataVO.BusinessDetailVO> selectDetailPage(@Param("salesmanId") Long salesmanId,
                                                                     @Param("startTime") LocalDateTime startTime,
                                                                     @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                                                                     @Param("businessType") String businessType,
                                                                     @Param("ledgerStatus") String ledgerStatus,
                                                                     @Param("offset") long offset,
                                                                      @Param("pageSize") long pageSize);

    long countCommissionIncomeLedgers(@Param("salesmanId") Long salesmanId,
                                      @Param("ledgerStatus") String ledgerStatus);

    List<DistFinanceLedger> selectCommissionIncomeLedgerPage(@Param("salesmanId") Long salesmanId,
                                                               @Param("ledgerStatus") String ledgerStatus,
                                                               @Param("offset") long offset,
                                                               @Param("pageSize") long pageSize);

    SalesmanCommissionIncomeSummaryVO selectCommissionIncomeSummary(@Param("salesmanId") Long salesmanId);

    List<SalesmanCommissionIncomeSummaryVO.IncomeTypeSummaryVO> selectCommissionIncomeTypeSummaries(
        @Param("salesmanId") Long salesmanId);

    List<SalesmanCommissionIncomeSummaryVO.LevelSummaryVO> selectRegularCommissionLevelSummaries(
        @Param("salesmanId") Long salesmanId);
}
