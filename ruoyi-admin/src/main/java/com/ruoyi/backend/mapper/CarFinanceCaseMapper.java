package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface CarFinanceCaseMapper extends BaseMapper<CarFinanceCase> {

    /**
     * 锁定金融档案父记录。资料补录、资料核验和提交审批共用该行锁，避免审批校验完成后又并发插入待核验资料。
     */
    @Select("SELECT id FROM car_finance_case WHERE id = #{id} FOR UPDATE")
    Long lockById(@Param("id") Long id);

    /** 人工还款操作在锁定具体期次后再锁金融档案，收款方修改会在该父记录上与其串行。 */
    @Select("SELECT id FROM car_finance_case WHERE order_id = #{orderId} FOR UPDATE")
    Long lockByOrderId(@Param("orderId") Long orderId);
}
