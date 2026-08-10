package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 金融部面向贷款车主展示的统一联系人配置。 */
@Data
public class FinanceContactConfigDTO {

    /** 查询接口使用；名称和电话均有效时才表示配置完整。 */
    private Boolean configured;

    @NotBlank(message = "金融部联系人不能为空")
    @Size(max = 50, message = "金融部联系人不能超过50个字符")
    private String contactName;

    @NotBlank(message = "金融部联系电话不能为空")
    @Size(max = 32, message = "金融部联系电话不能超过32个字符")
    @Pattern(regexp = "^[0-9+()\\- ]{6,32}$", message = "金融部联系电话格式不正确")
    private String contactPhone;
}
