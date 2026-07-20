package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 跟进计划创建参数。 */
@Data
public class SalesLeadPlanCreateDTO {
    @NotNull(message = "计划跟进时间不能为空")
    @Future(message = "计划跟进时间必须晚于当前时间")
    private LocalDateTime plannedAt;
    /**
     * 跟进方式仅允许使用既定枚举编码：phone、wechat、visit、sms、other。
     * 由 Jackson 按枚举编码反序列化，避免服务层再次解析任意字符串。
     */
    @NotNull(message = "跟进方式不能为空")
    private SalesLeadFollowMethod followMethod;
    @NotBlank(message = "计划内容不能为空")
    @Size(max = 500, message = "计划内容不能超过500个字符")
    private String planContent;
}
