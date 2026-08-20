package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AgentWorkPlanCompleteDTO {
    @NotBlank(message = "请填写完成总结")
    @Size(max = 2000, message = "完成总结不能超过2000字")
    private String completionSummary;
    @Size(max = 1000, message = "发现问题不能超过1000字")
    private String discoveredIssues;
    @Size(max = 1000, message = "后续措施不能超过1000字")
    private String followUpActions;
    @NotEmpty(message = "请上传至少一张现场照片")
    @Size(max = 9, message = "现场照片最多上传9张")
    private List<String> photoObjectKeys;
    private Integer version;
}
