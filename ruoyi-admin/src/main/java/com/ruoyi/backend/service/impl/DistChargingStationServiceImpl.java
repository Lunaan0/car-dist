package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationAdminPageDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminSaveDTO;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.ChargingOperatorType;
import com.ruoyi.backend.enums.ChargingBillingMode;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.mapper.DistChargingStationMapper;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.bean.BeanUtils;
import com.ruoyi.extend.entity.vo.GaodeIpLocationVo;
import com.ruoyi.extend.service.MapService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.ruoyi.backend.utils.EnumUtils.resolveEnum;

@Service
@RequiredArgsConstructor
public class DistChargingStationServiceImpl extends ServiceImpl<DistChargingStationMapper, DistChargingStation>
    implements IDistChargingStationService {

    private static final double EARTH_RADIUS_KM = 6371.0088D;

    private final DistChargingPileMapper pileMapper;
    private final DistChargingPileRealtimeMapper realtimeMapper;

    @Resource(name = "gaodeMapService")
    private MapService gaodeMapService;

    @Override
    public void addStation(ChargingStationAdminSaveDTO saveDTO) {
        addStation(toEntity(saveDTO));
    }

    @Override
    public void editStation(ChargingStationAdminSaveDTO saveDTO) {
        editStation(toEntity(saveDTO));
    }

    private DistChargingStation toEntity(ChargingStationAdminSaveDTO saveDTO) {
        DistChargingStation station = new DistChargingStation();
        BeanUtils.copyProperties(saveDTO, station);
        station.setOperatorType(resolveEnum(ChargingOperatorType.class, saveDTO.getOperatorType(), "运营类型不合法"));
        station.setBillingMode(saveDTO.getBillingMode() == null ? ChargingBillingMode.KWH
            : resolveEnum(ChargingBillingMode.class, saveDTO.getBillingMode(), "计费模式不合法"));
        station.setElectricityFeeBillingMode(resolveBillingMode(saveDTO.getElectricityFeeBillingMode() == null
            ? station.getBillingMode()
            : resolveEnum(ChargingBillingMode.class, saveDTO.getElectricityFeeBillingMode(), "电费计费方式不合法")));
        station.setServiceFeeBillingMode(resolveBillingMode(saveDTO.getServiceFeeBillingMode() == null
            ? station.getBillingMode()
            : resolveEnum(ChargingBillingMode.class, saveDTO.getServiceFeeBillingMode(), "服务费计费方式不合法")));
        return station;
    }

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
        Integer pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
        Page<DistChargingStation> page = new Page<>(pageNum, pageSize);

        IPage<DistChargingStation> entityPage = page(page, buildAppStationQueryWrapper(pageDTO, true));
        if (entityPage.getRecords().isEmpty() && StringUtils.isNotEmpty(pageDTO.getCity())) {
            entityPage = page(new Page<>(pageNum, pageSize), buildAppStationQueryWrapper(pageDTO, false));
        }
        IPage<ChargingStationVo> voPage = entityPage.convert(this::toVo);
        fillIpStraightDistance(voPage.getRecords(), pageDTO.getClientIp());
        return voPage;
    }

    /**
     * 构建 App 充电站列表查询条件。
     *
     * <p>App 首页通常会把高德 IP 定位得到的城市传进来做“附近城市”筛选。但项目当前只覆盖部分城市，
     * 例如用户定位在南昌市，而库里只有广州、常州站点时，严格按城市筛选会让首页完全没有站点。
     * 因此列表查询先按城市查；如果当前城市没有启用站点，再用同一套关键词/状态条件降级查询全量
     * 启用站点。这样既优先展示本城站点，也兼容尚未覆盖用户所在城市的场景。</p>
     */
    private LambdaQueryWrapper<DistChargingStation> buildAppStationQueryWrapper(
            ChargingStationPageDTO pageDTO, boolean includeCity) {
        LambdaQueryWrapper<DistChargingStation> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.and(StringUtils.isNotEmpty(pageDTO.getStationName()), keywordQuery ->
            // App 搜索框只传一个关键词；将站点名称与省、市、区组成同一个 OR 分组，
            // 才能保证后续的城市定位、站点状态等条件仍然作为整体的 AND 过滤条件生效。
            keywordQuery.like(DistChargingStation::getStationName, pageDTO.getStationName())
                .or()
                .like(DistChargingStation::getProvince, pageDTO.getStationName())
                .or()
                .like(DistChargingStation::getCity, pageDTO.getStationName())
                .or()
                .like(DistChargingStation::getDistrict, pageDTO.getStationName()));
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStationCode()),
            DistChargingStation::getStationCode, pageDTO.getStationCode());
        queryWrapper.like(includeCity && StringUtils.isNotEmpty(pageDTO.getCity()),
            DistChargingStation::getCity, pageDTO.getCity());
        queryWrapper.eq(DistChargingStation::getStatus, "0");
        queryWrapper.orderByDesc(DistChargingStation::getCreateTime);
        return queryWrapper;
    }

    @Override
    public IPage<ChargingStationVo> listAdminPage(ChargingStationAdminPageDTO pageDTO) {
        int pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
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
    public ChargingStationVo getAdminInfoById(Long id) {
        DistChargingStation entity = getById(id);
        if (entity == null) {
            throw new ServiceException("充电站不存在");
        }
        refreshPileStats(id);
        return toVo(getById(id));
    }

    @Override
    public void addStation(DistChargingStation station) {
        validateStation(station);
        if (StringUtils.isEmpty(station.getStatus())) {
            station.setStatus("0");
        }
        if (station.getBillingMode() == null) {
            station.setBillingMode(ChargingBillingMode.KWH);
        }
        if (station.getElectricityFeeBillingMode() == null) {
            station.setElectricityFeeBillingMode(resolveBillingMode(station.getBillingMode()));
        }
        if (station.getServiceFeeBillingMode() == null) {
            station.setServiceFeeBillingMode(resolveBillingMode(station.getBillingMode()));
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
        vo.setBillingMode(resolveBillingMode(station.getBillingMode()));
        vo.setElectricityFeeBillingMode(resolveStationBillingMode(station.getElectricityFeeBillingMode(), station.getBillingMode()));
        vo.setServiceFeeBillingMode(resolveStationBillingMode(station.getServiceFeeBillingMode(), station.getBillingMode()));
        // 两项费用只有采用相同计费单位时才能相加；混合模式必须由前端分别展示，
        // 不能把“元/度”和“元/时”伪装成一个合计单价。
        if (Objects.equals(vo.getElectricityFeeBillingMode(), vo.getServiceFeeBillingMode())
            && station.getServiceFee() != null && station.getElectricityFee() != null) {
            vo.setTotalUnitFee(station.getServiceFee().add(station.getElectricityFee()));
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
        vo.setBillingMode(resolveBillingMode(entity.getBillingMode()));
        vo.setElectricityFeeBillingMode(resolveStationBillingMode(entity.getElectricityFeeBillingMode(), entity.getBillingMode()));
        vo.setServiceFeeBillingMode(resolveStationBillingMode(entity.getServiceFeeBillingMode(), entity.getBillingMode()));
        return vo;
    }

    /** 兼容旧站点缺少模式字段的情况，沿用原有按度计费口径。 */
    private ChargingBillingMode resolveBillingMode(ChargingBillingMode billingMode) {
        return billingMode == null ? ChargingBillingMode.KWH : billingMode;
    }

    /**
     * 新列为空只会出现在迁移前的旧站点。此时继承历史统一模式，避免管理端回显或 App 展示改变既有收费口径。
     */
    private ChargingBillingMode resolveStationBillingMode(ChargingBillingMode independentMode,
                                                           ChargingBillingMode legacyMode) {
        return independentMode == null ? resolveBillingMode(legacyMode) : independentMode;
    }

    /**
     * 给 App 充电站列表填充“当前 IP 到站点”的直线距离。
     *
     * <p>高德 IP 定位返回的是一个矩形范围，而不是精确经纬度。为了满足列表展示附近距离的诉求，
     * 这里取矩形左下角和右上角的中心点作为当前 IP 的近似坐标，再用 Haversine 公式计算球面直线
     * 距离。该距离只用于列表参考展示，不作为精确导航里程；真实驾车/步行距离应继续使用地图路线
     * 或高德距离测量接口。</p>
     */
    private void fillIpStraightDistance(List<ChargingStationVo> stationList, String clientIp) {
        if (CollectionUtils.isEmpty(stationList)) {
            return;
        }
        GeoPoint clientPoint = resolveClientIpPoint(clientIp);
        if (clientPoint == null) {
            return;
        }
        for (ChargingStationVo station : stationList) {
            station.setIpDistance(calculateStraightDistanceKm(
                clientPoint,
                station.getLongitude(),
                station.getLatitude()));
        }
    }

    /**
     * 解析当前 IP 的近似坐标。
     *
     * <p>定位接口不可用、Key 配置异常、内网 IP 无法定位或高德未返回 rectangle 时，都不应该影响列表
     * 主数据返回。因此这里吞掉地图定位异常并返回 null，调用方会保持距离字段为空。</p>
     */
    private GeoPoint resolveClientIpPoint(String clientIp) {
        try {
            GaodeIpLocationVo locationVo = gaodeMapService.ipLocation(clientIp);
            if (locationVo == null || StringUtils.isBlank(locationVo.getRectangle())) {
                return null;
            }
            return parseRectangleCenter(locationVo.getRectangle());
        } catch (RuntimeException exception) {
            return null;
        }
    }

    /**
     * 将高德 IP 定位的矩形范围解析为中心点。
     *
     * <p>rectangle 格式通常是“左下角经度,左下角纬度;右上角经度,右上角纬度”。高德对无法定位的 IP
     * 可能返回空字符串或非标准内容，解析失败时返回 null，避免列表接口因为定位精度问题失败。</p>
     */
    private GeoPoint parseRectangleCenter(String rectangle) {
        String[] corners = StringUtils.trim(rectangle).split(";");
        if (corners.length != 2) {
            return null;
        }
        GeoPoint leftBottom = parseGeoPoint(corners[0]);
        GeoPoint rightTop = parseGeoPoint(corners[1]);
        if (leftBottom == null || rightTop == null) {
            return null;
        }
        return new GeoPoint(
            (leftBottom.longitude() + rightTop.longitude()) / 2D,
            (leftBottom.latitude() + rightTop.latitude()) / 2D);
    }

    private GeoPoint parseGeoPoint(String rawPoint) {
        if (StringUtils.isBlank(rawPoint)) {
            return null;
        }
        String[] coordinateValues = StringUtils.trim(rawPoint).split(",");
        if (coordinateValues.length != 2) {
            return null;
        }
        try {
            return new GeoPoint(
                Double.parseDouble(StringUtils.trim(coordinateValues[0])),
                Double.parseDouble(StringUtils.trim(coordinateValues[1])));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * 计算两个经纬度点之间的球面直线距离，单位 km。
     */
    private BigDecimal calculateStraightDistanceKm(GeoPoint from, BigDecimal toLongitude, BigDecimal toLatitude) {
        if (from == null || toLongitude == null || toLatitude == null) {
            return null;
        }
        double toLng = toLongitude.doubleValue();
        double toLat = toLatitude.doubleValue();
        double latDistance = Math.toRadians(toLat - from.latitude());
        double lngDistance = Math.toRadians(toLng - from.longitude());
        double fromLat = Math.toRadians(from.latitude());
        double stationLat = Math.toRadians(toLat);
        double haversine = Math.sin(latDistance / 2D) * Math.sin(latDistance / 2D)
            + Math.cos(fromLat) * Math.cos(stationLat)
            * Math.sin(lngDistance / 2D) * Math.sin(lngDistance / 2D);
        double distance = 2D * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(haversine), Math.sqrt(1D - haversine));
        return BigDecimal.valueOf(distance).setScale(3, RoundingMode.HALF_UP);
    }

    private record GeoPoint(double longitude, double latitude) {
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
