package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.dto.SalesmanAfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.SalesmanFinanceReminderRaw;
import com.ruoyi.backend.entity.vo.SalesmanInsuranceReminderRaw;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 业务员端售后数据访问，所有查询均从成交订单的推广归属收敛数据范围。 */
public interface SalesmanAfterSaleMapper {

    long countCasesBySalesman(@Param("salesmanId") Long salesmanId,
                              @Param("query") SalesmanAfterSaleCaseQueryDTO query);

    List<SalesmanAfterSaleCaseVO> selectCasePageBySalesman(@Param("salesmanId") Long salesmanId,
                                                            @Param("query") SalesmanAfterSaleCaseQueryDTO query,
                                                            @Param("offset") long offset,
                                                            @Param("pageSize") long pageSize);

    DistAfterSaleCase selectCaseByIdForSalesman(@Param("salesmanId") Long salesmanId,
                                                 @Param("caseId") Long caseId);

    long countFinanceCasesBySalesman(@Param("salesmanId") Long salesmanId);

    List<SalesmanFinanceReminderRaw> selectFinanceCasePageBySalesman(@Param("salesmanId") Long salesmanId,
                                                                      @Param("offset") long offset,
                                                                      @Param("pageSize") long pageSize);

    long countInsurancePoliciesBySalesman(@Param("salesmanId") Long salesmanId);

    List<SalesmanInsuranceReminderRaw> selectInsurancePolicyPageBySalesman(@Param("salesmanId") Long salesmanId,
                                                                            @Param("offset") long offset,
                                                                            @Param("pageSize") long pageSize);

    long countAfterSaleCasesBySalesman(@Param("salesmanId") Long salesmanId);

    List<SalesmanAfterSaleCaseVO> selectAfterSaleCasePageBySalesman(@Param("salesmanId") Long salesmanId,
                                                                      @Param("offset") long offset,
                                                                      @Param("pageSize") long pageSize);
}
