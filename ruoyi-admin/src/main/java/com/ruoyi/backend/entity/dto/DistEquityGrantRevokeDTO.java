package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 总部作废错误或失效的权益发放记录，原记录始终保留。 */
@Data
public class DistEquityGrantRevokeDTO {

    @NotEmpty(message = "请选择需要作废的权益记录")
    private List<Long> ids;

    @NotBlank(message = "作废原因不能为空")
    @Size(max = 500, message = "作废原因不能超过500个字符")
    private String reason;
}
