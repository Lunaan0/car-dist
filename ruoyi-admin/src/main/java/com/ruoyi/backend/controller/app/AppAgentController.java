package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.AgentReminderCreateDTO;
import com.ruoyi.backend.entity.vo.AgentPerformanceExportVO;
import com.ruoyi.backend.service.AppAgentService;
import com.ruoyi.backend.service.AgentActivationService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

@RestController
@RequestMapping("/app/agent")
public class AppAgentController {
    private final AppAgentService agentService;
    private final AgentActivationService activationService;
    private final IDistReferralRewardService referralRewardService;

    @Autowired
    public AppAgentController(AppAgentService agentService,
                              AgentActivationService activationService,
                              IDistReferralRewardService referralRewardService) {
        this.agentService = agentService;
        this.activationService = activationService;
        this.referralRewardService = referralRewardService;
    }

    /**
     * 保留旧版测试和扩展调用方使用的构造器；个人直推收益接口在该兼容实例中不可调用，
     * 生产环境始终由 Spring 使用三参数构造器注入完整依赖。
     */
    public AppAgentController(AppAgentService agentService, AgentActivationService activationService) {
        this(agentService, activationService, null);
    }

    @GetMapping("/context") public AjaxResult context() { return AjaxResult.success(agentService.context(getRequiredDistUserId())); }
    @GetMapping("/onboarding") public AjaxResult onboarding() { return AjaxResult.success(activationService.buildOnboarding(getRequiredDistUserId())); }
    @PostMapping("/onboarding/contract/prepare") public AjaxResult prepareContract() { return AjaxResult.success(agentService.prepareContract(getRequiredDistUserId())); }
    @GetMapping("/dashboard") public AjaxResult dashboard() { return AjaxResult.success(agentService.dashboard(getRequiredDistUserId())); }

    @GetMapping("/business/orders")
    public AjaxResult businessOrders(@RequestParam(required = false) String businessType,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) Boolean abnormal,
                                     @RequestParam(defaultValue = "1") Integer current,
                                     @RequestParam(defaultValue = "10") Integer size) {
        return AjaxResult.success(agentService.businessOrders(getRequiredDistUserId(), businessType, status, abnormal, current, size));
    }

    @GetMapping("/business/orders/{businessType}/{id}")
    public AjaxResult businessDetail(@PathVariable String businessType, @PathVariable Long id) {
        return AjaxResult.success(agentService.businessDetail(getRequiredDistUserId(), businessType, id));
    }

    @GetMapping("/team/summary") public AjaxResult teamSummary() { return AjaxResult.success(agentService.teamSummary(getRequiredDistUserId())); }
    /** 返回当前公司及其辖区内代理、门店分公司的原始目录数据。 */
    @GetMapping("/team/companies")
    public AjaxResult companyTeam(@RequestParam(required = false) String keyword) {
        return AjaxResult.success(agentService.companyTeam(getRequiredDistUserId(), keyword));
    }
    @GetMapping("/team/direct") public AjaxResult directTeam(@RequestParam(required = false) String keyword) { return AjaxResult.success(agentService.directTeam(getRequiredDistUserId(), keyword)); }
    @GetMapping("/team/direct/{id}") public AjaxResult directDetail(@PathVariable Long id) { return AjaxResult.success(agentService.directDetail(getRequiredDistUserId(), id)); }
    @PostMapping("/team/direct/{id}/reminders") public AjaxResult remind(@PathVariable Long id, @Valid @RequestBody AgentReminderCreateDTO dto) { return AjaxResult.success(agentService.remind(getRequiredDistUserId(), id, dto)); }

    @GetMapping("/income/summary") public AjaxResult incomeSummary() { return AjaxResult.success(agentService.incomeSummary(getRequiredDistUserId())); }
    @GetMapping("/income/ledgers") public AjaxResult incomeLedgers(@RequestParam(required = false) String status, @RequestParam(required = false) String type, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate, @RequestParam(defaultValue = "1") Integer current, @RequestParam(defaultValue = "10") Integer size) { return AjaxResult.success(agentService.incomeLedgers(getRequiredDistUserId(), status, type, startDate, endDate, current, size)); }
    @GetMapping("/income/personal-referrals")
    public AjaxResult personalReferralIncome(@RequestParam(defaultValue = "1") Integer pageNum,
                                             @RequestParam(defaultValue = "20") Integer pageSize,
                                             @RequestParam(required = false) String stage,
                                             @RequestParam(required = false) String keyword) {
        Long userId = getRequiredDistUserId();
        activationService.requireEffective(userId);
        if (referralRewardService == null) {
            throw new ServiceException("个人直推收益服务未配置");
        }
        return AjaxResult.success(referralRewardService.listReferralRecords(userId, pageNum, pageSize, stage, keyword));
    }
    @GetMapping("/income/export") public AjaxResult incomeExport(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) { return AjaxResult.success(agentService.incomeLedgers(getRequiredDistUserId(), null, null, startDate, endDate, 1, 10000).getRecords()); }

    @GetMapping("/performance")
    public AjaxResult performance(@RequestParam(required = false) String period,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return AjaxResult.success(agentService.performance(getRequiredDistUserId(), period, startDate, endDate));
    }

    @GetMapping("/performance/export")
    public void performanceExport(HttpServletResponse response,
                                  @RequestParam(required = false) String period,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        List<AgentPerformanceExportVO> rows = agentService.performanceExportRows(
            getRequiredDistUserId(), period, startDate, endDate);
        String fileName = URLEncoder.encode("代理员业绩报表", StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName + ".xlsx");
        new ExcelUtil<>(AgentPerformanceExportVO.class).exportExcel(response, rows, "个人业绩");
    }

    @GetMapping("/promotion") public AjaxResult promotion() { return AjaxResult.success(agentService.promotion(getRequiredDistUserId())); }
    @GetMapping("/promotion/records") public AjaxResult promotionRecords(@RequestParam(defaultValue = "1") Integer current, @RequestParam(defaultValue = "10") Integer size) { return AjaxResult.success(agentService.promotionRecords(getRequiredDistUserId(), current, size)); }

    @GetMapping("/equity/summary") public AjaxResult equitySummary() { return AjaxResult.success(agentService.equitySummary(getRequiredDistUserId())); }
    @GetMapping("/equity/grants") public AjaxResult equityGrants(@RequestParam(defaultValue = "1") Integer current, @RequestParam(defaultValue = "10") Integer size) { return AjaxResult.success(agentService.equityGrants(getRequiredDistUserId(), current, size)); }
    @GetMapping("/equity/export") public AjaxResult equityExport() { return AjaxResult.success(agentService.equityGrants(getRequiredDistUserId(), 1, 10000).getRecords()); }
}
