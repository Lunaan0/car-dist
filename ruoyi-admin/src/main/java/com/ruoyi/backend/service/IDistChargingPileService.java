package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;

import java.util.List;

public interface IDistChargingPileService extends IService<DistChargingPile> {

    List<PileItemVo> listByStationId(Long stationId);

    void addPile(DistChargingPile pile);

    void editPile(DistChargingPile pile);

    void removePile(Long[] ids);

    PileItemVo getInfoById(Long id);

    ChargingConfirmVo getConfirmInfo(Long pileId);
}
