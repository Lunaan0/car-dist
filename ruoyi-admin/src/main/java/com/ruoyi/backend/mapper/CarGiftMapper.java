package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.CarGift;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 礼品库持久化访问。 */
public interface CarGiftMapper extends BaseMapper<CarGift> {

    /** 锁定礼品行，使停用、删除与订单礼品新增串行化。 */
    @Select("SELECT * FROM car_gift WHERE id = #{id} FOR UPDATE")
    CarGift selectByIdForUpdate(@Param("id") Long id);
}
