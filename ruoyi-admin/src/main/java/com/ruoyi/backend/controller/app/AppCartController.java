package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.CartUpdateDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/app/cart")
@RequiredArgsConstructor
public class AppCartController {

    private final ICartService cartService;

    /**
     * 获取当前用户ID：优先使用请求参数userId（管理端测试），否则从AppUserContext获取（小程序端）
     */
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

    @PostMapping("/add")
    public AjaxResult add(@Validated @RequestBody CartAddDTO dto,
                          @RequestParam(required = false) Long userId) {
        cartService.add(dto, resolveUserId(userId));
        return AjaxResult.success();
    }

    @GetMapping("/list")
    public AjaxResult list(@RequestParam(required = false) Long userId) {
        List<CartItemVo> items = cartService.list(resolveUserId(userId));
        return AjaxResult.success(items);
    }

    @PutMapping("/update")
    public AjaxResult update(@Validated @RequestBody CartUpdateDTO dto,
                             @RequestParam(required = false) Long userId) {
        cartService.update(dto, resolveUserId(userId));
        return AjaxResult.success();
    }

    @DeleteMapping("/{productId}")
    public AjaxResult remove(@PathVariable Long productId,
                             @RequestParam(required = false) Long userId) {
        cartService.remove(productId, resolveUserId(userId));
        return AjaxResult.success();
    }

    @PutMapping("/select/{productId}")
    public AjaxResult toggleSelect(@PathVariable Long productId,
                                   @RequestParam(required = false) Long userId) {
        cartService.toggleSelect(productId, resolveUserId(userId));
        return AjaxResult.success();
    }

    @PutMapping("/select-all")
    public AjaxResult selectAll(@RequestBody Map<String, Boolean> body,
                                @RequestParam(required = false) Long userId) {
        Boolean selected = body.getOrDefault("selected", true);
        cartService.selectAll(selected, resolveUserId(userId));
        return AjaxResult.success();
    }

    @DeleteMapping("/clear")
    public AjaxResult clear(@RequestParam(required = false) Long userId) {
        cartService.clear(resolveUserId(userId));
        return AjaxResult.success();
    }

    @GetMapping("/summary")
    public AjaxResult summary(@RequestParam(required = false) Long userId) {
        Map<String, Object> summary = cartService.summary(resolveUserId(userId));
        return AjaxResult.success(summary);
    }
}