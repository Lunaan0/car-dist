package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.time.LocalDateTime;
@Data
public class AfterSaleCaseCreateDTO {
    @NotBlank(message = "案件类型不能为空") private String caseType;
    private String sourceOrderType;
    private Long sourceOrderId;
    private Long carOrderId;
    @NotNull(message = "车主不能为空") private Long userId;
    @NotBlank(message = "案件标题不能为空") @Size(max = 128, message = "案件标题不能超过128个字符") private String title;
    @NotBlank(message = "问题描述不能为空") @Size(max = 2000, message = "问题描述不能超过2000个字符") private String content;
    private String priority;
    private LocalDateTime slaDueTime;
}
