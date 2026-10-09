package com.ruoyi.server.controller.app.saleman;

import com.ruoyi.server.entity.vo.AppWorkbenchVO;
import com.ruoyi.server.entity.dto.SalesmanBusinessDataQueryDTO;
import com.ruoyi.server.entity.dto.SalesmanCommissionIncomeQueryDTO;
import com.ruoyi.server.entity.vo.SalesmanCommissionIncomeSummaryVO;
import com.ruoyi.server.entity.dto.AppUserBankCardBindDTO;
import com.ruoyi.server.entity.dto.AppWithdrawalChannelDTO;
import com.ruoyi.server.service.SalesmanBusinessDataService;
import com.ruoyi.server.service.IDistUserBankCardService;
import com.ruoyi.server.service.AppWorkbenchService;
import com.ruoyi.server.service.SalesmanWithdrawalService;
import com.ruoyi.server.service.SalesmanNotificationService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * App 业务员工作台入口。
 *
 * <p>业务员首页属于独立业务域，因此 Controller 保留在 saleman 包中。旧版 App 已经使用
 * {@code /app/workbench/home}，这里同时保留该地址作为兼容入口；新客户端统一使用
 * {@code /app/salesman/home}。两个地址复用已有工作台聚合服务，不重复维护查询与响应模型。</p>
 */
@Tag(name = "SalesmanHome", description = "App 业务员首页聚合接口")
@RestController
@RequestMapping({"/app/salesman", "/app/workbench"})
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class SalesmanHomeController {

    private final AppWorkbenchService appWorkbenchService;
    private final SalesmanBusinessDataService salesmanBusinessDataService;
    private final IDistUserBankCardService distUserBankCardService;
    private final SalesmanWithdrawalService salesmanWithdrawalService;
    private final SalesmanNotificationService salesmanNotificationService;

    @Operation(summary = "查询业务员工作台", description = "查询当前业务员的业绩概览、待办提醒、快捷入口和最新业务动态。")
    @GetMapping("/home")
    public AjaxResult getHome() {
        AppWorkbenchVO workbench = appWorkbenchService.getWorkbench(getRequiredDistUserId());
        if (workbench == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(workbench);
    }

    @Operation(summary = "查询业务员营业数据", description = "查询本人已落账的新车、保险、配件、客户转介绍、充电和售后业务；佣金读取财务台账中的冻结金额及比例快照，不按当前规则重算。")
    @GetMapping("/business-data")
    public AjaxResult getBusinessData(@Valid SalesmanBusinessDataQueryDTO queryDTO) {
        return AjaxResult.success(salesmanBusinessDataService.getBusinessData(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询业务员营业订单明细", description = "返回本人已落账业务的原始金额、冻结佣金和结算比例快照，按台账发生时间倒序分页；未传日期时默认查询最近一年。")
    @GetMapping("/business-data/details")
    public AjaxResult listBusinessDetails(@Valid SalesmanBusinessDataQueryDTO queryDTO) {
        return AjaxResult.success(salesmanBusinessDataService.listBusinessDetails(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询业务员佣金收益原始台账", description = "仅返回当前业务员本人的常规佣金和交付服务费原始台账，不计算汇总或等级金额，也不触发台账同步；snapshotJson 缺少 roleLevel 时客户端显示为无分级。")
    @GetMapping("/commission-income/ledgers")
    public AjaxResult listCommissionIncomeLedgers(@Valid SalesmanCommissionIncomeQueryDTO queryDTO) {
        return AjaxResult.success(salesmanBusinessDataService.listCommissionIncomeLedgers(
            getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询业务员佣金收益汇总", description = "仅汇总当前业务员已存在且未冲正的常规佣金、交付服务费台账；不触发同步、结算、提现或金额重算。")
    @GetMapping("/commission-income/summary")
    public AjaxResult getCommissionIncomeSummary() {
        SalesmanCommissionIncomeSummaryVO summary = salesmanBusinessDataService
            .getCommissionIncomeSummary(getRequiredDistUserId());
        return AjaxResult.success(summary);
    }

    @Operation(summary = "查询业务员已绑定提现银行卡", description = "返回当前业务员绑定的默认银行卡；未绑定时返回空数据，不发起提现或支付操作。")
    @GetMapping("/withdrawal/bank-card")
    public AjaxResult getWithdrawalBankCard() {
        return AjaxResult.success(distUserBankCardService.getCurrentBankCard(getRequiredDistUserId()));
    }

    @Operation(summary = "绑定或更换业务员提现银行卡", description = "保存当前业务员的默认提现银行卡；该接口只维护绑定资料，不创建提现申请、不冻结台账，也不调用支付渠道。")
    @PutMapping("/withdrawal/bank-card")
    public AjaxResult bindWithdrawalBankCard(@Valid @RequestBody AppUserBankCardBindDTO dto) {
        return AjaxResult.success(distUserBankCardService.bindCurrentBankCard(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "发送提现银行卡绑定验证码", description = "向当前业务员账号已绑定的手机号发送敏感操作验证码；手机号由服务端读取，不接受客户端指定。")
    @PostMapping("/withdrawal/bank-card/sms-code")
    public AjaxResult sendWithdrawalBankCardSmsCode() {
        distUserBankCardService.sendBindingSmsCode(getRequiredDistUserId());
        return AjaxResult.success();
    }

    @Operation(summary = "查询业务员提现页面", description = "查询当前业务员本人已结算且尚未提现的佣金合计、提现门槛、绑定银行卡和在途提现状态。")
    @GetMapping("/withdrawal/overview")
    public AjaxResult getWithdrawalOverview() {
        return AjaxResult.success(salesmanWithdrawalService.getOverview(getRequiredDistUserId()));
    }

    @Operation(summary = "提交业务员全部提现申请", description = "按当前登录业务员的实时可提现台账汇总金额并创建申请，不接收客户端传入的金额、申请人或台账ID。")
    @PostMapping("/withdrawal")
    public AjaxResult createWithdrawal(@RequestBody(required = false) AppWithdrawalChannelDTO dto) {
        return AjaxResult.success(salesmanWithdrawalService.createWithdrawal(getRequiredDistUserId(), dto == null ? null : dto.getPayoutChannel(),
            dto == null ? null : dto.getPayoutAccountId(), dto == null ? null : dto.getClientRequestId()));
    }

    @Operation(summary = "分页查询业务员提现记录", description = "仅查询当前业务员本人的提现申请，返回原始金额、审核状态、到账时间、付款渠道和付款凭证；可按原始审核状态筛选。")
    @GetMapping("/withdrawals")
    public AjaxResult listWithdrawals(@RequestParam(defaultValue = "1") Integer pageNum,
                                      @RequestParam(defaultValue = "20") Integer pageSize,
                                      @RequestParam(required = false) String auditStatus) {
        return AjaxResult.success(salesmanWithdrawalService.listWithdrawals(
            getRequiredDistUserId(), pageNum, pageSize, auditStatus));
    }

    @Operation(summary = "分页查询业务员通知", description = "按当前业务员身份分页返回消息派发日志原始标题、内容、场景、时间和已读状态，可筛选已读状态或指定通知场景。")
    @GetMapping("/notifications")
    public AjaxResult listNotifications(@RequestParam(defaultValue = "1") Integer pageNum,
                                        @RequestParam(defaultValue = "20") Integer pageSize,
                                        @RequestParam(required = false) String readStatus,
                                        @RequestParam(required = false) String sceneCode) {
        return AjaxResult.success(salesmanNotificationService.listNotifications(
             getRequiredDistUserId(), pageNum, pageSize, readStatus, sceneCode));
    }

    @Operation(summary = "查询业务员通知详情", description = "返回当前业务员本人可见的通知详情，并将该条消息标记为已读；不会变更关联业务的处理状态。")
    @GetMapping("/notifications/{id}")
    public AjaxResult getNotification(@PathVariable Long id) {
        return AjaxResult.success(salesmanNotificationService.getNotification(getRequiredDistUserId(), id));
    }

    @Operation(summary = "查询业务员未读通知数", description = "只统计当前业务员本人在当前启用消息场景下可见的未读站内通知。")
    @GetMapping("/notifications/unread-count")
    public AjaxResult notificationUnreadCount() {
        return AjaxResult.success(java.util.Map.of("unreadCount",
            salesmanNotificationService.countUnread(getRequiredDistUserId())));
    }

    @Operation(summary = "标记业务员通知已读", description = "仅将属于当前业务员的指定通知标记为已读。")
    @PutMapping("/notifications/{id}/read")
    public AjaxResult markNotificationRead(@PathVariable Long id) {
        salesmanNotificationService.markRead(getRequiredDistUserId(), id);
        return AjaxResult.success();
    }

    @Operation(summary = "全部标记业务员通知已读", description = "将当前业务员可见的全部 App 通知标记为已读。")
    @PutMapping("/notifications/read-all")
    public AjaxResult markAllNotificationsRead() {
        salesmanNotificationService.markAllRead(getRequiredDistUserId());
        return AjaxResult.success();
    }
}
