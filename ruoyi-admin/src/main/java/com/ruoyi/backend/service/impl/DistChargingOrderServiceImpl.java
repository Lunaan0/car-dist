package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.domain.DistChargingOrderSnapshot;
import com.ruoyi.backend.entity.dto.ChargingOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderCreateVO;
import com.ruoyi.backend.entity.dto.ChargingOrderReviewDTO;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PayStatus;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.enums.ChargingBillingMode;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.backend.service.DistChargingOrderSnapshotService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.extend.ocpp.service.OcppSimulatorLauncher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;

/**
 * <p>
 * 充电订单表 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Service
@RequiredArgsConstructor
public class DistChargingOrderServiceImpl extends ServiceImpl<DistChargingOrderMapper, DistChargingOrder> implements IDistChargingOrderService {

    private final IDistChargingPileService chargingPileService;
    private final IDistChargingStationService chargingStationService;
    private final DistChargingOrderSnapshotService chargingOrderSnapshotService;
    private final OcppSimulatorLauncher ocppSimulatorLauncher;

    @Override
    public IPage<AppChargingOrderHistoryVO> listAppHistory(Long userId, Integer pageNum, Integer pageSize) {
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 10, 100);
        Page<AppChargingOrderHistoryVO> page = new Page<>(current, size);
        if (userId == null) {
            return page;
        }
        return baseMapper.selectAppHistoryPage(page, userId);
    }

    @Override
    public AppChargingOrderDetailVO getAppDetail(Long userId, Long orderId) {
        if (userId == null) {
            throw new ServiceException("请先登录后再查询充电订单详情");
        }
        if (orderId == null) {
            throw new ServiceException("充电订单ID不能为空");
        }
        AppChargingOrderDetailVO detail = baseMapper.selectAppDetail(orderId, userId);
        if (detail == null) {
            throw new ServiceException("充电订单不存在或无权查看");
        }
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppChargingOrderCreateVO createAppOrder(Long userId, ChargingOrderCreateDTO dto) {
        if (userId == null) {
            throw new ServiceException("请先登录后再发起充电");
        }

        // 先锁定用户，再查询其进行中订单，保证并发重试不会占用多台充电桩。
        if (baseMapper.lockUserForCharging(userId) == null) {
            throw new ServiceException("当前用户不存在，无法创建充电订单");
        }
        DistChargingOrder activeOrder = getOne(new LambdaQueryWrapper<DistChargingOrder>()
            .eq(DistChargingOrder::getUserId, userId)
            .eq(DistChargingOrder::getOrderStatus, OrderStatus.CHARGING)
            .orderByDesc(DistChargingOrder::getId)
            .last("LIMIT 1"), false);
        if (activeOrder != null) {
            // 网络超时重试时返回原订单，调用方可继续进入充电详情而不是误判为下单失败。
            DistChargingPile activePile = chargingPileService.getById(activeOrder.getPileId());
            if (activePile != null) {
                // 本地模拟进程可能因后端重启而中断；重复点击返回原订单时允许按订单级锁安全恢复模拟。
                ocppSimulatorLauncher.launchAfterOrderCommitted(activeOrder.getId(), activePile.getPileNo());
            }
            return toCreateResult(activeOrder);
        }

        DistChargingStation station = chargingStationService.getById(dto.getStationId());
        if (station == null || !"0".equals(station.getStatus())) {
            throw new ServiceException("充电站不存在或已停用");
        }
        DistChargingPile pile = chargingPileService.getById(dto.getPileId());
        if (pile == null || !dto.getStationId().equals(pile.getStationId())) {
            throw new ServiceException("充电桩不存在或不属于所选充电站");
        }

        // 以“当前仍可用”为条件原子占桩，避免两个用户同时点击时都创建成功。
        boolean occupied = chargingPileService.update(new LambdaUpdateWrapper<DistChargingPile>()
            .eq(DistChargingPile::getId, pile.getId())
            .eq(DistChargingPile::getStatus, PileStatus.AVAILABLE)
            .set(DistChargingPile::getStatus, PileStatus.OCCUPIED));
        if (!occupied) {
            throw new ServiceException("该充电桩当前不可用，请重新选择");
        }

        LocalDateTime now = LocalDateTime.now();
        DistChargingOrder order = new DistChargingOrder();
        order.setOrderNo(nextOrderNo());
        order.setUserId(userId);
        order.setStationId(station.getId());
        order.setPileId(pile.getId());
        order.setStartTime(now);
        order.setDurationMin(0);
        order.setElectricityKwh(BigDecimal.ZERO);
        // 订单开始时分别冻结电费、服务费的模式和单价；后续站点调价或切换任一模式不得影响已经开始的充电。
        order.setElectricityFeeBillingMode(resolveStationBillingMode(
            station.getElectricityFeeBillingMode(), station.getBillingMode()));
        order.setServiceFeeBillingMode(resolveStationBillingMode(
            station.getServiceFeeBillingMode(), station.getBillingMode()));
        order.setElectricityFeeRate(defaultZero(station.getElectricityFee()));
        order.setServiceFeeRate(defaultZero(station.getServiceFee()));
        order.setServiceFee(BigDecimal.ZERO);
        order.setElectricityFee(BigDecimal.ZERO);
        order.setParkingFee(BigDecimal.ZERO);
        // 金额只能在收到终态设备快照后结算，创建时不得采用客户端传入的金额。
        order.setTotalAmount(BigDecimal.ZERO);
        order.setOrderStatus(OrderStatus.CHARGING);
        order.setPayStatus(PayStatus.UNPAID);
        if (!save(order)) {
            throw new ServiceException("创建充电订单失败");
        }
        chargingStationService.refreshPileStats(station.getId());
        // 必须等订单事务提交后再拉起模拟桩，否则桩端的 Authorize/StartTransaction 可能先于订单提交执行。
        ocppSimulatorLauncher.launchAfterOrderCommitted(order.getId(), pile.getPileNo());

        return toCreateResult(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishAppOrder(Long userId, Long orderId) {
        if (userId == null) {
            throw new ServiceException("请先登录后再结束充电");
        }
        DistChargingOrder order = getById(orderId);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new ServiceException("充电订单不存在或无权操作");
        }
        if (order.getOrderStatus() != OrderStatus.CHARGING) {
            throw new ServiceException("当前订单不是充电中状态，无法结束充电");
        }

        DistChargingOrderSnapshot finalSnapshot = chargingOrderSnapshotService.getOne(
            new LambdaQueryWrapper<DistChargingOrderSnapshot>()
                .eq(DistChargingOrderSnapshot::getOrderId, orderId)
                .eq(DistChargingOrderSnapshot::getPileId, order.getPileId())
                .ge(DistChargingOrderSnapshot::getRecordTime, order.getStartTime())
                .orderByDesc(DistChargingOrderSnapshot::getRecordTime)
                .last("LIMIT 1"), false);
        if (finalSnapshot == null || finalSnapshot.getRecordTime() == null
            || finalSnapshot.getElectricityKwh() == null
            || finalSnapshot.getElectricityKwh().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException("尚未收到充电设备的有效终态数据，暂不能结束订单");
        }
        DistChargingStation station = chargingStationService.getById(order.getStationId());
        if (station == null) {
            throw new ServiceException("充电站不存在，无法结算订单");
        }

        BigDecimal electricityKwh = finalSnapshot.getElectricityKwh();
        LocalDateTime endTime = finalSnapshot.getRecordTime();
        int durationMin = (int) Math.max(0, Duration.between(order.getStartTime(), endTime).toMinutes());
        ChargingBillingMode electricityBillingMode = resolveOrderBillingMode(
            order.getElectricityFeeBillingMode(), order.getBillingMode(),
            station.getElectricityFeeBillingMode(), station.getBillingMode());
        ChargingBillingMode serviceBillingMode = resolveOrderBillingMode(
            order.getServiceFeeBillingMode(), order.getBillingMode(),
            station.getServiceFeeBillingMode(), station.getBillingMode());
        BigDecimal electricityRate = order.getElectricityFeeRate() == null
            ? defaultZero(station.getElectricityFee()) : order.getElectricityFeeRate();
        BigDecimal serviceRate = order.getServiceFeeRate() == null
            ? defaultZero(station.getServiceFee()) : order.getServiceFeeRate();
        BigDecimal electricityFee = calculateChargeFee(electricityBillingMode, electricityRate, electricityKwh, durationMin);
        BigDecimal serviceFee = calculateChargeFee(serviceBillingMode, serviceRate, electricityKwh, durationMin);
        BigDecimal totalAmount = electricityFee.add(serviceFee).add(defaultZero(order.getParkingFee()));
        /*
         * 两个结束请求可能同时读取到“充电中”。数据库更新必须再次带上旧状态和用户归属，
         * 只有第一个请求能写入终态快照，后到请求不能用另一份快照覆盖已结算金额。
         */
        boolean finished = update(new LambdaUpdateWrapper<DistChargingOrder>()
            .eq(DistChargingOrder::getId, orderId)
            .eq(DistChargingOrder::getUserId, userId)
            .eq(DistChargingOrder::getOrderStatus, OrderStatus.CHARGING)
            .set(DistChargingOrder::getEndTime, endTime)
            .set(DistChargingOrder::getDurationMin, durationMin)
            .set(DistChargingOrder::getElectricityKwh, electricityKwh)
            .set(DistChargingOrder::getElectricityFee, electricityFee)
            .set(DistChargingOrder::getServiceFee, serviceFee)
            .set(DistChargingOrder::getTotalAmount, totalAmount)
            .set(DistChargingOrder::getOrderStatus, OrderStatus.COMPLETED));
        if (!finished) {
            throw new ServiceException("订单状态已变化，请勿重复结束充电");
        }

        // 仅将仍处于占用中的桩释放；故障、维修等人工状态不能被订单结束动作覆盖。
        chargingPileService.update(new LambdaUpdateWrapper<DistChargingPile>()
            .eq(DistChargingPile::getId, order.getPileId())
            .eq(DistChargingPile::getStatus, PileStatus.OCCUPIED)
            .set(DistChargingPile::getStatus, PileStatus.AVAILABLE));
        chargingStationService.refreshPileStats(order.getStationId());
    }

    @Override
    public void reviewAppOrder(Long userId, Long orderId, ChargingOrderReviewDTO dto) {
        if (userId == null) {
            throw new ServiceException("请先登录后再评价充电订单");
        }
        DistChargingOrder order = getById(orderId);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new ServiceException("充电订单不存在或无权评价");
        }
        // 实时充电过程尚未完成时数据会继续变化，不能提前评价。
        if (!OrderStatus.COMPLETED.equals(order.getOrderStatus())) {
            throw new ServiceException("充电完成后才可以评价");
        }
        if (order.getReviewScore() != null) {
            throw new ServiceException("该充电订单已评价，请勿重复提交");
        }
        String content = dto.getContent() == null ? null : dto.getContent().trim();
        if (content != null && content.length() > 500) {
            throw new ServiceException("评价内容不能超过 500 个字符");
        }
        // 评价以“尚未评价”为原子条件，避免并发提交互相覆盖评分和内容。
        boolean reviewed = update(new LambdaUpdateWrapper<DistChargingOrder>()
            .eq(DistChargingOrder::getId, orderId)
            .eq(DistChargingOrder::getUserId, userId)
            .eq(DistChargingOrder::getOrderStatus, OrderStatus.COMPLETED)
            .isNull(DistChargingOrder::getReviewScore)
            .set(DistChargingOrder::getReviewScore, dto.getScore())
            .set(DistChargingOrder::getReviewContent, content)
            .set(DistChargingOrder::getReviewTime, LocalDateTime.now()));
        if (!reviewed) {
            throw new ServiceException("订单状态或评价状态已变化，请勿重复提交");
        }
    }

    /**
     * 订单号只用于业务展示，主键仍是唯一性和关联的最终依据。
     * 毫秒时间加四位随机数足以避免单实例开发环境的并发碰撞。
     */
    private String nextOrderNo() {
        return "CHG" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(1000, 10000);
    }

    private AppChargingOrderCreateVO toCreateResult(DistChargingOrder order) {
        AppChargingOrderCreateVO result = new AppChargingOrderCreateVO();
        result.setId(order.getId());
        result.setOrderNo(order.getOrderNo());
        return result;
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /**
     * 按时模式的界面单价使用元/时，但结算必须使用完整分钟折算，避免只按整小时导致用户费用失真。
     * 每一项费用独立保留两位小数后再汇总，与账单的电费、服务费明细保持一致。
     */
    static BigDecimal calculateChargeFee(ChargingBillingMode billingMode, BigDecimal rate,
                                         BigDecimal electricityKwh, int durationMin) {
        BigDecimal base = billingMode == ChargingBillingMode.HOUR
            ? BigDecimal.valueOf(Math.max(0, durationMin)).divide(BigDecimal.valueOf(60), 8, RoundingMode.HALF_UP)
            : (electricityKwh == null ? BigDecimal.ZERO : electricityKwh);
        return (rate == null ? BigDecimal.ZERO : rate).multiply(base).setScale(2, RoundingMode.HALF_UP);
    }

    private ChargingBillingMode resolveBillingMode(ChargingBillingMode billingMode) {
        return billingMode == null ? ChargingBillingMode.KWH : billingMode;
    }

    /**
     * 优先使用订单快照，确保下单后的站点改价或改模式不影响结算。旧订单没有独立快照时，
     * 依次回退到订单的历史统一模式、站点独立模式和站点历史统一模式。
     */
    private ChargingBillingMode resolveOrderBillingMode(ChargingBillingMode orderIndependentMode,
                                                         ChargingBillingMode orderLegacyMode,
                                                         ChargingBillingMode stationIndependentMode,
                                                         ChargingBillingMode stationLegacyMode) {
        if (orderIndependentMode != null) {
            return orderIndependentMode;
        }
        if (orderLegacyMode != null) {
            return orderLegacyMode;
        }
        return stationIndependentMode == null ? resolveBillingMode(stationLegacyMode) : stationIndependentMode;
    }

    private ChargingBillingMode resolveStationBillingMode(ChargingBillingMode independentMode,
                                                           ChargingBillingMode legacyMode) {
        return independentMode == null ? resolveBillingMode(legacyMode) : independentMode;
    }
}
