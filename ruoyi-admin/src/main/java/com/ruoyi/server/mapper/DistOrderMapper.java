package com.ruoyi.server.mapper;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Options;
import com.ruoyi.server.entity.dto.OrderPageDTO;
import com.ruoyi.server.entity.vo.OrderManagePageVo;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;

import java.util.List;

public interface DistOrderMapper extends BaseMapper<CarOrder> {
    /** 渠道退款前只读取交付事实，不依赖其他业务字段；关闭缓存以复核当前状态。 */
    @org.apache.ibatis.annotations.Select("SELECT id,order_status,delivered_time FROM car_order WHERE id=#{id}")
    @org.apache.ibatis.annotations.Options(flushCache=org.apache.ibatis.annotations.Options.FlushCachePolicy.TRUE,useCache=false)
    CarOrder selectRefundDeliveryState(@org.apache.ibatis.annotations.Param("id") Long id);

    /** 取消、退款和交付共用订单行锁；重复读取也必须重新取得最新已提交事实。 */
    @Select("SELECT * FROM car_order WHERE id = #{id} FOR UPDATE")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    CarOrder selectByIdForUpdate(@Param("id") Long id);

    IPage<OrderManagePageVo> selectPageWithCustomer(Page<OrderManagePageVo> page,
                                                    @Param("dto") OrderPageDTO dto,
                                                    @Param("userIds") List<Long> userIds,
                                                    @Param("storeIds") List<Long> storeIds,
                                                    @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);
}
