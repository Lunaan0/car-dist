package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DistFinanceWithdrawalMapper extends BaseMapper<DistFinanceWithdrawal> {
    /** 唯一键冲突后使用当前读取得已提交申请，避免可重复读快照返回空结果。 */
    @Select("SELECT * FROM dist_finance_withdrawal WHERE applicant_user_id = #{userId} "
        + "AND client_request_id = #{requestId} LIMIT 1 FOR UPDATE")
    DistFinanceWithdrawal selectByUserAndRequestForUpdate(@Param("userId") Long userId,
                                                           @Param("requestId") String requestId);
}
