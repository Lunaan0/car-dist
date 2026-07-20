package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 充电订单表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface DistChargingOrderMapper extends BaseMapper<DistChargingOrder> {

    /**
     * 以用户行锁串行化同一用户的创建充电订单请求。
     * 仅靠充电桩状态只能避免同一桩重复占用，不能避免同一用户并发占用不同充电桩。
     */
    @Select("SELECT id FROM dist_user WHERE id = #{userId} FOR UPDATE")
    Long lockUserForCharging(@Param("userId") Long userId);

    IPage<AppChargingOrderHistoryVO> selectAppHistoryPage(Page<AppChargingOrderHistoryVO> page,
                                                          @Param("userId") Long userId);

    AppChargingOrderDetailVO selectAppDetail(@Param("orderId") Long orderId,
                                             @Param("userId") Long userId);
}
