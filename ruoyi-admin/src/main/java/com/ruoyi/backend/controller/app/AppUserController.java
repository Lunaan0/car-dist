package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppMineVO;
import com.ruoyi.backend.service.AppMineService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/app/user")
@RequiredArgsConstructor
public class AppUserController {

    private final IDistUserService distUserService;
    private final AppMineService appMineService;

    /**
     * 获取"我的"页面聚合数据
     */
    @GetMapping("/mine")
    public AjaxResult getMine() {
        // 获取当前用户信息
        Long distUserId = 8L;
        AppMineVO mineInfo = appMineService.getMineInfo(distUserId);
        if (mineInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(mineInfo);
    }

    /**
     * 获取当前用户信息
     */
    @GetMapping("/info")
    public AjaxResult getInfo() {
        Long distUserId = AppUserContext.getDistUserId();
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(user);
    }

    /**
     * 获取当前用户推广信息
     */
    @GetMapping("/share-info")
    public AjaxResult getShareInfo() {
        Long distUserId = AppUserContext.getDistUserId();
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        AjaxResult result = AjaxResult.success();
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("avatar", user.getAvatar());
        return result;
    }

    /**
     * 修改手机号
     */
    @PutMapping("/phone")
    public AjaxResult updatePhone(@RequestBody Map<String, String> body) {
        String phone = body.get("phone");
        if (StringUtils.isEmpty(phone)) {
            return AjaxResult.error("手机号不能为空");
        }
        Long distUserId = AppUserContext.getDistUserId();
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        user.setPhone(phone);
        distUserService.updateById(user);
        return AjaxResult.success();
    }
}
