package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.vo.MallCartVO;
import com.ruoyi.backend.service.AppMallService;
import com.ruoyi.backend.utils.AppControllerSupport;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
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
public class AppMallController extends AppControllerSupport {

    private final AppMallService appMallService;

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

    @Operation(summary = "加入商城购物车", description = "将已上架且库存充足的配件商品加入当前 App 用户购物车。")
    @PostMapping("/cart/add")
    public AjaxResult addCart(
            @Validated @RequestBody CartAddDTO dto,
            @Parameter(description = "联调兜底用户 ID，App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        appMallService.addToCart(dto, resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "减少购物车商品数量", description = "将当前 App 用户购物车中的指定配件商品数量减一；当数量减到 0 时会自动移出购物车。")
    @PutMapping("/cart/decrease/{productId}")
    public AjaxResult decreaseCartItem(
            @Parameter(description = "配件商品 ID", required = true, example = "1001")
            @PathVariable Long productId,
            @Parameter(description = "联调兜底用户 ID，App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        appMallService.decreaseCartItem(productId, resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "查看商城购物车", description = "查询当前 App 用户配件商城购物车商品列表，并返回购物车汇总信息。")
    @GetMapping("/cart")
    public AjaxResult cart(
            @Parameter(description = "联调兜底用户 ID，App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        MallCartVO cart = appMallService.cart(resolveUserId(userId));
        return AjaxResult.success(cart);
    }
}
