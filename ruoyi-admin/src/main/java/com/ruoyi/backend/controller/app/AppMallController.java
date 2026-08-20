package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.AccessoryCheckoutDTO;
import com.ruoyi.backend.entity.dto.AccessoryOrderCancelDTO;
import com.ruoyi.backend.entity.vo.MallCartVO;
import com.ruoyi.backend.service.AppMallService;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.backend.service.IDistStoreService;
import static com.ruoyi.backend.utils.AppSecurityUtils.resolveDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppMall", description = "App 商城配件接口")
@RestController
@RequestMapping("/app/mall")
@RequiredArgsConstructor
public class AppMallController {

    private final AppMallService appMallService;
    private final ICartService cartService;
    private final IDistStoreService distStoreService;

    @Operation(summary = "查询商城配件列表", description = "分页查询已上架配件商品，可按商品名称和分类过滤。")
    @GetMapping("/list")
    public AjaxResult list(
            @Parameter(description = "页码", example = "1")
            @RequestParam(defaultValue = "1") Integer pageNum,

            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") Integer pageSize,

            @Parameter(description = "配件名称，支持模糊查询", example = "充电")
            @RequestParam(required = false) String accessoryName,

            @Parameter(description = "配件分类编码", example = "1")
            @RequestParam(required = false) Integer categoryType) {
        return AjaxResult.success(appMallService.list(pageNum, pageSize, accessoryName, categoryType));
    }

    @Operation(summary = "查询商城配件详情", description = "根据配件商品 ID 查询已上架商品详情。")
    @GetMapping("/{id}")
    public AjaxResult detail(
            @Parameter(description = "配件商品 ID", required = true, example = "1001")
            @PathVariable Long id) {
        return AjaxResult.success(appMallService.detail(id));
    }

    /**
     * 配件结算前返回可供选择的正常门店。
     *
     * <p>该接口只提供门店原始资料，距离由小程序端结合用户实时位置调用地图接口计算，避免将服务端 IP 或历史位置误作为用户当前位置。</p>
     */
    @Operation(summary = "查询配件下单门店", description = "返回状态正常的门店原始信息，小程序端根据实时定位计算距离并排序展示。")
    @GetMapping("/checkout-stores")
    public AjaxResult checkoutStores() {
        return AjaxResult.success(distStoreService.listNationalSalesStores());
    }

    @Operation(summary = "加入商城购物车", description = "将已上架且库存充足的配件商品加入当前 App 用户购物车。")
    @PostMapping("/cart/add")
    public AjaxResult addCart(
            @Validated @RequestBody CartAddDTO dto,
            @Parameter(description = "联调兜底用户 ID，App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        cartService.add(dto, resolveDistUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "减少购物车商品数量", description = "将当前 App 用户购物车中的指定配件商品数量减一；当数量减到 0 时会自动移出购物车。")
    @PutMapping("/cart/decrease/{productId}")
    public AjaxResult decreaseCartItem(
            @Parameter(description = "配件商品 ID", required = true, example = "1001")
            @PathVariable Long productId,
            @Parameter(description = "联调兜底用户 ID，App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        cartService.decrease(productId, resolveDistUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "移除购物车商品", description = "从当前 App 用户的商城购物车中直接移除指定配件商品。该接口用于用户点击删除，不等同于数量减一。")
    @DeleteMapping("/cart/{productId}")
    public AjaxResult removeCartItem(
            @Parameter(description = "配件商品 ID", required = true, example = "1001")
            @PathVariable Long productId,
            @Parameter(description = "联调兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        cartService.remove(productId, resolveDistUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "结算购物车", description = "将当前 App 用户购物车中已选中的配件创建为待付款订单，并在库存扣减成功后移除对应购物车商品。")
    @PostMapping("/cart/checkout")
    public AjaxResult checkout(
            @Validated @RequestBody AccessoryCheckoutDTO dto,
            @Parameter(description = "联调兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        return AjaxResult.success(appMallService.checkout(resolveDistUserId(userId), dto.getStoreId(),
                dto.getInstallationMethod(), dto.getServiceAddress()));
    }

    @Operation(summary = "查看商城购物车", description = "查询当前 App 用户配件商城购物车商品列表，并返回购物车汇总信息。")
    @GetMapping("/cart")
    public AjaxResult cart(
            @Parameter(description = "联调兜底用户 ID，App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        MallCartVO cart = appMallService.cart(resolveDistUserId(userId));
        return AjaxResult.success(cart);
    }

    @Operation(summary = "查询配件订单列表", description = "查询当前 App 用户的全部配件订单及下单商品快照。")
    @GetMapping("/orders")
    public AjaxResult orders(
            @Parameter(description = "联调兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId,
            @Parameter(description = "订单状态：0待付款、1已付款、2已发货、3已完成、4已取消")
            @RequestParam(required = false) Integer orderStatus,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") Integer pageNum,
            @Parameter(description = "每页条数，最大 50", example = "20")
            @RequestParam(defaultValue = "20") Integer pageSize) {
        return AjaxResult.success(appMallService.listOrders(resolveDistUserId(userId), orderStatus, pageNum, pageSize));
    }

    @Operation(summary = "查询配件订单详情", description = "查询当前 App 用户的指定配件订单，禁止读取其他用户的订单。")
    @GetMapping("/orders/{orderId}")
    public AjaxResult orderDetail(
            @Parameter(description = "配件订单 ID", required = true, example = "1001")
            @PathVariable Long orderId,
            @Parameter(description = "联调兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        return AjaxResult.success(appMallService.getOrder(orderId, resolveDistUserId(userId)));
    }

    @Operation(summary = "取消配件订单", description = "车主仅可取消自己的待付款配件订单。")
    @PostMapping("/orders/{orderId}/cancel")
    public AjaxResult cancelOrder(@PathVariable Long orderId,
                                  @Validated @RequestBody AccessoryOrderCancelDTO dto,
                                  @RequestParam(required = false) Long userId) {
        appMallService.cancelOrder(orderId, resolveDistUserId(userId), dto.getReason());
        return AjaxResult.success();
    }
}
