package com.ruoyi.backend.controller.app.store;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.dto.AppFreeCarVerifyDTO;
import com.ruoyi.backend.entity.dto.StoreFreeCarReviewDTO;
import com.ruoyi.backend.entity.vo.StoreFreeCarRedemptionVO;
import com.ruoyi.backend.service.OwnerReferralProgramService;
import com.ruoyi.common.core.domain.AjaxResult;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店端免费车兑换申请查询，与普通购车订单分开。 */
@Tag(name = "StoreFreeCar", description = "App 门店端免费车申请接口")
@RestController
@RequestMapping("/app/store/free-car")
@RequiredArgsConstructor
public class StoreFreeCarController {
    private final OwnerReferralProgramService ownerReferralProgramService;

    @Operation(summary = "查询本门店免费车申请", description = "仅返回当前绑定门店的免费车兑换申请，不包含其他门店数据。")
    @GetMapping("/redemptions")
    public AjaxResult listRedemptions(@RequestParam(defaultValue = "1") Integer pageNum,
                                      @RequestParam(defaultValue = "20") Integer pageSize,
                                      @RequestParam(required = false) String status) {
        Page<StoreFreeCarRedemptionVO> page = ownerReferralProgramService.listForStore(
            getRequiredDistUserId(), pageNum, pageSize, status);
        return AjaxResult.success(page);
    }

    @Operation(summary = "分页查询当前门店历史免费车核销记录")
    @GetMapping("/redemptions/verification-records")
    public AjaxResult listVerificationRecords(@RequestParam(defaultValue = "1") Integer pageNum,
                                              @RequestParam(defaultValue = "20") Integer pageSize) {
        Page<StoreFreeCarRedemptionVO> page = ownerReferralProgramService.listVerificationRecordsForStore(
            getRequiredDistUserId(), pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @Operation(summary = "门店电话审核免费车领取申请")
    @PostMapping("/redemptions/{redemptionId}/review")
    public AjaxResult review(@PathVariable Long redemptionId,
                             @Valid @RequestBody StoreFreeCarReviewDTO dto) {
        return AjaxResult.success(ownerReferralProgramService.reviewForStore(
            getRequiredDistUserId(), redemptionId, dto));
    }

    @Operation(summary = "门店核销五分钟动态码并发放购车资格")
    @PostMapping("/redemptions/{redemptionId}/verify")
    public AjaxResult verify(@PathVariable Long redemptionId,
                             @Valid @RequestBody AppFreeCarVerifyDTO dto) {
        if (!redemptionId.equals(dto.getRedemptionId())) {
            return AjaxResult.error("路径兑换申请与请求参数不一致");
        }
        return AjaxResult.success(ownerReferralProgramService.verifyForStore(
            getRequiredDistUserId(), redemptionId, dto.getCode()));
    }
}
