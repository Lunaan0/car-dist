package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.DistSalesLeadPlan;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/** 意向客户跟进计划数据访问。 */
@Mapper
public interface DistSalesLeadPlanMapper extends BaseMapper<DistSalesLeadPlan> {

    List<Long> selectLeadIdsByLatestStatus(@Param("storeId") Long storeId,
                                           @Param("salesmanId") Long salesmanId,
                                           @Param("status") String status,
                                           @Param("now") LocalDateTime now);
}
