package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 已制定计划的实际执行记录。 */
@Data
public class SalesLeadPlanExecuteDTO {
    @NotBlank(message = "跟进内容不能为空")
    @Size(max = 1000, message = "跟进内容不能超过1000个字符")
    private String followContent;
    @Size(max = 500, message = "跟进结果不能超过500个字符")
    private String followResult;
    /** 仅保存经当前业务员目录校验的 ObjectKey，不能保存会过期的访问地址。 */
    @Size(max = 2000, message = "附件对象键不能超过2000个字符")
    private String attachmentUrls;
    private LocalDateTime followedAt;
    private LocalDateTime nextPlannedAt;
    @Size(max = 500, message = "下次计划内容不能超过500个字符")
    private String nextPlanContent;
}
