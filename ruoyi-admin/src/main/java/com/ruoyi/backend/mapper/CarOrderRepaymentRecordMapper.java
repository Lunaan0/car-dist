package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 车辆月供还款明细 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
public interface CarOrderRepaymentRecordMapper extends BaseMapper<CarOrderRepaymentRecord> {

    @Select("SELECT * FROM car_order_repayment_record WHERE id = #{id} FOR UPDATE")
    CarOrderRepaymentRecord selectByIdForUpdate(@Param("id") Long id);
}
