package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 配件结算参数；上门安装地址由服务层按安装方式强制校验。 */
@Data
public class AccessoryCheckoutDTO {
    @NotNull(message = "请选择下单门店")
    private Long storeId;

    @NotBlank(message = "请选择安装方式")
    private String installationMethod;

    private String serviceAddress;
}
