package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewDetailVO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewPageVO;
import com.ruoyi.backend.service.IDistServiceOrderReviewService;
import com.ruoyi.common.core.domain.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 后台仅提供评价复盘查询，不允许运营人员改写用户原始评价。 */
@RestController
@RequestMapping("/dist-service-order-review")
@RequiredArgsConstructor
public class DistServiceOrderReviewController {

    private final IDistServiceOrderReviewService reviewService;

    @PreAuthorize("@ss.hasPermi('dist:service-order-review:list')")
    @GetMapping("/list")
    public Result<IPage<DistServiceOrderReviewPageVO>> list(ServiceOrderReviewPageDTO query) {
        return Result.success(reviewService.listManagePage(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-order-review:query')")
    @GetMapping("/{id}")
    public Result<DistServiceOrderReviewDetailVO> detail(@PathVariable Long id) {
        return Result.success(reviewService.getManageDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-order-review:remove')")
    @DeleteMapping("/{orderType}/{orderId}")
    public Result<Void> delete(@PathVariable String orderType, @PathVariable Long orderId) {
        reviewService.markReviewDeleted(orderType, orderId);
        return Result.success();
    }
}
