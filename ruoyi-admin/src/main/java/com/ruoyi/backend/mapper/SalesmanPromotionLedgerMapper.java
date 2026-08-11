package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.vo.SalesmanPromotionLedgerVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/** 业务员拓客成交台账只读查询。 */
public interface SalesmanPromotionLedgerMapper {

    SalesmanPromotionLedgerVO selectSummary(@Param("salesmanId") Long salesmanId,
                                             @Param("startTime") LocalDateTime startTime,
                                             @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                                             @Param("carModelName") String carModelName);

    long countRecords(@Param("salesmanId") Long salesmanId,
                      @Param("startTime") LocalDateTime startTime,
                      @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                      @Param("carModelName") String carModelName);

    List<String> selectCarModelOptions(@Param("salesmanId") Long salesmanId,
                                       @Param("startTime") LocalDateTime startTime,
                                       @Param("endTimeExclusive") LocalDateTime endTimeExclusive);

    List<SalesmanPromotionLedgerVO.Record> selectPage(@Param("salesmanId") Long salesmanId,
                                                       @Param("startTime") LocalDateTime startTime,
                                                       @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                                                       @Param("carModelName") String carModelName,
                                                       @Param("offset") long offset,
                                                       @Param("pageSize") long pageSize);

    SalesmanPromotionLedgerVO.Record selectRecordByOrderId(@Param("salesmanId") Long salesmanId,
                                                            @Param("orderId") Long orderId);

    SalesmanPromotionLedgerVO.Record selectLatestRecordByLeadId(@Param("salesmanId") Long salesmanId,
                                                                  @Param("leadId") Long leadId);

    List<SalesmanPromotionLedgerVO.FollowLog> selectFollowLogs(@Param("salesmanId") Long salesmanId,
                                                                 @Param("leadId") Long leadId);
}
