package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;

/**
 * <p>
 * 充电站表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface DistChargingStationMapper extends BaseMapper<DistChargingStation> {

    ChargingAllStatsVo selectAllStats();
}