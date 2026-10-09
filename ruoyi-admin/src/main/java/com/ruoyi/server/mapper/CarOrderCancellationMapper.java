package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.CarOrderCancellation;
import org.apache.ibatis.annotations.*;

public interface CarOrderCancellationMapper extends BaseMapper<CarOrderCancellation> {
    @Select("SELECT * FROM car_order_cancellation WHERE order_id=#{orderId} FOR UPDATE")
    @Options(flushCache=Options.FlushCachePolicy.TRUE,useCache=false)
    CarOrderCancellation selectByOrderForUpdate(@Param("orderId") Long orderId);
}
