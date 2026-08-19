package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewPageVO;
import com.ruoyi.backend.mapper.DistServiceOrderReviewMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 后台评论查询服务。
 *
 * <p>运营后台可下架不宜展示的评价。下架只设置评价删除标记，订单和评价原始内容仍保留用于审计。</p>
 */
@Service
@RequiredArgsConstructor
public class DistServiceOrderReviewService {

    private final DistServiceOrderReviewMapper reviewMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final ServiceTechnicianRatingService technicianRatingService;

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
            DepartmentTaskScopePolicy.resolveCurrent()
        );
    }

    public DistServiceOrderReviewPageVO getManageDetail(Long id) {
        if (id == null || id == 0) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        DistServiceOrderReviewPageVO detail = reviewMapper.selectManageDetail(id, DepartmentTaskScopePolicy.resolveCurrent());
        if (detail == null) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        return detail;
    }

    @Transactional(rollbackFor = Exception.class)
    public void markReviewDeleted(String orderType, Long orderId) {
        if (orderId == null) {
            throw new ServiceException("订单不存在或已删除");
        }
        long reviewId = "RESCUE".equals(orderType) ? -orderId
            : "CHARGING".equals(orderType) ? 1_000_000_000L + orderId : orderId;
        DistServiceOrderReviewPageVO accessible = getManageDetail(reviewId);
        if (!orderType.equals(accessible.getOrderType()) || !orderId.equals(accessible.getOrderId())) {
            throw new ServiceException("无权操作当前订单评价");
        }
        int updated;
        if ("MAINTENANCE".equals(orderType)) {
            updated = maintenanceOrderMapper.update(null, new UpdateWrapper<DistMaintenanceOrder>()
                .eq("id", orderId)
                .eq("reviewed", "1")
                .eq("review_deleted", "0")
                .set("review_deleted", "1"));
        } else if ("RESCUE".equals(orderType)) {
            updated = rescueOrderMapper.update(null, new UpdateWrapper<DistRescueOrder>()
                .eq("id", orderId)
                .eq("reviewed", "1")
                .eq("review_deleted", "0")
                .set("review_deleted", "1"));
        } else if ("CHARGING".equals(orderType)) {
            updated = chargingOrderMapper.update(null, new UpdateWrapper<DistChargingOrder>()
                .eq("id", orderId)
                .isNotNull("review_score")
                .eq("review_deleted", "0")
                .set("review_deleted", "1"));
        } else {
            throw new ServiceException("订单类型不合法");
        }
        if (updated == 0) {
            throw new ServiceException("评价不存在或已删除");
        }
        // 评价下架与技师评分聚合处于同一事务。仅撤销明确标记为已计分的订单，
        // 并按评分代次判断，避免人工调整与评价并发时因时间精度丢失而误扣或漏扣。
        if ("1".equals(accessible.getRatingApplied())) {
            technicianRatingService.removeReview(accessible.getTechnicianId(), accessible.getScore(),
                accessible.getRatingApplyEpoch());
        }
    }

    private String normalize(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
