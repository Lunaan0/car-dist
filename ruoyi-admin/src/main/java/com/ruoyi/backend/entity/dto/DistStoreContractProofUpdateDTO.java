package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台补传或替换门店合作合同证明的请求参数。 */
@Data
public class DistStoreContractProofUpdateDTO {

    @NotNull(message = "门店ID不能为空")
    private Long id;

    @NotBlank(message = "请先上传签约证明")
    @Size(max = 255, message = "签约证明地址不能超过255个字符")
    @Pattern(regexp = "(?i)^(?:https?://|/(?!/))[^\\r\\n]+$",
        message = "签约证明地址必须是HTTP、HTTPS或站内文件地址")
    private String contractUrl;
}
