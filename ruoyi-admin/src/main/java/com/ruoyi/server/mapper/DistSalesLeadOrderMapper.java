package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistSalesLeadOrder;
import com.ruoyi.server.entity.domain.DistSalesLead;
import com.ruoyi.server.entity.dto.SalesLeadQueryDTO;
import com.ruoyi.server.entity.vo.SalesLeadListVO;
import com.ruoyi.server.entity.vo.SalesLeadOrderCountVO;
import com.ruoyi.server.entity.vo.SalesLeadOrderVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 线索订单关系查询与幂等写入。 */
@Mapper
public interface DistSalesLeadOrderMapper extends BaseMapper<DistSalesLeadOrder> {
    int insertIgnore(DistSalesLeadOrder relation);

    List<SalesLeadOrderCountVO> selectCounts(@Param("leadIds") List<Long> leadIds);

    List<SalesLeadOrderVO> selectOrders(@Param("leadId") Long leadId);

    IPage<DistSalesLead> selectCompletedPage(Page<DistSalesLead> page,
                                             @Param("storeId") Long storeId,
                                             @Param("salesmanId") Long salesmanId,
                                             @Param("query") SalesLeadQueryDTO query);

    List<SalesLeadListVO> selectLatestVehicleSnapshots(@Param("leadIds") List<Long> leadIds);

    List<String> selectCompletedPurchaseBrands(@Param("storeId") Long storeId,
                                               @Param("salesmanId") Long salesmanId);
}
