package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.LearningProgressSaveDTO;
import com.ruoyi.backend.entity.vo.LearningContentVO;
import com.ruoyi.backend.service.ILearningCenterService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 车主 App 政策、售前手册和售后手册学习接口。 */
@Tag(name = "AppLearningCenter", description = "车主学习中心接口")
@RestController
@RequestMapping("/app/learning")
@RequiredArgsConstructor
public class AppLearningCenterController {

    private final ILearningCenterService learningCenterService;

    @Operation(summary = "查询学习分类及当前车主进度")
    @GetMapping("/categories/{categoryCode}")
    public AjaxResult category(
        @Parameter(description = "POLICY / PRESALE / AFTERSALE", required = true)
        @PathVariable String categoryCode) {
        return AjaxResult.success(learningCenterService.getCategoryForApp(getRequiredDistUserId(), categoryCode));
    }

    @Operation(summary = "分页查询当前可学习内容")
    @GetMapping("/contents")
    public AjaxResult contents(
        @RequestParam String categoryCode,
        @RequestParam(defaultValue = "false") boolean history,
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "10") Integer pageSize) {
        IPage<LearningContentVO> page = learningCenterService.listContentsForApp(
            getRequiredDistUserId(), categoryCode, history, pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @Operation(summary = "查询学习内容详情")
    @GetMapping("/contents/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        return AjaxResult.success(learningCenterService.getContentForApp(getRequiredDistUserId(), id));
    }

    @Operation(summary = "保存并返回最新学习进度")
    @PutMapping("/contents/{id}/progress")
    public AjaxResult saveProgress(@PathVariable Long id,
                                   @Valid @RequestBody LearningProgressSaveDTO saveDTO) {
        return AjaxResult.success(learningCenterService.saveProgress(getRequiredDistUserId(), id, saveDTO));
    }
}

