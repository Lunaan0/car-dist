package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.MoneyCallbackReceipt;
import org.apache.ibatis.annotations.*;

@Mapper
public interface MoneyCallbackReceiptMapper extends BaseMapper<MoneyCallbackReceipt> {
    @Select("SELECT * FROM money_callback_receipt WHERE id=#{id} FOR UPDATE")
    MoneyCallbackReceipt lock(@Param("id") Long id);
}
