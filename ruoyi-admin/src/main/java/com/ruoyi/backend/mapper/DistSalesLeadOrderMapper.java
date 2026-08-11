package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistSalesLeadOrder;
import com.ruoyi.backend.entity.vo.SalesLeadOrderCountVO;
import com.ruoyi.backend.entity.vo.SalesLeadOrderVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 线索订单关系查询与幂等写入。 */
@Mapper
public interface DistSalesLeadOrderMapper extends BaseMapper<DistSalesLeadOrder> {
    int insertIgnore(DistSalesLeadOrder relation);

    List<SalesLeadOrderCountVO> selectCounts(@Param("leadIds") List<Long> leadIds);

    List<SalesLeadOrderVO> selectOrders(@Param("leadId") Long leadId);
}
