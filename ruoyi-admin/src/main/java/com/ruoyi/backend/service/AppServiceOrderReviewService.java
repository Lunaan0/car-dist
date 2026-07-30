package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewCreateDTO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * App 端服务订单评价服务。
 *
 * <p>评价数据直接写入具体订单表。评价图片列仅作为数据库扩展预留，当前 App 接口既不接收、
 * 不写入，也不返回图片数据。</p>
 */
@Service
@RequiredArgsConstructor
public class AppServiceOrderReviewService {

    public static final String MAINTENANCE = "MAINTENANCE";
    public static final String RESCUE = "RESCUE";

    private static final String COMPLETED_STATUS = "3";
    private static final String UNREVIEWED = "0";
    private static final String REVIEWED = "1";

    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;

    public ServiceOrderReviewVO create(String orderType, Long userId, Long orderId, ServiceOrderReviewCreateDTO dto) {
        LocalDateTime reviewTime = LocalDateTime.now();
        if (MAINTENANCE.equals(orderType)) {
            requireMaintenanceOrder(userId, orderId);
            boolean updated = maintenanceOrderService.update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getId, orderId)
                .eq(DistMaintenanceOrder::getUserId, userId)
                .eq(DistMaintenanceOrder::getOrderStatus, COMPLETED_STATUS)
                .eq(DistMaintenanceOrder::getPayStatus, "1")
                .eq(DistMaintenanceOrder::getReviewed, UNREVIEWED)
                .set(DistMaintenanceOrder::getReviewed, REVIEWED)
                .set(DistMaintenanceOrder::getReviewScore, dto.getScore())
                .set(DistMaintenanceOrder::getReviewContent, dto.getContent())
                .set(DistMaintenanceOrder::getReviewTime, reviewTime));
            requireReviewUpdated(updated);
            return toVo(MAINTENANCE, orderId, dto.getScore(), dto.getContent(), reviewTime);
        }
        if (RESCUE.equals(orderType)) {
            requireRescueOrder(userId, orderId);
            boolean updated = rescueOrderService.update(new LambdaUpdateWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getId, orderId)
                .eq(DistRescueOrder::getUserId, userId)
                .eq(DistRescueOrder::getOrderStatus, COMPLETED_STATUS)
                .eq(DistRescueOrder::getReviewed, UNREVIEWED)
                .set(DistRescueOrder::getReviewed, REVIEWED)
                .set(DistRescueOrder::getReviewScore, dto.getScore())
                .set(DistRescueOrder::getReviewContent, dto.getContent())
                .set(DistRescueOrder::getReviewTime, reviewTime));
            requireReviewUpdated(updated);
            return toVo(RESCUE, orderId, dto.getScore(), dto.getContent(), reviewTime);
        }
        throw new ServiceException("不支持的订单类型");
    }

    public ServiceOrderReviewVO get(String orderType, Long userId, Long orderId) {
        if (MAINTENANCE.equals(orderType)) {
            DistMaintenanceOrder order = requireMaintenanceOrder(userId, orderId);
            if ("1".equals(order.getReviewDeleted())) {
                return null;
            }
            return toVo(MAINTENANCE, orderId, order.getReviewScore(), order.getReviewContent(), order.getReviewTime());
        }
        if (RESCUE.equals(orderType)) {
            DistRescueOrder order = requireRescueOrder(userId, orderId);
            if ("1".equals(order.getReviewDeleted())) {
                return null;
            }
            return toVo(RESCUE, orderId, order.getReviewScore(), order.getReviewContent(), order.getReviewTime());
        }
        throw new ServiceException("不支持的订单类型");
    }

    private DistMaintenanceOrder requireMaintenanceOrder(Long userId, Long orderId) {
        DistMaintenanceOrder order = maintenanceOrderService.getById(orderId);
        verifyOwnedCompletedOrder(order == null ? null : order.getUserId(),
            order == null ? null : order.getOrderStatus(), userId);
        if (!"1".equals(order.getPayStatus())) {
            throw new ServiceException("请先完成维保订单支付后再评价");
        }
        return order;
    }

    private DistRescueOrder requireRescueOrder(Long userId, Long orderId) {
        DistRescueOrder order = rescueOrderService.getById(orderId);
        verifyOwnedCompletedOrder(order == null ? null : order.getUserId(),
            order == null ? null : order.getOrderStatus(), userId);
        return order;
    }

    private void verifyOwnedCompletedOrder(Long ownerId, String orderStatus, Long userId) {
        if (ownerId == null || !ownerId.equals(userId)) {
            throw new ServiceException("订单不存在或无权访问");
        }
        if (!COMPLETED_STATUS.equals(orderStatus)) {
            throw new ServiceException("仅已完成订单可评价");
        }
    }

    private void requireReviewUpdated(boolean updated) {
        if (!updated) {
            // 条件更新失败代表评价标识或订单状态已被并发请求改变。
            throw new ServiceException("该订单已评价或状态已变化");
        }
    }

    private ServiceOrderReviewVO toVo(String orderType, Long orderId, Integer score, String content,
                                      LocalDateTime reviewTime) {
        if (reviewTime == null) {
            return null;
        }
        ServiceOrderReviewVO vo = new ServiceOrderReviewVO();
        // 评价不再独立建表，订单 ID 作为评价记录标识返回。
        vo.setId(orderId);
        vo.setOrderType(orderType);
        vo.setOrderId(orderId);
        vo.setScore(score);
        vo.setContent(content);
        vo.setCreateTime(Timestamp.valueOf(reviewTime));
        return vo;
    }
}
