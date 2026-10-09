package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

/** 通用支付交易数据访问层。 */
public interface PaymentTransactionMapper extends BaseMapper<PaymentTransaction> {
    /** 财务状态必须当前读，不能命中同一事务先前建立的 MyBatis 缓存。 */
    @Select("SELECT * FROM payment_transaction WHERE id = #{id} FOR UPDATE")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    PaymentTransaction selectByIdForUpdate(@Param("id") Long id);

    /** 在独立只读 READ COMMITTED 事务中调用；外层已持有订单锁，不再锁支付范围或相邻订单。 */
    @Select("SELECT id FROM payment_transaction FORCE INDEX (idx_payment_car_refund_gate) WHERE biz_id = #{orderId} "
        + "AND biz_type IN ('CAR_ORDER','CAR_DEPOSIT','CAR_FINAL_PAYMENT') "
        + "AND status = 'REFUNDING' ORDER BY id")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    List<Long> selectCarRefundingIds(@Param("orderId") Long orderId);

    /** 外层先持有订单行锁，归集定金/尾款与历史退款时统一按原流水 ID 加锁。 */
    @Select("SELECT * FROM payment_transaction FORCE INDEX (idx_payment_car_refund_gate) WHERE biz_id=#{orderId} "
        + "AND biz_type IN ('CAR_ORDER','CAR_DEPOSIT','CAR_FINAL_PAYMENT') ORDER BY id FOR UPDATE")
    @Options(flushCache=Options.FlushCachePolicy.TRUE,useCache=false)
    List<PaymentTransaction> selectCarPaymentsForUpdate(@Param("orderId") Long orderId);
}
