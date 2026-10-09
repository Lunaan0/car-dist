package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.MockPayoutFact;
import org.apache.ibatis.annotations.*;

@Mapper
public interface MockPayoutFactMapper extends BaseMapper<MockPayoutFact> {
    // 唯一键竞争时只保留第一份请求，随后以当前读核对不可变参数。
    @Insert("""
        INSERT INTO mock_payout_fact(channel_profile_id,request_no,provider,merchant_id_snapshot,app_id_snapshot,
          amount_cents,request_ciphertext,status,channel_transfer_no,updated_by,create_time,update_time)
        VALUES(#{channelProfileId},#{requestNo},#{provider},#{merchantIdSnapshot},#{appIdSnapshot},
          #{amountCents},#{requestCiphertext},#{status},#{channelTransferNo},#{updatedBy},#{createTime},#{updateTime})
        ON DUPLICATE KEY UPDATE id=id
        """)
    int insertIfAbsent(MockPayoutFact fact);

    @Select("SELECT * FROM mock_payout_fact WHERE channel_profile_id=#{profileId} AND request_no=#{requestNo} FOR UPDATE")
    MockPayoutFact lock(@Param("profileId") String profileId, @Param("requestNo") String requestNo);
}
