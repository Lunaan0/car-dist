package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.DistAccessory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * <p>
 * 配件商品表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface DistAccessoryMapper extends BaseMapper<DistAccessory> {

    /**
     * 结算时按商品主键和可售库存条件原子扣减库存。
     * 返回 0 代表商品已下架或并发结算后库存不足，调用方必须终止整笔订单。
     */
    @Update("UPDATE dist_accessory SET stock = stock - #{quantity} "
            + "WHERE id = #{productId} AND status = '0' AND stock >= #{quantity}")
    int decreaseStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    /** 待付款订单取消后归还结算时锁定的库存；商品下架不影响历史订单的库存回滚。 */
    @Update("UPDATE dist_accessory SET stock = stock + #{quantity} WHERE id = #{productId}")
    int increaseStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

}
