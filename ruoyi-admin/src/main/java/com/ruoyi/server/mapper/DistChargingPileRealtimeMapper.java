package com.ruoyi.server.mapper;

import com.ruoyi.server.entity.domain.DistChargingPileRealtime;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * <p>
 * 充电桩实时状态表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface DistChargingPileRealtimeMapper extends BaseMapper<DistChargingPileRealtime> {

    DistChargingPileRealtime selectByPileId(Long id);
}
