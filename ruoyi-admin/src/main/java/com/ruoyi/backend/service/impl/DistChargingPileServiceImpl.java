package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.mapper.DistChargingStationMapper;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistChargingPileServiceImpl extends ServiceImpl<DistChargingPileMapper, DistChargingPile> implements IDistChargingPileService {

    private final DistChargingStationMapper stationMapper;
    private final DistChargingPileRealtimeMapper realtimeMapper;

    @Override
    public List<PileItemVo> listByStationId(Long stationId) {
        List<DistChargingPile> piles = baseMapper.selectByStationId(stationId);
        return piles.stream().map(this::toVo).collect(Collectors.toList());
    }

    @Override
    public void editPile(DistChargingPile pile) {
        boolean success = updateById(pile);
        if (!success) {
            throw new ServiceException("充电桩修改失败");
        }
    }

    @Override
    public void removePile(Long[] ids) {
        boolean success = removeByIds(Arrays.asList(ids));
        if (!success) {
            throw new ServiceException("充电桩删除失败");
        }
    }

    @Override
    public PileItemVo getInfoById(Long id) {
        DistChargingPile pile = getById(id);
        if (pile == null) {
            throw new ServiceException("充电桩不存在");
        }
        return toVo(pile);
    }

    @Override
    public ChargingConfirmVo getConfirmInfo(Long pileId) {
        // 1. 查桩
        DistChargingPile pile = getById(pileId);
        if (pile == null) {
            throw new ServiceException("充电桩不存在");
        }

        // 2. 查站点
        DistChargingStation station = stationMapper.selectById(pile.getStationId());
        if (station == null) {
            throw new ServiceException("充电站不存在");
        }

        // 3. 查实时状态
//        DistChargingPileRealtime rt = realtimeMapper.selectByPileId(pileId);

        // 4. 组装 VO
        ChargingConfirmVo vo = new ChargingConfirmVo();
        vo.setPileId(pile.getId());
        vo.setPileNo(pile.getPileNo());
        PileStatus status = pile.getStatus();
        if (status != null) {
            vo.setStatus(status.getCode());
            vo.setStatusText(status.getMessage());
        }
        vo.setStationName(station.getStationName());
        vo.setBusinessHours(station.getBusinessHours());
        vo.setPricePerKwh(station.getElectricityFee().add(station.getServiceFee()));
        // 这里实时状态后续实现
//        if (rt != null) {
//            vo.setCurrentA(rt.getCurrentA());
//            vo.setVoltage(rt.getVoltage());
//            vo.setPowerKw(rt.getPowerKw());
//        }
        vo.setCurrentA(pile.getCurrentMax());
        vo.setVoltage(pile.getVoltageMin());
        vo.setPowerKw(pile.getPowerKw());
        return vo;
    }

    private PileItemVo toVo(DistChargingPile p) {
        PileItemVo item = new PileItemVo();
        item.setPileId(p.getId());
        item.setPileNo(p.getPileNo());
        item.setPileName(p.getPileName());
        item.setChargeType(!p.getChargeType()? 0 : 1);
        item.setChargeTypeText(p.getChargeType()? "慢充" : "快充");
        item.setCurrentType(p.getCurrentType() ? 1 : 0);
        item.setCurrentTypeText(p.getCurrentType() ? "直流" : "交流");
        item.setInterfaceType(p.getInterfaceType());
        item.setPowerKw(p.getPowerKw());
        PileStatus status = p.getStatus();
        if (status != null) {
            item.setStatus(status.getCode());
            item.setStatusText(status.getMessage());
            item.setStatusColor(getStatusColor(status));
        }
        return item;
    }

    private String getStatusColor(PileStatus status) {
        return switch (status) {
            case AVAILABLE -> "green";
            case OCCUPIED -> "orange";
            case FAULT -> "red";
            case MAINTENANCE -> "gray";
            default -> "gray";
        };
    }
}