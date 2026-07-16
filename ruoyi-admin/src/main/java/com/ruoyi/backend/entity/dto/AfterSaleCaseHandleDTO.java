package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
@Data
public class AfterSaleCaseHandleDTO {
    @NotNull(message = "售后案件不能为空") private Long caseId;
    @NotBlank(message = "目标状态不能为空") private String targetStatus;
    private Long handlerSysUserId;
    @Size(max = 100, message = "处理人不能超过100个字符") private String handlerName;
    @NotBlank(message = "处理说明不能为空") @Size(max = 1000, message = "处理说明不能超过1000个字符") private String content;
}
