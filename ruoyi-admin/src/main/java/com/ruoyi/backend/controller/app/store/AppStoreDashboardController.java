package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.service.AppStoreDashboardService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.backend.entity.domain.DistStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 店长 App 端门店工作台接口。 */
@Tag(name = "门店端工作台", description = "店长查看当前门店经营数据和员工信息")
@RestController
@RequestMapping("/app/store")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppStoreDashboardController {

    private final AppStoreDashboardService storeDashboardService;

    @Operation(summary = "查询门店工作台", description = "根据当前店长登录态返回其所属门店经营概览、近七日趋势和待办统计。period 支持 today/yesterday/week/month，默认 today。")
    @GetMapping("/home")
    public AjaxResult home(
        @Parameter(description = "统计周期：today-今日, yesterday-昨日, week-本周, month-上月")
        @RequestParam(defaultValue = "today") String period) {
        return AjaxResult.success(storeDashboardService.getHome(getRequiredDistUserId(), period));
    }

    @Operation(summary = "查询门店详情", description = "根据当前店长登录态返回其所属门店的数据库原始字段，不进行展示文案拼接或格式加工。")
    @GetMapping("/detail")
    public AjaxResult detail() {
        return AjaxResult.success(storeDashboardService.getStoreDetail(getRequiredDistUserId()));
    }

    @Operation(summary = "修改门店详情", description = "根据当前店长登录态修改其所属门店的基础字段，仅接收门店名称、地址和备注。")
    @PutMapping("/detail")
    public AjaxResult editDetail(@RequestBody DistStore store) {
        storeDashboardService.updateStoreDetail(getRequiredDistUserId(), store);
        return AjaxResult.success();
    }

    @Operation(summary = "查询门店人员", description = "仅返回当前店长所属门店的销售人员，并对手机号进行脱敏处理。")
    @GetMapping("/employees")
    public AjaxResult employees() {
        return AjaxResult.success(storeDashboardService.listEmployees(getRequiredDistUserId()));
    }

    @Operation(summary = "查询门店人员概览", description = "返回当前门店的在职人数、当前在线人数、本月订单和本周待办任务。")
    @GetMapping("/employees/overview")
    public AjaxResult employeeOverview() {
        return AjaxResult.success(storeDashboardService.getEmployeeOverview(getRequiredDistUserId()));
    }

    @Operation(summary = "查询门店人员详情", description = "仅允许店长查询本门店销售人员的业绩与订单统计。")
    @GetMapping("/employees/{employeeUserId}")
    public AjaxResult employee(
        @Parameter(description = "人员分销用户ID", required = true) @PathVariable Long employeeUserId) {
        return AjaxResult.success(storeDashboardService.getEmployee(getRequiredDistUserId(), employeeUserId));
    }

    @Operation(summary = "查询门店成员列表", description = "根据当前店长登录态返回本门店销售成员的数据库原始字段，不进行手机号脱敏或业绩统计。")
    @GetMapping("/members")
    public AjaxResult members() {
        return AjaxResult.success(storeDashboardService.listStoreMembers(getRequiredDistUserId()));
    }

    @Operation(summary = "查询门店成员详情", description = "根据当前店长登录态返回本门店指定销售成员的数据库原始字段，不进行展示层加工。")
    @GetMapping("/members/{memberUserId}")
    public AjaxResult member(
        @Parameter(description = "成员分销用户ID", required = true) @PathVariable Long memberUserId) {
        return AjaxResult.success(storeDashboardService.getStoreMember(getRequiredDistUserId(), memberUserId));
    }

    @Operation(summary = "查询门店人员业绩排名", description = "返回当前门店本月成交订单数TOP5的人员业绩列表，按成交订单数降序排列。")
    @GetMapping("/performance-rank")
    public AjaxResult performanceRank() {
        return AjaxResult.success(storeDashboardService.getPerformanceRank(getRequiredDistUserId()));
    }
}
