package com.ruoyi.backend.controller.app.store;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.vo.StoreFreeCarRedemptionVO;
import com.ruoyi.backend.service.OwnerReferralProgramService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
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
}
