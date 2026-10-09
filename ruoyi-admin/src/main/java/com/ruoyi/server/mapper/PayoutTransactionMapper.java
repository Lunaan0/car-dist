package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PayoutTransactionMapper extends BaseMapper<PayoutTransaction> {
    @org.apache.ibatis.annotations.Select("SELECT * FROM payout_transaction WHERE withdrawal_id = #{id} FOR UPDATE")
    PayoutTransaction selectByWithdrawalForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);
}
