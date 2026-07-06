package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.mapper.DistChargingStationMapper;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.bean.BeanUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * <p>
 * 充电站表 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Service
@RequiredArgsConstructor
public class DistChargingStationServiceImpl extends ServiceImpl<DistChargingStationMapper, DistChargingStation> implements IDistChargingStationService {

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
        Integer pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<DistChargingStation> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DistChargingStation> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getStationName()), DistChargingStation::getStationName, pageDTO.getStationName());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStationCode()), DistChargingStation::getStationCode, pageDTO.getStationCode());
        queryWrapper.eq(DistChargingStation::getStatus, "0");
        queryWrapper.orderByDesc(DistChargingStation::getCreateTime);

        IPage<DistChargingStation> entityPage = page(page, queryWrapper);
        return entityPage.convert(this::toVo);
    }

    @Override
    public ChargingStationVo getVoById(Long id) {
        DistChargingStation entity = getById(id);
        if (entity == null) {
            throw new ServiceException("充电站不存在");
        }
        return toVo(entity);
    }

    @Override
    public void editStation(DistChargingStation station) {
        boolean success = updateById(station);
        if (!success) {
            throw new ServiceException("修改充电站失败");
        }
    }

    @Override
    public void removeStation(Long[] ids) {
        boolean success = removeByIds(Arrays.asList(ids));
        if (!success) {
            throw new ServiceException("删除充电站失败");
        }
    }

    @Override
    public ChargingStationDetailVo getStationDetail(Long stationId) {
        DistChargingStationMapper stationMapper = this.baseMapper;
        ChargingStationDetailVo vo = new ChargingStationDetailVo();

        // 1. 查站点基础信息
        DistChargingStation station = stationMapper.selectById(stationId);
        BeanUtils.copyProperties(station, vo);
        vo.setStationId(station.getId());
        vo.setStatusText(station.getStatus().equals("0") ? "可用" : "不可用");

        // 2. 计算距离（Haversine）
        // TODO: 获取用户位置
//        vo.setDistance(calcDistance(userLat, userLng, station.getLatitude(), station.getLongitude()));

        // 3. 查桩列表
        List<DistChargingPile> piles = pileMapper.selectByStationId(stationId);
        List<PileItemVo> pileItems = piles.stream().map(p -> {
            PileItemVo item = new PileItemVo();
            BeanUtils.copyProperties(p, item);
            item.setPileId(p.getId());
            item.setStatus(p.getStatus().getCode());
            item.setCurrentTypeText(p.getCurrentType());
            item.setStatusText(p.getStatus().getMessage());
            item.setStatusColor(getStatusColor(p.getStatus()));
            return item;
        }).collect(Collectors.toList());
        vo.setPileList(pileItems);

        // 4. 统计
        vo.setTotalPiles(piles.size());
        vo.setAvailablePiles((int) piles.stream().filter(p -> p.getStatus().getCode() == 0).count());
        vo.setAvailableText(vo.getAvailablePiles() + "/" + vo.getTotalPiles() + " 可用");

        // 5. 默认选中第一个可用桩（如果没有可用桩，选第一个）
        DistChargingPile selectedPile = piles.stream()
                .anyMatch(p -> p.getStatus().getCode() == 0)
                ? piles.stream().filter(p -> p.getStatus().getCode() == 0).findFirst().get()
                : piles.get(0);

        // 填充选中桩的规格和实时状态
        fillSelectedPileInfo(vo, selectedPile);

        // 6. 费用信息
        vo.setServiceFee(station.getServiceFee());
        vo.setElectricityFee(station.getElectricityFee());
        vo.setParkingFee(station.getParkingFee());
        vo.setTotalPricePerKwh(station.getServiceFee().add(station.getElectricityFee()));
        vo.setFeeUpdateTime(LocalDateTime.now());

        return vo;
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

    private void fillSelectedPileInfo(ChargingStationDetailVo vo, DistChargingPile pile) {
        vo.setPileCode(pile.getPileNo());
        vo.setChargeType(pile.getChargeType());
        vo.setChargeTypeText(pile.getChargeType());
        vo.setPowerKw(pile.getPowerKw());
        vo.setVoltageRange(pile.getVoltageMin() + "V-" + pile.getVoltageMax() + "V");
        vo.setCurrentRange("0-" + pile.getCurrentMax() + "A");
        vo.setInterfaceType(pile.getInterfaceType());

        // 查实时状态
        DistChargingPileRealtime rt = realtimeMapper.selectByPileId(pile.getId());
        if (rt != null) {
            vo.setCurrentVoltage(rt.getVoltage());
            vo.setCurrentPower(rt.getPowerKw());
            vo.setInterfaceTemp(rt.getInterfaceTemp());
            vo.setRunningDurationText(rt.getRunningDays() + "天");
            vo.setRealtimeUpdateTime(rt.getUpdateTime());
        }
    }

    private ChargingStationVo toVo(DistChargingStation entity) {
        ChargingStationVo vo = new ChargingStationVo();
        BeanUtils.copyProperties(entity, vo);
        return vo;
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