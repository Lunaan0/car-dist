package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 业务员手工补录的门店意向客户。 */
@Data
public class SalesLeadCreateDTO {
    private Long customerUserId;
    @NotBlank(message = "客户姓名不能为空")
    @Size(max = 64, message = "客户姓名不能超过64个字符")
    private String customerName;
    @NotBlank(message = "客户手机号不能为空")
    @Size(max = 32, message = "客户手机号不能超过32个字符")
    private String customerPhone;
    private Long desiredCarModelId;
    @Size(max = 128, message = "意向车型名称不能超过128个字符")
    private String desiredCarModelName;
    private String leadLevel;
}
