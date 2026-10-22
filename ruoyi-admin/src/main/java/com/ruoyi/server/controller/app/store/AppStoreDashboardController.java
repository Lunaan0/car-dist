package com.ruoyi.server.controller.app.store;

import com.ruoyi.server.service.AppStoreDashboardService;
import com.ruoyi.server.service.AppStoreReminderService;
import com.ruoyi.server.service.AppPromotionService;
import com.ruoyi.server.entity.vo.AppPromotionOverviewVO;
import com.ruoyi.server.entity.dto.AppStoreDetailUpdateDTO;
import com.ruoyi.server.entity.dto.AppStoreMaintenanceReminderQueryDTO;
import com.ruoyi.server.entity.dto.AppStoreRenewalReminderQueryDTO;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 店长 App 端门店工作台接口。 */
@Tag(name = "门店端工作台", description = "店长查看当前门店经营数据和员工信息")
@RestController
@RequestMapping("/app/store")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppStoreDashboardController {

    private final AppStoreDashboardService storeDashboardService;
    private final AppStoreReminderService storeReminderService;
    private final AppPromotionService appPromotionService;

    @Operation(summary = "查询门店推广码与渠道数据", description = "按当前店长所属门店返回推广码、推广链接、访客、成交订单、预估佣金和渠道统计")
    @GetMapping("/promotion/overview")
    public AjaxResult promotionOverview(@RequestParam(defaultValue = "1") Integer days) {
        AppPromotionOverviewVO result = appPromotionService.getStoreOverview(getRequiredDistUserId(), days);
        return AjaxResult.success(result);
    }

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
    public AjaxResult editDetail(@Valid @RequestBody AppStoreDetailUpdateDTO dto) {
        storeDashboardService.updateStoreDetail(getRequiredDistUserId(), dto);
        return AjaxResult.success();
    }

    @Operation(summary = "查询门店人员", description = "返回当前门店待审核新人、销售主管和业务员；可按姓名、登录名或手机号搜索，并按累计、本月或本周统计人员业绩。")
    @GetMapping("/employees")
    public AjaxResult employees(
        @Parameter(description = "人员姓名、登录名或手机号关键词") @RequestParam(required = false) String keyword,
        @Parameter(description = "人员统计周期：cumulative-累计、month-本月、week-本周；未传时按本月统计")
        @RequestParam(required = false) String statsPeriod) {
        return AjaxResult.success(storeDashboardService.listEmployees(getRequiredDistUserId(), keyword, statsPeriod));
    }

    @Operation(summary = "查询门店人员概览", description = "返回当前门店的在职人数、当前在线人数、本月订单和本周待办任务。")
    @GetMapping("/employees/overview")
    public AjaxResult employeeOverview() {
        return AjaxResult.success(storeDashboardService.getEmployeeOverview(getRequiredDistUserId()));
    }

    @Operation(summary = "查询门店人员详情", description = "仅允许店长查询本门店销售人员的业绩与订单统计。")
    @GetMapping("/employees/{employeeUserId}")
    public AjaxResult employee(
        @Parameter(description = "人员分销用户ID", required = true) @PathVariable Long employeeUserId,
        @Parameter(description = "人员统计周期：累计、本月或本周")
        @RequestParam(defaultValue = "month") String statsPeriod) {
        return AjaxResult.success(storeDashboardService.getEmployee(getRequiredDistUserId(), employeeUserId, statsPeriod));
    }

    @Operation(summary = "查询门店成员列表", description = "根据当前店长登录态返回本门店销售成员的数据库原始字段，不进行手机号脱敏或业绩统计。")
    @GetMapping("/members")
    public AjaxResult members() {
        return AjaxResult.success(storeDashboardService.listStoreMembers(getRequiredDistUserId()));
    }

    @Operation(summary = "审核通过门店新人申请", description = "普通业务员审核通过后可登录；销售主管申请审核通过后立即生效，无需签署合同。")
    @PutMapping("/employees/{employeeUserId}/approve")
    public AjaxResult approveEmployee(
        @Parameter(description = "待确认业务员的分销用户 ID", required = true) @PathVariable Long employeeUserId) {
        storeDashboardService.approvePendingEmployee(getRequiredDistUserId(), employeeUserId);
        return AjaxResult.success();
    }

    @Operation(summary = "拒绝业务员加入门店", description = "普通业务员拒绝后停用；车主营销主管申请拒绝后仍可使用车主端并重新选择门店。")
    @PutMapping("/employees/{employeeUserId}/reject")
    public AjaxResult rejectEmployee(
        @Parameter(description = "待确认业务员的分销用户 ID", required = true) @PathVariable Long employeeUserId) {
        storeDashboardService.rejectPendingEmployee(getRequiredDistUserId(), employeeUserId);
        return AjaxResult.success();
    }

    @Operation(summary = "标记新人申请消息已读", description = "人员列表成功加载后，仅将当前店长收到的新业务员和销售主管申请消息标记为已读。")
    @PutMapping("/employees/applications/read")
    public AjaxResult markEmployeeApplicationsRead() {
        storeDashboardService.markPersonnelApplicationNotificationsRead(getRequiredDistUserId());
        return AjaxResult.success();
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

    @Operation(summary = "分页查询门店通知", description = "按当前店长身份查询门店通知，可按分类和已读状态筛选。")
    @GetMapping("/notifications")
    public AjaxResult listNotifications(
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "20") Integer pageSize,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String readStatus,
        @RequestParam(required = false) String sceneCode) {
        return AjaxResult.success(storeDashboardService.listNotifications(
            getRequiredDistUserId(), pageNum, pageSize, category, readStatus, sceneCode));
    }

    @Operation(summary = "查询门店通知详情", description = "只返回当前店长本人可见的消息详情，并在读取成功后标记已读；不会变更工单、订单或财务业务状态。")
    @GetMapping("/notifications/{id}")
    public AjaxResult getNotification(@PathVariable Long id) {
        return AjaxResult.success(storeDashboardService.getNotification(getRequiredDistUserId(), id));
    }

    @Operation(summary = "查询门店未读通知数", description = "只统计当前店长本人在当前启用消息场景下可见的未读消息。")
    @GetMapping("/notifications/unread-count")
    public AjaxResult notificationUnreadCount() {
        return AjaxResult.success(java.util.Map.of("unreadCount",
            storeDashboardService.countUnreadNotifications(getRequiredDistUserId())));
    }

    @Operation(summary = "标记门店通知已读", description = "仅标记当前店长可见的指定通知。")
    @PutMapping("/notifications/{id}/read")
    public AjaxResult markNotificationRead(@PathVariable Long id) {
        storeDashboardService.markNotificationRead(getRequiredDistUserId(), id);
        return AjaxResult.success();
    }

    @Operation(summary = "标记门店通知分类已读", description = "店长查看通知分类历史后，将本人当前可见的该分类消息标记为已读。")
    @PutMapping("/notifications/categories/{category}/read")
    public AjaxResult markNotificationCategoryRead(@PathVariable String category) {
        storeDashboardService.markNotificationCategoryRead(getRequiredDistUserId(), category);
        return AjaxResult.success();
    }

    @Operation(summary = "全部标记门店通知已读", description = "标记当前店长可见的全部通知。")
    @PutMapping("/notifications/read-all")
    public AjaxResult markAllNotificationsRead() {
        storeDashboardService.markAllNotificationsRead(getRequiredDistUserId());
        return AjaxResult.success();
    }

    @Operation(summary = "查询门店保养提醒", description = "按当前店长所属门店返回待跟进的保养提醒。")
    @GetMapping("/maintenance-reminders")
    public AjaxResult maintenanceReminders(@jakarta.validation.Valid AppStoreMaintenanceReminderQueryDTO queryDTO) {
        return AjaxResult.success(storeReminderService.listMaintenanceReminders(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询门店续保提醒", description = "按当前店长所属门店返回待跟进的续保提醒。")
    @GetMapping("/renewal-reminders")
    public AjaxResult renewalReminders(@jakarta.validation.Valid AppStoreRenewalReminderQueryDTO queryDTO) {
        return AjaxResult.success(storeReminderService.listRenewalReminders(getRequiredDistUserId(), queryDTO));
    }
}
