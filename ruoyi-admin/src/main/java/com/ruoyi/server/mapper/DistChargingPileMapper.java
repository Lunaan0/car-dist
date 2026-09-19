package com.ruoyi.server.mapper;

import com.ruoyi.server.entity.domain.DistChargingPile;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.List;

/**
 * <p>
 * 充电桩表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface DistChargingPileMapper extends BaseMapper<DistChargingPile> {

    List<DistChargingPile> selectByStationId(Long stationId);
}
