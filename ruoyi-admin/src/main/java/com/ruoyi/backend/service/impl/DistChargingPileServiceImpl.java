package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingStationMapper;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistChargingPileServiceImpl extends ServiceImpl<DistChargingPileMapper, DistChargingPile>
    implements IDistChargingPileService {

    private final DistChargingStationMapper stationMapper;
    private final IDistChargingStationService chargingStationService;

    @Override
    public List<PileItemVo> listByStationId(Long stationId) {
        List<DistChargingPile> piles = baseMapper.selectByStationId(stationId);
        return piles.stream().map(this::toVo).collect(Collectors.toList());
    }

    @Override
    public void addPile(DistChargingPile pile) {
        validatePile(pile);
        if (pile.getStatus() == null) {
            pile.setStatus(PileStatus.AVAILABLE);
        }
        if (pile.getSortOrder() == null) {
            pile.setSortOrder(0);
        }
        pile.setCreateBy(SecurityUtils.getUsername());
        if (!save(pile)) {
            throw new ServiceException("新增充电桩失败");
        }
        chargingStationService.refreshPileStats(pile.getStationId());
    }

    @Override
    public void editPile(DistChargingPile pile) {
        if (pile.getId() == null) {
            throw new ServiceException("充电桩ID不能为空");
        }
        validatePile(pile);
        pile.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(pile)) {
            throw new ServiceException("修改充电桩失败");
        }
        chargingStationService.refreshPileStats(pile.getStationId());
    }

    @Override
    public void removePile(Long[] ids) {
        List<DistChargingPile> piles = listByIds(Arrays.asList(ids));
        if (piles.isEmpty()) {
            return;
        }
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除充电桩失败");
        }
        piles.stream().map(DistChargingPile::getStationId).filter(Objects::nonNull).distinct()
            .forEach(chargingStationService::refreshPileStats);
    }

    @Override
    public PileItemVo getInfoById(Long id) {
        DistChargingPile pile = getById(id);
        if (pile == null) {
            throw new ServiceException("充电桩不存在");
        }
        ensureStationAvailable(pile.getStationId());
        return toVo(pile);
    }

    @Override
    public ChargingConfirmVo getConfirmInfo(Long pileId) {
        DistChargingPile pile = getById(pileId);
        if (pile == null) {
            throw new ServiceException("充电桩不存在");
        }

        DistChargingStation station = stationMapper.selectById(pile.getStationId());
        if (station == null) {
            throw new ServiceException("充电站不存在");
        }
        if (!Objects.equals(station.getStatus(), "0")) {
            throw new ServiceException("充电站已停用");
        }

        ChargingConfirmVo vo = new ChargingConfirmVo();
        vo.setStationId(station.getId());
        vo.setPileId(pile.getId());
        vo.setPileNo(pile.getPileNo());
        if (pile.getStatus() != null) {
            vo.setStatus(pile.getStatus().getCode());
            vo.setStatusText(pile.getStatus().getMessage());
        }
        vo.setStationName(station.getStationName());
        vo.setBusinessHours(station.getBusinessHours());
        if (station.getElectricityFee() != null && station.getServiceFee() != null) {
            vo.setPricePerKwh(station.getElectricityFee().add(station.getServiceFee()));
        }
        vo.setCurrentA(pile.getCurrentMax());
        vo.setVoltage(pile.getVoltageMin());
        vo.setPowerKw(pile.getPowerKw());
        return vo;
    }

    private void validatePile(DistChargingPile pile) {
        if (pile.getStationId() == null) {
            throw new ServiceException("所属充电站不能为空");
        }
        if (stationMapper.selectById(pile.getStationId()) == null) {
            throw new ServiceException("所属充电站不存在");
        }
        if (pile.getPileNo() == null || pile.getPileNo().trim().isEmpty()) {
            throw new ServiceException("充电桩编号不能为空");
        }
        if (pile.getChargeType() == null) {
            throw new ServiceException("充电类型不能为空");
        }
        if (pile.getCurrentType() == null) {
            throw new ServiceException("电流类型不能为空");
        }
        if (pile.getInterfaceType() == null) {
            throw new ServiceException("接口标准不能为空");
        }
        Long currentId = pile.getId() == null ? -1L : pile.getId();
        boolean pileNoExists = count(new LambdaQueryWrapper<DistChargingPile>()
            .eq(DistChargingPile::getStationId, pile.getStationId())
            .eq(DistChargingPile::getPileNo, pile.getPileNo())
            .ne(DistChargingPile::getId, currentId)) > 0;
        if (pileNoExists) {
            throw new ServiceException("同一站点下充电桩编号已存在");
        }
    }

    private PileItemVo toVo(DistChargingPile pile) {
        PileItemVo item = new PileItemVo();
        item.setPileId(pile.getId());
        item.setStationId(pile.getStationId());
        item.setPileNo(pile.getPileNo());
        item.setPileName(pile.getPileName());
        item.setChargeType(pile.getChargeType() == null ? null : pile.getChargeType().getCode());
        item.setCurrentType(pile.getCurrentType() == null ? null : pile.getCurrentType().getCode());
        item.setInterfaceTypeCode(pile.getInterfaceType() == null ? null : pile.getInterfaceType().getCode());
        item.setChargeTypeText(pile.getChargeType());
        item.setCurrentTypeText(pile.getCurrentType());
        item.setInterfaceType(pile.getInterfaceType());
        item.setPowerKw(pile.getPowerKw());
        item.setVoltageMin(pile.getVoltageMin());
        item.setVoltageMax(pile.getVoltageMax());
        item.setCurrentMax(pile.getCurrentMax());
        item.setSortOrder(pile.getSortOrder());
        if (pile.getStatus() != null) {
            item.setStatus(pile.getStatus().getCode());
            item.setStatusText(pile.getStatus().getMessage());
            item.setStatusColor(getStatusColor(pile.getStatus()));
        }
        return item;
    }

    private String getStatusColor(PileStatus status) {
        return switch (status) {
            case AVAILABLE -> "green";
            case OCCUPIED -> "orange";
            case FAULT -> "red";
            case MAINTENANCE -> "gray";
        };
    }

    private void ensureStationAvailable(Long stationId) {
        DistChargingStation station = stationMapper.selectById(stationId);
        if (station == null) {
            throw new ServiceException("充电站不存在");
        }
        if (!Objects.equals(station.getStatus(), "0")) {
            throw new ServiceException("充电站已停用");
        }
    }
}
