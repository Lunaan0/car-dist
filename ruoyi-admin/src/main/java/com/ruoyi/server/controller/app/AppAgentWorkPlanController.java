package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.dto.AgentWorkPlanActionDTO;
import com.ruoyi.server.entity.dto.AgentWorkPlanCompleteDTO;
import com.ruoyi.server.entity.dto.AgentWorkPlanSaveDTO;
import com.ruoyi.server.entity.dto.AgentWorkPlanVersionDTO;
import com.ruoyi.server.service.AgentWorkPlanService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

@Tag(name = "代理工作计划", description = "代理创建、执行和查询本人辖区门店工作计划")
@RestController
@RequestMapping("/app/agent/work-plans")
@RequiredArgsConstructor
public class AppAgentWorkPlanController {
    private final AgentWorkPlanService service;

    @Operation(summary = "查询辖区门店", description = "返回当前有效代理辖区内状态正常的门店选项")
    @GetMapping("/stores") public AjaxResult stores() { return AjaxResult.success(service.stores(getRequiredDistUserId())); }

    @Operation(summary = "查询计划概览", description = "返回今日、待审批、待执行、执行中、已完成和动态逾期数量")
    @GetMapping("/summary") public AjaxResult summary() { return AjaxResult.success(service.summary(getRequiredDistUserId())); }

    @Operation(summary = "分页查询本人计划", description = "按日期或月份、类型、状态和门店筛选当前代理的工作计划")
    @GetMapping
    public AjaxResult list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                           @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                           @RequestParam(required = false) String type, @RequestParam(required = false) String status,
                           @RequestParam(required = false) Long storeId,
                           @RequestParam(defaultValue = "1") Integer current,
                           @RequestParam(defaultValue = "10") Integer size) {
        return AjaxResult.success(service.appPage(getRequiredDistUserId(), date, month, type, status, storeId, current, size));
    }

    @Operation(summary = "查询计划详情", description = "返回本人计划、审批信息、执行结果、照片对象键和操作日志")
    @GetMapping("/{id}") public AjaxResult detail(@PathVariable Long id) { return AjaxResult.success(service.appDetail(getRequiredDistUserId(), id)); }

    @Operation(summary = "创建工作计划", description = "创建单门店工作计划并立即提交后台审批")
    @PostMapping public AjaxResult create(@Valid @RequestBody AgentWorkPlanSaveDTO dto) { return AjaxResult.success(service.create(getRequiredDistUserId(), dto)); }

    @Operation(summary = "修改并重新提交", description = "修改被驳回计划的业务字段并重新提交审批")
    @PutMapping("/{id}/resubmit") public AjaxResult resubmit(@PathVariable Long id, @Valid @RequestBody AgentWorkPlanSaveDTO dto) { return AjaxResult.success(service.resubmit(getRequiredDistUserId(), id, dto)); }

    @Operation(summary = "开始执行计划", description = "代理开始执行已经审批通过的工作计划")
    @PostMapping("/{id}/start") public AjaxResult start(@PathVariable Long id, @Valid @RequestBody AgentWorkPlanVersionDTO dto) { service.start(getRequiredDistUserId(), id, dto.getVersion()); return AjaxResult.success(); }

    @Operation(summary = "完成工作计划", description = "提交完成总结和一至九张已上传的现场照片")
    @PostMapping("/{id}/complete") public AjaxResult complete(@PathVariable Long id, @Valid @RequestBody AgentWorkPlanCompleteDTO dto) { service.complete(getRequiredDistUserId(), id, dto); return AjaxResult.success(); }

    @Operation(summary = "取消工作计划", description = "代理填写原因后取消尚未完成的本人计划")
    @PostMapping("/{id}/cancel") public AjaxResult cancel(@PathVariable Long id, @Valid @RequestBody AgentWorkPlanActionDTO dto) { service.cancel(getRequiredDistUserId(), id, dto); return AjaxResult.success(); }

    @Operation(summary = "上传现场照片", description = "将图片写入当前代理和计划的专属私有目录")
    @PostMapping("/{id}/photos") public AjaxResult upload(@PathVariable Long id, @RequestPart("file") MultipartFile file) { return AjaxResult.success(service.uploadPhoto(getRequiredDistUserId(), id, file)); }

    @Operation(summary = "移除现场照片", description = "删除当前代理尚未提交完成记录的计划现场照片")
    @DeleteMapping("/{id}/photos") public AjaxResult removePhoto(@PathVariable Long id, @RequestParam String objectKey) { service.removePhoto(getRequiredDistUserId(), id, objectKey); return AjaxResult.success(); }

    @Operation(summary = "预览现场照片", description = "校验本人计划及对象键归属后返回短时预览地址")
    // 地址是 String，显式使用 msg + data 重载，避免命中 success(String msg) 导致响应缺少 data。
    @GetMapping("/{id}/photo-url") public AjaxResult photoUrl(@PathVariable Long id, @RequestParam String objectKey) { return AjaxResult.success("操作成功", service.appPhotoUrl(getRequiredDistUserId(), id, objectKey)); }

    @Operation(summary = "读取工作计划现场照片", description = "校验本人计划和照片归属后，通过 App 鉴权域名代理返回图片内容")
    @GetMapping("/{id}/photos/content")
    public void photoContent(@PathVariable Long id, @RequestParam String objectKey,
                             HttpServletResponse response) throws IOException {
        Path temporaryFile = service.downloadPhoto(getRequiredDistUserId(), id, objectKey);
        try {
            response.setContentType(photoContentType(objectKey));
            response.setHeader("Content-Disposition", "inline");
            response.setHeader("Cache-Control", "private, no-store");
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setContentLengthLong(Files.size(temporaryFile));
            try (InputStream inputStream = Files.newInputStream(temporaryFile)) {
                inputStream.transferTo(response.getOutputStream());
                response.flushBuffer();
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private String photoContentType(String objectKey) {
        String key = objectKey.toLowerCase(Locale.ROOT);
        if (key.endsWith(".png")) return "image/png";
        if (key.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }
}
