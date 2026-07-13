package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface DistOrderMapper extends BaseMapper<CarOrder> {

    IPage<OrderManagePageVo> selectPageWithCustomer(Page<OrderManagePageVo> page,
                                                    @Param("dto") OrderPageDTO dto,
                                                    @Param("userIds") List<Long> userIds,
                                                    @Param("storeIds") List<Long> storeIds,
                                                    @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);
}
