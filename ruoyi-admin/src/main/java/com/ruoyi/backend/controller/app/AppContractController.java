package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppContract", description = "App 合同接口")
@RestController
@RequestMapping("/app/contract")
@RequiredArgsConstructor
public class AppContractController {

    private final IDistContractSignRecordService distContractSignRecordService;

    @Operation(summary = "查询签约中心", description = "返回当前用户的合同签约中心卡片列表。")
    @GetMapping("/sign-center")
    public AjaxResult getSignCenter() {
//        Long distUserId = AppUserContext.getDistUserId();
        Long distUserId = 8L;
        AppContractSignCenterVO data = distContractSignRecordService.getSignCenter(distUserId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询合同详情", description = "返回当前用户可查看的合同详情信息。")
    @GetMapping("/{recordId}")
    public AjaxResult getContractDetail(@PathVariable Long recordId) {
        Long distUserId = AppUserContext.getDistUserId();
        AppContractDetailVO data = distContractSignRecordService.getContractDetail(distUserId, recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "记录合同已查看", description = "记录当前用户首次查看合同的时间。")
    @PostMapping("/{recordId}/viewed")
    public AjaxResult markViewed(@PathVariable Long recordId) {
        Long distUserId = AppUserContext.getDistUserId();
        AppContractDetailVO data = distContractSignRecordService.markViewed(distUserId, recordId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "确认合同已签署", description = "确认当前用户已完成签署，并同步更新对应业务摘要字段。")
    @PostMapping("/{recordId}/confirm-signed")
    public AjaxResult confirmSigned(@PathVariable Long recordId) {
        Long distUserId = AppUserContext.getDistUserId();
        AppContractDetailVO data = distContractSignRecordService.confirmSigned(distUserId, recordId);
        return AjaxResult.success(data);
    }
}
