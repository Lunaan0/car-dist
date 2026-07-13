package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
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

    IPage<AppChargingOrderHistoryVO> selectAppHistoryPage(Page<AppChargingOrderHistoryVO> page,
                                                          @Param("userId") Long userId);

    AppChargingOrderDetailVO selectAppDetail(@Param("orderId") Long orderId,
                                             @Param("userId") Long userId);
}
