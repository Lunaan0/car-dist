package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.server.entity.dto.DistRegistrationReviewQueryDTO;
import com.ruoyi.server.entity.vo.DistRegistrationReviewVO;
import com.ruoyi.server.service.IDistRegistrationReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 后台港澳台实名注册审核。
 */
@RestController
@RequestMapping("/dist-registration-review")
@RequiredArgsConstructor
public class DistRegistrationReviewController {

    private final IDistRegistrationReviewService registrationReviewService;

    @PreAuthorize("@ss.hasPermi('dist:registration:list')")
    @GetMapping("/list")
    public Result<IPage<DistRegistrationReviewVO>> list(DistRegistrationReviewQueryDTO query) {
        return Result.success(registrationReviewService.listPage(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:registration:query')")
    @GetMapping("/{id}")
    public Result<DistRegistrationReviewVO> detail(@PathVariable Long id) {
        return Result.success(registrationReviewService.getDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:registration:review')")
    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable Long id) {
        registrationReviewService.approve(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:registration:review')")
    @PostMapping("/{id}/reject")
    public Result<Void> reject(@PathVariable Long id, @RequestBody Map<String, String> body) {
        registrationReviewService.reject(id, body == null ? null : body.get("remark"));
        return Result.success();
    }
}
