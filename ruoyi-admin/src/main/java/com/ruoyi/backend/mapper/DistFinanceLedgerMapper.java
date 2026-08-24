package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.vo.AppFinanceDetailSummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DistFinanceLedgerMapper extends BaseMapper<DistFinanceLedger> {

    /** 提现创建事务内锁定本人推荐收益台账，余额由分配明细再次扣减。 */
    @Select("""
        SELECT * FROM dist_finance_ledger
        WHERE beneficiary_user_id = #{beneficiaryUserId}
          AND source_type = 'referral_income'
          AND ledger_status IN ('available', 'settled', 'withdrawing')
          AND amount_cents > 0
        ORDER BY available_time ASC, id ASC
        FOR UPDATE
        """)
    List<DistFinanceLedger> selectReferralWithdrawableForUpdate(
        @Param("beneficiaryUserId") Long beneficiaryUserId);

    /**
     * 在数据库内计算门店收益明细的完整筛选结果汇总，避免客户端只能统计已加载的分页记录。
     */
    @Select("""
        <script>
        SELECT
            COALESCE(SUM(CASE WHEN amount_cents &gt; 0 THEN amount_cents ELSE 0 END), 0) AS totalIncomeCents,
            COALESCE(SUM(CASE WHEN amount_cents &lt; 0 THEN -amount_cents ELSE 0 END), 0) AS totalExpenseCents
        FROM dist_finance_ledger
        <where>
            store_id = #{storeId}
            AND beneficiary_user_id = #{beneficiaryUserId}
            AND ledger_status != 'reversed'
            AND occurred_time &gt;= #{beginTime}
            AND occurred_time &lt; #{endTimeExclusive}
            <choose>
                <when test="tab == 'income'">AND amount_cents &gt; 0</when>
                <when test="tab == 'expense'">AND amount_cents &lt; 0</when>
                <when test="tab == 'settled'">AND ledger_status IN ('settled', 'withdrawing', 'withdrawn')</when>
                <when test="tab == 'pending'">AND ledger_status IN ('pending', 'settling')</when>
            </choose>
            <choose>
                <when test="type == 'order'">AND ledger_type = 'delivery_service_fee'</when>
                <when test="type == 'commission'">AND ledger_type = 'commission'</when>
                <when test="type == 'other'">AND (ledger_type NOT IN ('commission', 'delivery_service_fee') OR ledger_type IS NULL)</when>
            </choose>
        </where>
        </script>
        """)
    AppFinanceDetailSummaryVO selectAppDetailSummary(
        @Param("storeId") Long storeId,
        @Param("beneficiaryUserId") Long beneficiaryUserId,
        @Param("beginTime") java.time.LocalDateTime beginTime,
        @Param("endTimeExclusive") java.time.LocalDateTime endTimeExclusive,
        @Param("tab") String tab,
        @Param("type") String type);
}
