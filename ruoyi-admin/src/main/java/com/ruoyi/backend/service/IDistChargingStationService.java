package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationAdminPageDTO;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;

/**
 * <p>
 * 充电站表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface IDistChargingStationService extends IService<DistChargingStation> {

    ChargingAllStatsVo allInfo();

    IPage<ChargingStationVo> listPage(ChargingStationPageDTO pageDTO);

    IPage<ChargingStationVo> listAdminPage(ChargingStationAdminPageDTO pageDTO);

    ChargingStationVo getVoById(Long id);

    DistChargingStation getAdminInfoById(Long id);

    void addStation(DistChargingStation station);

    void editStation(DistChargingStation station);

    void removeStation(Long[] ids);

    ChargingStationDetailVo getStationDetail(Long id);

    void refreshPileStats(Long stationId);
}
