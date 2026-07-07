package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationAdminPageDTO;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.ChargingOperatorType;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.mapper.DistChargingStationMapper;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.bean.BeanUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistChargingStationServiceImpl extends ServiceImpl<DistChargingStationMapper, DistChargingStation>
    implements IDistChargingStationService {

    private final DistChargingPileMapper pileMapper;
    private final DistChargingPileRealtimeMapper realtimeMapper;

    @Override
    public ChargingAllStatsVo allInfo() {
        ChargingAllStatsVo vo = baseMapper.selectAllStats();
        if (vo == null) {
            vo = new ChargingAllStatsVo();
            vo.setCityCount(0);
            vo.setPileCount(0);
            vo.setIs24Hour(false);
        }
        vo.setCityCountText(formatCityCount(vo.getCityCount()));
        vo.setPileCountText(formatPileCount(vo.getPileCount()));
        return vo;
    }

    @Override
    public IPage<ChargingStationVo> listPage(ChargingStationPageDTO pageDTO) {
        Integer pageNum = pageDTO.getPageNum() != null ? pageDTO.getPageNum() : 1;
        int pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<DistChargingStation> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DistChargingStation> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getStationName()),
            DistChargingStation::getStationName, pageDTO.getStationName());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStationCode()),
            DistChargingStation::getStationCode, pageDTO.getStationCode());
        queryWrapper.eq(DistChargingStation::getStatus, "0");
        queryWrapper.orderByDesc(DistChargingStation::getCreateTime);

        IPage<DistChargingStation> entityPage = page(page, queryWrapper);
        return entityPage.convert(this::toVo);
    }

    @Override
    public IPage<ChargingStationVo> listAdminPage(ChargingStationAdminPageDTO pageDTO) {
        int pageNum = pageDTO.getPageNum() != null ? pageDTO.getPageNum() : 1;
        int pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<DistChargingStation> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DistChargingStation> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getStationName()),
            DistChargingStation::getStationName, pageDTO.getStationName());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStationCode()),
            DistChargingStation::getStationCode, pageDTO.getStationCode());
        queryWrapper.eq(pageDTO.getOperatorType() != null, DistChargingStation::getOperatorType,
            pageDTO.getOperatorType() != null ? resolveOperatorType(pageDTO.getOperatorType()) : null);
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getCity()), DistChargingStation::getCity, pageDTO.getCity());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStatus()), DistChargingStation::getStatus, pageDTO.getStatus());
        queryWrapper.orderByDesc(DistChargingStation::getCreateTime);

        IPage<DistChargingStation> entityPage = page(page, queryWrapper);
        entityPage.getRecords().forEach(this::fillStationPileStats);
        return entityPage.convert(this::toVo);
    }

    @Override
    public ChargingStationVo getVoById(Long id) {
        DistChargingStation entity = getById(id);
        if (entity == null) {
            throw new ServiceException("充电站不存在");
        }
        if (!Objects.equals(entity.getStatus(), "0")) {
            throw new ServiceException("充电站已停用");
        }
        return toVo(entity);
    }

    @Override
    public DistChargingStation getAdminInfoById(Long id) {
        DistChargingStation entity = getById(id);
        if (entity == null) {
            throw new ServiceException("充电站不存在");
        }
        refreshPileStats(id);
        return getById(id);
    }

    @Override
    public void addStation(DistChargingStation station) {
        validateStation(station);
        if (StringUtils.isEmpty(station.getStatus())) {
            station.setStatus("0");
        }
        station.setTotalPiles(0);
        station.setAvailablePiles(0);
        station.setCreateBy(SecurityUtils.getUsername());
        if (!save(station)) {
            throw new ServiceException("新增充电站失败");
        }
    }

    @Override
    public void editStation(DistChargingStation station) {
        if (station.getId() == null) {
            throw new ServiceException("充电站ID不能为空");
        }
        validateStation(station);
        station.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(station)) {
            throw new ServiceException("修改充电站失败");
        }
        refreshPileStats(station.getId());
    }

    @Override
    public void removeStation(Long[] ids) {
        Long pileCount = pileMapper.selectCount(new LambdaQueryWrapper<DistChargingPile>()
            .in(DistChargingPile::getStationId, Arrays.asList(ids)));
        if (pileCount != null && pileCount > 0) {
            throw new ServiceException("请先删除充电站下的充电桩后再删除站点");
        }
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除充电站失败");
        }
    }

    @Override
    public ChargingStationDetailVo getStationDetail(Long stationId) {
        DistChargingStation station = getById(stationId);
        if (station == null) {
            throw new ServiceException("充电站不存在");
        }
        if (!Objects.equals(station.getStatus(), "0")) {
            throw new ServiceException("充电站已停用");
        }

        ChargingStationDetailVo vo = new ChargingStationDetailVo();
        BeanUtils.copyProperties(station, vo);
        vo.setStationId(station.getId());
        vo.setStatusText(Objects.equals(station.getStatus(), "0") ? "可用" : "不可用");

        List<DistChargingPile> piles = pileMapper.selectByStationId(stationId);
        List<PileItemVo> pileItems = piles.stream().map(this::toPileItem).collect(Collectors.toList());
        vo.setPileList(pileItems);
        vo.setTotalPiles(piles.size());
        vo.setAvailablePiles((int) piles.stream().filter(p -> p.getStatus() == PileStatus.AVAILABLE).count());
        vo.setAvailableText(vo.getAvailablePiles() + "/" + vo.getTotalPiles() + " 可用");

        if (!CollectionUtils.isEmpty(piles)) {
            DistChargingPile selectedPile = piles.stream()
                .filter(p -> p.getStatus() == PileStatus.AVAILABLE)
                .findFirst()
                .orElse(piles.get(0));
            fillSelectedPileInfo(vo, selectedPile);
        }

        vo.setServiceFee(station.getServiceFee());
        vo.setElectricityFee(station.getElectricityFee());
        vo.setParkingFee(station.getParkingFee());
        if (station.getServiceFee() != null && station.getElectricityFee() != null) {
            vo.setTotalPricePerKwh(station.getServiceFee().add(station.getElectricityFee()));
        }
        vo.setFeeUpdateTime(LocalDateTime.now());
        return vo;
    }

    @Override
    public void refreshPileStats(Long stationId) {
        if (stationId == null) {
            return;
        }
        DistChargingStation station = getById(stationId);
        if (station == null) {
            return;
        }
        fillStationPileStats(station);
    }

    private PileItemVo toPileItem(DistChargingPile pile) {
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

    private void fillSelectedPileInfo(ChargingStationDetailVo vo, DistChargingPile pile) {
        vo.setPileCode(pile.getPileNo());
        vo.setChargeType(pile.getChargeType());
        vo.setChargeTypeText(pile.getChargeType());
        vo.setPowerKw(pile.getPowerKw());
        vo.setVoltageRange(pile.getVoltageMin() + "V-" + pile.getVoltageMax() + "V");
        vo.setCurrentRange("0-" + pile.getCurrentMax() + "A");
        vo.setInterfaceType(pile.getInterfaceType());

        DistChargingPileRealtime realtime = realtimeMapper.selectByPileId(pile.getId());
        if (realtime != null) {
            vo.setCurrentVoltage(realtime.getVoltage());
            vo.setCurrentPower(realtime.getPowerKw());
            vo.setInterfaceTemp(realtime.getInterfaceTemp());
            vo.setRunningDurationText(realtime.getRunningDays() + "天");
            vo.setRealtimeUpdateTime(realtime.getUpdateTime());
        }
    }

    private ChargingStationVo toVo(DistChargingStation entity) {
        ChargingStationVo vo = new ChargingStationVo();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }

    private void fillStationPileStats(DistChargingStation station) {
        List<DistChargingPile> piles = pileMapper.selectByStationId(station.getId());
        station.setTotalPiles(piles.size());
        station.setAvailablePiles((int) piles.stream().filter(item -> item.getStatus() == PileStatus.AVAILABLE).count());
        updateById(station);
    }

    private void validateStation(DistChargingStation station) {
        if (StringUtils.isEmpty(station.getStationName())) {
            throw new ServiceException("充电站名称不能为空");
        }
        if (StringUtils.isEmpty(station.getStationCode())) {
            throw new ServiceException("充电站编号不能为空");
        }
        if (station.getOperatorType() == null) {
            throw new ServiceException("运营类型不能为空");
        }
        Long currentId = station.getId() == null ? -1L : station.getId();
        boolean codeExists = count(new LambdaQueryWrapper<DistChargingStation>()
            .eq(DistChargingStation::getStationCode, station.getStationCode())
            .ne(DistChargingStation::getId, currentId)) > 0;
        if (codeExists) {
            throw new ServiceException("充电站编号已存在");
        }
    }

    private ChargingOperatorType resolveOperatorType(Integer code) {
        for (ChargingOperatorType value : ChargingOperatorType.values()) {
            if (value.getCode().equals(code)) {
                return value;
            }
        }
        throw new ServiceException("运营类型不合法");
    }

    private String formatCityCount(Integer count) {
        if (count == null || count == 0) {
            return "0";
        }
        if (count >= 1000) {
            DecimalFormat df = new DecimalFormat("#,###");
            return df.format(count) + "+";
        }
        return count.toString();
    }

    private String formatPileCount(Integer count) {
        if (count == null || count == 0) {
            return "0";
        }
        if (count >= 10000) {
            int wan = count / 10000;
            return wan + "万+";
        }
        return count.toString();
    }
}
