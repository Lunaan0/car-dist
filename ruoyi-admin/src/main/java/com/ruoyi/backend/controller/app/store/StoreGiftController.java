package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.service.CarOrderGiftService;
import com.ruoyi.backend.service.SalesmanOrderService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店订单礼品登记接口。 */
@Tag(name = "StoreOrderGift", description = "门店端订单礼品发放")
@RestController
@RequestMapping("/app/store/orders/cars")
@RequiredArgsConstructor
public class StoreGiftController {
    private final SalesmanOrderService salesmanOrderService;
    private final CarOrderGiftService carOrderGiftService;

    @Operation(summary = "确认发放订单礼品", description = "仅允许当前门店登记本店订单待发放礼品。")
    @PostMapping("/{orderId}/gifts/{giftId}/issue")
    public AjaxResult issueGift(@PathVariable Long orderId, @PathVariable Long giftId) {
        Long storeUserId = getRequiredDistUserId();
        salesmanOrderService.assertStoreOrder(storeUserId, orderId);
        carOrderGiftService.issueForStore(storeUserId, giftId);
        return AjaxResult.success();
    }
}
