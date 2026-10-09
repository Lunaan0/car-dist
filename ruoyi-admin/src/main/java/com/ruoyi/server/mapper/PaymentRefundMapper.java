package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.PaymentRefund;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 通用支付退款数据访问层。 */
public interface PaymentRefundMapper extends BaseMapper<PaymentRefund> {
    @Select("SELECT * FROM payment_refund WHERE cancellation_id=#{id} ORDER BY id FOR UPDATE")
    @Options(flushCache=Options.FlushCachePolicy.TRUE,useCache=false)
    List<PaymentRefund> selectByCancellationForUpdate(@Param("id") Long id);

}
