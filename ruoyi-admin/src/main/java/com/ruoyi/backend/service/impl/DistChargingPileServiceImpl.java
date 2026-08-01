package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingPileAdminSaveDTO;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.enums.ChargingBillingMode;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.mapper.DistChargingStationMapper;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingPileRealtimeService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.extend.ocpp.support.OcppChargePointId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.ruoyi.backend.utils.EnumUtils.resolveEnum;

@Service
@RequiredArgsConstructor
public class DistChargingPileServiceImpl extends ServiceImpl<DistChargingPileMapper, DistChargingPile>
    implements IDistChargingPileService {

    private final DistChargingStationMapper stationMapper;
    private final IDistChargingPileRealtimeService chargingPileRealtimeService;
    private final DistChargingPileRealtimeMapper realtimeMapper;
    private final IDistChargingStationService chargingStationService;

    @Override
    public void addPile(ChargingPileAdminSaveDTO saveDTO) {
        addPile(toEntity(saveDTO));
    }

    @Override
    public void editPile(ChargingPileAdminSaveDTO saveDTO) {
        editPile(toEntity(saveDTO));
    }

    private DistChargingPile toEntity(ChargingPileAdminSaveDTO saveDTO) {
        DistChargingPile pile = new DistChargingPile();
        BeanUtils.copyProperties(saveDTO, pile);
        pile.setChargeType(resolveEnum(ChargeType.class, saveDTO.getChargeType(), "充电类型不合法"));
        pile.setCurrentType(resolveEnum(CurrentType.class, saveDTO.getCurrentType(), "电流类型不合法"));
        pile.setInterfaceType(resolveEnum(ChargingInterfaceType.class, saveDTO.getInterfaceType(), "接口标准不合法"));
        pile.setStatus(resolveEnum(PileStatus.class, saveDTO.getStatus(), "设备状态不合法"));
        return pile;
    }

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
        // 级联删除充电桩对应的实时数据记录，避免产生孤立数据
        for (Long pileId : ids) {
            DistChargingPileRealtime realtime = realtimeMapper.selectByPileId(pileId);
            if (realtime != null) {
                realtimeMapper.deleteById(realtime.getId());
            }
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
        vo.setBillingMode(station.getBillingMode() == null ? ChargingBillingMode.KWH : station.getBillingMode());
        vo.setElectricityFeeBillingMode(station.getElectricityFeeBillingMode() == null
            ? vo.getBillingMode() : station.getElectricityFeeBillingMode());
        vo.setServiceFeeBillingMode(station.getServiceFeeBillingMode() == null
            ? vo.getBillingMode() : station.getServiceFeeBillingMode());
        // billingMode 是兼容字段。当电费与服务费使用同一新模式时，应返回实际生效模式，
        // 不能继续暴露可能尚未同步的历史 billing_mode，否则 App 会把按度错误显示成按小时。
        if (Objects.equals(vo.getElectricityFeeBillingMode(), vo.getServiceFeeBillingMode())) {
            vo.setBillingMode(vo.getElectricityFeeBillingMode());
        }
        /*
         * 单位相同才允许汇总为一个单价。混合模式下 unitFee 和 pricePerKwh 均保持为空，
         * 调用方必须使用两个独立费率及其模式，避免将元/度与元/时相加后错误展示或预估。
         */
        if (Objects.equals(vo.getElectricityFeeBillingMode(), vo.getServiceFeeBillingMode())) {
            BigDecimal combinedUnitFee = defaultZero(station.getElectricityFee()).add(defaultZero(station.getServiceFee()));
            vo.setUnitFee(combinedUnitFee);
            if (vo.getElectricityFeeBillingMode() == ChargingBillingMode.KWH) {
                vo.setPricePerKwh(combinedUnitFee);
            }
        }
        // 确认页优先展示实时表遥测；尚无记录或单项尚未上报时，按产品口径回退桩档案上限/额定值，
        // 保证用户开始充电前仍能看到完整设备能力。订单运行页仍只使用订单快照展示实际充电数据。
        DistChargingPileRealtime realtime = chargingPileRealtimeService.getByPileId(pileId);
        vo.setCurrentA(realtime == null || realtime.getCurrentA() == null
            ? pile.getCurrentMax() : realtime.getCurrentA());
        vo.setVoltage(realtime == null || realtime.getVoltage() == null
            ? pile.getVoltageMax() : realtime.getVoltage());
        vo.setPowerKw(realtime == null || realtime.getPowerKw() == null
            ? pile.getPowerKw() : realtime.getPowerKw());
        if (realtime != null) {
            // 温度和累计运行时长没有可靠的桩档案静态值，只返回所选桩实际上报的数据。
            vo.setInterfaceTemp(realtime.getInterfaceTemp());
            vo.setRunningDays(realtime.getRunningDays());
            vo.setRealtimeUpdateTime(realtime.getUpdateTime());
        }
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
        if (!OcppChargePointId.isValid(pile.getOcppChargePointId())) {
            throw new ServiceException("OCPP设备标识格式不正确");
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
        boolean ocppChargePointIdExists = count(new LambdaQueryWrapper<DistChargingPile>()
            .eq(DistChargingPile::getOcppChargePointId, pile.getOcppChargePointId())
            .ne(DistChargingPile::getId, currentId)) > 0;
        if (ocppChargePointIdExists) {
            throw new ServiceException("OCPP设备标识已被其他充电桩使用");
        }
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private PileItemVo toVo(DistChargingPile pile) {
        PileItemVo item = new PileItemVo();
        item.setPileId(pile.getId());
        item.setStationId(pile.getStationId());
        item.setPileNo(pile.getPileNo());
        item.setOcppChargePointId(pile.getOcppChargePointId());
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
