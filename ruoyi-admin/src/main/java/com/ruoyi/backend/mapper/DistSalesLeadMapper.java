package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 门店意向客户线索数据访问。 */
@Mapper
public interface DistSalesLeadMapper extends BaseMapper<DistSalesLead> {
    DistSalesLead selectForOrderUpdate(@Param("storeId") Long storeId,
                                       @Param("businessType") String businessType,
                                       @Param("customerUserId") Long customerUserId,
                                       @Param("customerPhone") String customerPhone);

    List<DistSalesLead> selectByIdentity(@Param("storeId") Long storeId,
                                         @Param("businessType") String businessType,
                                         @Param("customerUserId") Long customerUserId,
                                         @Param("customerPhone") String customerPhone);
}
