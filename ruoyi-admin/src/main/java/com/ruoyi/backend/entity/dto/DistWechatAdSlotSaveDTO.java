package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 微信广告位新增、编辑参数。 */
@Data
public class DistWechatAdSlotSaveDTO {

    private Long id;

    @NotBlank(message = "广告位代码不能为空")
    @Pattern(regexp = "[A-Z][A-Z0-9_]{0,63}", message = "广告位代码必须为大写字母开头的大写字母、数字或下划线")
    private String slotCode;

    @NotBlank(message = "广告位名称不能为空")
    @Size(max = 64, message = "广告位名称长度不能超过64个字符")
    private String slotName;

    @NotBlank(message = "页面代码不能为空")
    @Size(max = 64, message = "页面代码长度不能超过64个字符")
    private String pageCode;

    @NotBlank(message = "组件类型不能为空")
    private String componentType;

    @NotBlank(message = "广告单元ID不能为空")
    @Size(max = 128, message = "广告单元ID长度不能超过128个字符")
    private String unitId;

    @Size(max = 16, message = "广告样式长度不能超过16个字符")
    private String adType;

    @Min(value = 30, message = "自动刷新间隔不能小于30秒")
    @Max(value = 86400, message = "自动刷新间隔不能大于86400秒")
    private Integer adIntervals;

    @NotBlank(message = "状态不能为空")
    private String status;

    @Size(max = 500, message = "备注长度不能超过500个字符")
    private String remark;
}
