package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistContractProviderCallbackEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 电子签供应商回调审计事件持久化。 */
@Mapper
public interface DistContractProviderCallbackEventMapper extends BaseMapper<DistContractProviderCallbackEvent> {
    @Select("SELECT * FROM dist_contract_provider_callback_event "
        + "WHERE provider_code = #{providerCode} AND message_id = #{messageId} LIMIT 1 FOR UPDATE")
    DistContractProviderCallbackEvent selectForUpdate(@Param("providerCode") String providerCode,
                                                       @Param("messageId") String messageId);
}
