package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistDividendBatchItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

@Mapper
public interface DistDividendBatchItemMapper extends BaseMapper<DistDividendBatchItem> {

    /** 代理端按批次实际入账时间分页，避免只按汇总项主键排序导致展示顺序失真。 */
    @Select("""
        <script>
        SELECT i.*
        FROM dist_dividend_batch_item i
        INNER JOIN dist_dividend_batch b ON b.id = i.batch_id
        WHERE i.beneficiary_user_id = #{userId}
          AND i.item_status = 'paid'
          <if test="beginTime != null">AND b.settled_time &gt;= #{beginTime}</if>
          <if test="endTimeExclusive != null">AND b.settled_time &lt; #{endTimeExclusive}</if>
        ORDER BY b.settled_time DESC, i.id DESC
        </script>
        """)
    IPage<DistDividendBatchItem> selectMyMonthlyDividendPage(
        Page<DistDividendBatchItem> page,
        @Param("userId") Long userId,
        @Param("beginTime") LocalDateTime beginTime,
        @Param("endTimeExclusive") LocalDateTime endTimeExclusive);
}
