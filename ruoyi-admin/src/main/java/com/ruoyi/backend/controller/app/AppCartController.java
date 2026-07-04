package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.CartSelectAllDTO;
import com.ruoyi.backend.entity.dto.CartUpdateDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "AppCart", description = "App 购物车接口")
@RestController
@RequestMapping("/app/cart")
@RequiredArgsConstructor
public class AppCartController {

    private final ICartService cartService;

    private Long resolveUserId(Long requestUserId) {
        if (requestUserId != null) {
            return requestUserId;
        }
        Long contextUserId = AppUserContext.getDistUserId();
        if (contextUserId == null) {
            throw new RuntimeException("无法获取用户信息，请传入userId参数或通过小程序端访问");
        }
        return contextUserId;
    }

    @Operation(summary = "加入购物车", description = "将配件商品加入当前用户购物车。App 正常访问时从 App-Authorization 解析用户；管理端测试可传 userId。")
    @PostMapping("/add")
    public AjaxResult add(@Validated @RequestBody CartAddDTO dto,
                          @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
                          @RequestParam(required = false) Long userId) {
        cartService.add(dto, resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "查询购物车列表", description = "查询当前用户购物车商品列表。App 正常访问时从 App-Authorization 解析用户；管理端测试可传 userId。")
    @GetMapping("/list")
    public AjaxResult list(
            @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        List<CartItemVo> items = cartService.list(resolveUserId(userId));
        return AjaxResult.success(items);
    }

    @Operation(summary = "修改购物车商品数量", description = "修改当前用户购物车中指定商品的数量。")
    @PutMapping("/update")
    public AjaxResult update(@Validated @RequestBody CartUpdateDTO dto,
                             @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
                             @RequestParam(required = false) Long userId) {
        cartService.update(dto, resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "删除购物车商品", description = "从当前用户购物车中删除指定商品。")
    @DeleteMapping("/{productId}")
    public AjaxResult remove(
            @Parameter(description = "商品 ID", required = true, example = "1001")
            @PathVariable Long productId,
            @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        cartService.remove(productId, resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "切换单个商品选中状态", description = "切换当前用户购物车中指定商品的选中状态。")
    @PutMapping("/select/{productId}")
    public AjaxResult toggleSelect(
            @Parameter(description = "商品 ID", required = true, example = "1001")
            @PathVariable Long productId,
            @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        cartService.toggleSelect(productId, resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "设置购物车全选状态", description = "将当前用户购物车所有商品统一设置为选中或未选中。")
    @PutMapping("/select-all")
    public AjaxResult selectAll(@Validated @RequestBody CartSelectAllDTO dto,
                                @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
                                @RequestParam(required = false) Long userId) {
        cartService.selectAll(dto.getSelected(), resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "清空购物车", description = "清空当前用户购物车。")
    @DeleteMapping("/clear")
    public AjaxResult clear(
            @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        cartService.clear(resolveUserId(userId));
        return AjaxResult.success();
    }

    @Operation(summary = "查询购物车汇总", description = "统计当前用户购物车总数量、选中数量和已选商品总金额。")
    @GetMapping("/summary")
    public AjaxResult summary(
            @Parameter(description = "测试兜底用户 ID；App 正常访问时可不传，由 App-Authorization 解析", example = "8")
            @RequestParam(required = false) Long userId) {
        CartSummaryVO summary = cartService.summary(resolveUserId(userId));
        return AjaxResult.success(summary);
    }
}
