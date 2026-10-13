package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistChargingOrder;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.dto.ServiceOrderReviewCreateDTO;
import com.ruoyi.server.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.server.entity.vo.DistServiceOrderReviewPageVO;
import com.ruoyi.server.entity.vo.ServiceOrderReviewVO;
import com.ruoyi.server.mapper.DistChargingOrderMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.server.mapper.DistServiceOrderReviewMapper;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;
import com.ruoyi.server.service.IDistMaintenanceOrderService;
import com.ruoyi.server.service.IDistRescueOrderService;
import com.ruoyi.server.service.IServiceOrderReviewService;
import com.ruoyi.server.service.ServiceTechnicianRatingService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 服务订单评价统一实现。
 *
 * <p>评价事实保存在各类订单表中。本实现将原 App 评价服务和后台评价服务合并，避免评价状态、
 * 下架规则及技师评分贡献分别维护后产生不一致。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServiceOrderReviewServiceImpl implements IServiceOrderReviewService {

    private static final String COMPLETED_STATUS = "3";
    private static final String UNREVIEWED = "0";
    private static final String REVIEWED = "1";

    private final DistServiceOrderReviewMapper reviewMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final ServiceTechnicianRatingService technicianRatingService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceOrderReviewVO create(String orderType, Long userId, Long orderId,
                                       ServiceOrderReviewCreateDTO dto) {
        LocalDateTime reviewTime = LocalDateTime.now();
        if (ORDER_TYPE_MAINTENANCE.equals(orderType)) {
            DistMaintenanceOrder order = requireMaintenanceOrder(userId, orderId);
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
            markMaintenanceRatingApplied(orderId,
                updateTechnicianRating(order.getTechnicianId(), orderId, dto.getScore()));
            return toVo(ORDER_TYPE_MAINTENANCE, orderId, dto.getScore(), dto.getContent(), reviewTime);
        }
        if (ORDER_TYPE_RESCUE.equals(orderType)) {
            DistRescueOrder order = requireRescueOrder(userId, orderId);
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
            markRescueRatingApplied(orderId,
                updateTechnicianRating(order.getTechnicianId(), orderId, dto.getScore()));
            return toVo(ORDER_TYPE_RESCUE, orderId, dto.getScore(), dto.getContent(), reviewTime);
        }
        throw new ServiceException("不支持的订单类型");
    }

    @Override
    public ServiceOrderReviewVO get(String orderType, Long userId, Long orderId) {
        if (ORDER_TYPE_MAINTENANCE.equals(orderType)) {
            DistMaintenanceOrder order = requireMaintenanceOrder(userId, orderId);
            if (REVIEWED.equals(order.getReviewDeleted())) {
                return null;
            }
            return toVo(ORDER_TYPE_MAINTENANCE, orderId, order.getReviewScore(),
                order.getReviewContent(), order.getReviewTime());
        }
        if (ORDER_TYPE_RESCUE.equals(orderType)) {
            DistRescueOrder order = requireRescueOrder(userId, orderId);
            if (REVIEWED.equals(order.getReviewDeleted())) {
                return null;
            }
            return toVo(ORDER_TYPE_RESCUE, orderId, order.getReviewScore(),
                order.getReviewContent(), order.getReviewTime());
        }
        throw new ServiceException("不支持的订单类型");
    }

    @Override
    public IPage<DistServiceOrderReviewPageVO> listManagePage(ServiceOrderReviewPageDTO query) {
        ServiceOrderReviewPageDTO effectiveQuery = query == null ? new ServiceOrderReviewPageDTO() : query;
        long pageNum = PageUtils.normalizePageNum(effectiveQuery.getPageNum());
        long pageSize = PageUtils.normalizePageSize(effectiveQuery.getPageSize(), 10, 100);
        return reviewMapper.selectManagePage(
            new Page<>(pageNum, pageSize),
            normalize(effectiveQuery.getOrderType()),
            normalize(effectiveQuery.getOrderNo()),
            effectiveQuery.getScore(),
            normalize(effectiveQuery.getKeyword()),
            normalizeAdminReviewDeleted(effectiveQuery.getAdminReviewDeleted()),
            null
        );
    }

    @Override
    public DistServiceOrderReviewPageVO getManageDetail(Long id) {
        if (id == null || id == 0) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        DistServiceOrderReviewPageVO detail = reviewMapper.selectManageDetail(id, null);
        if (detail == null) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markReviewDeleted(String orderType, Long orderId) {
        if (orderId == null) {
            throw new ServiceException("订单不存在或已删除");
        }
        long reviewId = ORDER_TYPE_RESCUE.equals(orderType) ? -orderId
            : ORDER_TYPE_CHARGING.equals(orderType) ? 1_000_000_000L + orderId : orderId;
        DistServiceOrderReviewPageVO accessible = getManageDetailForCurrentScope(reviewId);
        if (!orderTypeEquals(orderType, accessible.getOrderType()) || !orderId.equals(accessible.getOrderId())) {
            throw new ServiceException("无权操作当前订单评价");
        }

        int updated;
        if (ORDER_TYPE_MAINTENANCE.equals(orderType)) {
            updated = maintenanceOrderMapper.update(null, new UpdateWrapper<DistMaintenanceOrder>()
                .eq("id", orderId)
                .eq("reviewed", REVIEWED)
                .eq("admin_review_deleted", UNREVIEWED)
                .set("admin_review_deleted", REVIEWED));
        } else if (ORDER_TYPE_RESCUE.equals(orderType)) {
            updated = rescueOrderMapper.update(null, new UpdateWrapper<DistRescueOrder>()
                .eq("id", orderId)
                .eq("reviewed", REVIEWED)
                .eq("admin_review_deleted", UNREVIEWED)
                .set("admin_review_deleted", REVIEWED));
        } else if (ORDER_TYPE_CHARGING.equals(orderType)) {
            updated = chargingOrderMapper.update(null, new UpdateWrapper<DistChargingOrder>()
                .eq("id", orderId)
                .isNotNull("review_score")
                .eq("admin_review_deleted", UNREVIEWED)
                .set("admin_review_deleted", REVIEWED));
        } else {
            throw new ServiceException("订单类型不合法");
        }
        if (updated == 0) {
            throw new ServiceException("评价不存在或已删除");
        }

        // 后台隐藏只改变后台读模型；App 评价和技师评分聚合继续使用原始评价事实。
    }

    private DistServiceOrderReviewPageVO getManageDetailForCurrentScope(Long id) {
        DistServiceOrderReviewPageVO detail = reviewMapper.selectManageDetail(
            id, DepartmentTaskScopePolicy.resolveCurrent());
        if (detail == null) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        return detail;
    }

    private DistMaintenanceOrder requireMaintenanceOrder(Long userId, Long orderId) {
        DistMaintenanceOrder order = maintenanceOrderService.getById(orderId);
        verifyOwnedCompletedOrder(order == null ? null : order.getUserId(),
            order == null ? null : order.getOrderStatus(), userId);
        if (!REVIEWED.equals(order.getPayStatus())) {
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
            // 条件更新失败代表评价标识或订单状态已被并发请求改变，不能继续重复计入技师评分。
            throw new ServiceException("该订单已评价或状态已变化");
        }
    }

    private Integer updateTechnicianRating(Long technicianId, Long orderId, Integer score) {
        if (technicianId == null) {
            // 历史异常订单可能未派单即可结束。评价仍应保留，但不能归属到任意技师评分。
            log.warn("服务订单评价未计入技师评分：订单 {} 未关联技师", orderId);
            return null;
        }
        return technicianRatingService.recordReview(technicianId, score);
    }

    private void markMaintenanceRatingApplied(Long orderId, Integer ratingEpoch) {
        if (ratingEpoch == null) {
            return;
        }
        boolean updated = maintenanceOrderService.update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getReviewed, REVIEWED)
            .eq(DistMaintenanceOrder::getReviewDeleted, UNREVIEWED)
            .set(DistMaintenanceOrder::getRatingApplied, REVIEWED)
            .set(DistMaintenanceOrder::getRatingApplyEpoch, ratingEpoch));
        if (!updated) {
            throw new ServiceException("标记维保评价评分贡献失败");
        }
    }

    private void markRescueRatingApplied(Long orderId, Integer ratingEpoch) {
        if (ratingEpoch == null) {
            return;
        }
        boolean updated = rescueOrderService.update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getReviewed, REVIEWED)
            .eq(DistRescueOrder::getReviewDeleted, UNREVIEWED)
            .set(DistRescueOrder::getRatingApplied, REVIEWED)
            .set(DistRescueOrder::getRatingApplyEpoch, ratingEpoch));
        if (!updated) {
            throw new ServiceException("标记救援评价评分贡献失败");
        }
    }

    private ServiceOrderReviewVO toVo(String orderType, Long orderId, Integer score, String content,
                                      LocalDateTime reviewTime) {
        if (reviewTime == null) {
            return null;
        }
        ServiceOrderReviewVO vo = new ServiceOrderReviewVO();
        // 评价不再独立建表，订单 ID 作为评价记录标识返回，前端自行负责展示格式转换。
        vo.setId(orderId);
        vo.setOrderType(orderType);
        vo.setOrderId(orderId);
        vo.setScore(score);
        vo.setContent(content);
        vo.setCreateTime(Timestamp.valueOf(reviewTime));
        return vo;
    }

    private String normalize(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeAdminReviewDeleted(String value) {
        String normalized = normalize(value);
        if (normalized == null) {
            return null;
        }
        if (!UNREVIEWED.equals(normalized) && !REVIEWED.equals(normalized)) {
            throw new ServiceException("后台评价显示状态不合法");
        }
        return normalized;
    }

    private boolean orderTypeEquals(String requestedType, String actualType) {
        return requestedType != null && requestedType.equals(actualType);
    }
}
