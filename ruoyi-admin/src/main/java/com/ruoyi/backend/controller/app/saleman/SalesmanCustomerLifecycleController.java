package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.backend.service.SalesmanCustomerLifecycleService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 成交车主全生命周期展示接口。 */
@Tag(name = "SalesmanCustomer", description = "App 业务员成交车主全生命周期数据")
@RestController
@RequestMapping("/app/salesman/customers")
@RequiredArgsConstructor
public class SalesmanCustomerLifecycleController {

    private final SalesmanCustomerLifecycleService lifecycleService;

    @Operation(summary = "查询成交车主生命周期", description = "返回购车、保养、保险、配件、售后、充电、贷款和转介绍数据，供成交车主详情页一次性展示")
    @GetMapping("/{leadId}/lifecycle")
    public AjaxResult lifecycle(@PathVariable Long leadId) {
        return AjaxResult.success(lifecycleService.getLifecycle(getRequiredDistUserId(), leadId));
    }
}
