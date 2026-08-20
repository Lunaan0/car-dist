package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 创建及驳回重提共用的业务字段。 */
@Data
public class AgentWorkPlanSaveDTO {
    /** 创建请求幂等号；驳回重提沿用版本号控制，不使用该字段。 */
    @Size(max = 64, message = "请求号不能超过64位")
    private String requestId;
    @NotNull(message = "请选择目标门店")
    private Long storeId;
    @NotBlank(message = "请选择工作类型")
    private String workType;
    @NotBlank(message = "请输入计划标题")
    @Size(max = 100, message = "计划标题不能超过100字")
    private String title;
    @NotBlank(message = "请输入工作内容")
    @Size(max = 1000, message = "工作内容不能超过1000字")
    private String workContent;
    @NotNull(message = "请选择计划开始时间")
    private LocalDateTime plannedStartTime;
    @NotNull(message = "请选择计划结束时间")
    private LocalDateTime plannedEndTime;
    private Integer version;
}
