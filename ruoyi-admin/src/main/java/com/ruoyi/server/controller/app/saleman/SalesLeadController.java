package com.ruoyi.server.controller.app.saleman;

import com.ruoyi.server.entity.dto.SalesLeadCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadFollowCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadFollowLogQueryDTO;
import com.ruoyi.server.entity.dto.SalesLeadLedgerQueryDTO;
import com.ruoyi.server.entity.dto.SalesLeadPlanCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadPlanExecuteDTO;
import com.ruoyi.server.entity.dto.SalesLeadQueryDTO;
import com.ruoyi.server.entity.dto.SalesLeadStatusUpdateDTO;
import com.ruoyi.server.service.SalesLeadService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 业务员 App 意向客户线索管理接口。 */
@Tag(name = "业务员客户", description = "App 业务员意向客户线索管理接口")
@RestController
@RequestMapping("/app/salesman/leads")
@RequiredArgsConstructor
public class SalesLeadController {

    private final SalesLeadService salesLeadService;

    @Operation(summary = "查询我的客户线索", description = "仅返回当前登录业务员负责的线索原始业务字段，可按客户、来源、等级、状态和意向车型筛选。")
    @GetMapping
    public AjaxResult list(SalesLeadQueryDTO queryDTO) {
        return AjaxResult.success(salesLeadService.listForSalesman(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询客户筛选选项", description = "返回当前业务员成交车辆中可用的品牌筛选项")
    @GetMapping("/filters")
    public AjaxResult filters() {
        return AjaxResult.success(salesLeadService.getCustomerFilterOptions(getRequiredDistUserId()));
    }

    @Operation(summary = "查询门店待领取线索", description = "仅返回当前业务员所在门店尚未分配负责人的待跟进、跟进中线索；已成交、已流失线索不可领取，不在此列表展示。")
    @GetMapping("/unassigned")
    public AjaxResult listUnassigned(SalesLeadQueryDTO queryDTO) {
        return AjaxResult.success(salesLeadService.listUnassignedForSalesman(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询我的跟进台账", description = "以当前业务员的跟进计划为台账记录，返回计划和必要客户快照，可按计划状态及计划时间筛选。")
    @GetMapping("/ledger")
    public AjaxResult ledger(SalesLeadLedgerQueryDTO queryDTO) {
        return AjaxResult.success(salesLeadService.listLedgerForSalesman(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询我的客户实际跟进日志", description = "只返回当前业务员当前门店名下客户的实际沟通记录，可按客户、方式和实际跟进时间筛选。")
    @GetMapping("/follow-logs")
    public AjaxResult followLogs(SalesLeadFollowLogQueryDTO queryDTO) {
        return AjaxResult.success(salesLeadService.listFollowLogsForSalesman(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "领取门店待分配线索", description = "当前业务员只能领取本人所在门店尚未分配的待跟进、跟进中或已成交线索。")
    @PostMapping("/unassigned/{leadId}/claim")
    public AjaxResult claim(@PathVariable Long leadId) {
        salesLeadService.claimUnassignedLead(getRequiredDistUserId(), leadId);
        return AjaxResult.success();
    }

    @Operation(summary = "查询客户线索详情", description = "返回当前业务员负责线索的原始信息、跟进计划和执行日志。")
    @GetMapping("/{leadId}")
    public AjaxResult detail(@PathVariable Long leadId) {
        return AjaxResult.success(salesLeadService.getDetailForSalesman(getRequiredDistUserId(), leadId));
    }

    @Operation(summary = "手工补录意向客户", description = "以当前业务员所在门店创建线索并自动分配给当前业务员。")
    @PostMapping
    public AjaxResult create(@Valid @RequestBody SalesLeadCreateDTO createDTO) {
        return AjaxResult.success(salesLeadService.createForSalesman(getRequiredDistUserId(), createDTO));
    }

    @Operation(summary = "上传线索跟进附件", description = "仅允许已登录业务员上传图片附件；文件会写入当前业务员专属目录并返回 ObjectKey，后续提交跟进日志时服务端会再次校验归属。")
    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult uploadAttachment(@RequestParam("file") MultipartFile file) {
        // 显式传入成功消息，确保 ObjectKey 落在 data 字段。访问地址只能用于临时预览，不能写入业务表。
        String objectKey = salesLeadService.uploadFollowAttachment(getRequiredDistUserId(), file);
        return AjaxResult.success("附件上传成功", objectKey);
    }

    @Operation(summary = "提交客户跟进日志", description = "在一个事务内保存当前实际跟进记录，并按需创建下一次跟进计划，避免客户端拆分调用造成计划残留。")
    @PostMapping("/{leadId}/follow-logs")
    public AjaxResult recordFollow(@PathVariable Long leadId,
                                   @Valid @RequestBody SalesLeadFollowCreateDTO createDTO) {
        return AjaxResult.success(salesLeadService.recordFollowForSalesman(getRequiredDistUserId(), leadId, createDTO));
    }

    @Operation(summary = "制定客户跟进计划", description = "为当前业务员负责的有效线索创建未来的跟进计划。")
    @PostMapping("/{leadId}/plans")
    public AjaxResult createPlan(@PathVariable Long leadId, @Valid @RequestBody SalesLeadPlanCreateDTO createDTO) {
        return AjaxResult.success(salesLeadService.createPlan(getRequiredDistUserId(), leadId, createDTO));
    }

    @Operation(summary = "更新客户线索状态", description = "支持将线索转为意向客户，或将线索、待跟进和跟进中记录标记流失；成交和跟进中状态仍由订单或跟进动作自动流转。")
    @PutMapping("/{leadId}/status")
    public AjaxResult updateStatus(@PathVariable Long leadId,
                                   @Valid @RequestBody SalesLeadStatusUpdateDTO updateDTO) {
        salesLeadService.updateStatusForSalesman(getRequiredDistUserId(), leadId, updateDTO);
        return AjaxResult.success();
    }

    @Operation(summary = "执行客户跟进计划", description = "仅能执行当前业务员本人已制定且待执行的计划，并保存实际沟通记录。")
    @PostMapping("/plans/{planId}/execute")
    public AjaxResult executePlan(@PathVariable Long planId,
                                  @Valid @RequestBody SalesLeadPlanExecuteDTO executeDTO) {
        return AjaxResult.success(salesLeadService.executePlan(getRequiredDistUserId(), planId, executeDTO));
    }
}
