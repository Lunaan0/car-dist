package com.ruoyi.server.mapper;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.ruoyi.server.entity.dto.OrderPageDTO;
import com.ruoyi.server.entity.vo.OrderManagePageVo;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;

import java.util.List;

public interface DistOrderMapper extends BaseMapper<CarOrder> {

    /** 锁定订单行，礼品登记与订单取消使用同一行作为并发裁决点。 */
    @Select("SELECT * FROM car_order WHERE id = #{id} FOR UPDATE")
    CarOrder selectByIdForUpdate(@Param("id") Long id);

    IPage<OrderManagePageVo> selectPageWithCustomer(Page<OrderManagePageVo> page,
                                                    @Param("dto") OrderPageDTO dto,
                                                    @Param("userIds") List<Long> userIds,
                                                    @Param("storeIds") List<Long> storeIds,
                                                    @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);
}
