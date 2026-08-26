package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AppFreeCarApplyDTO {
    @NotNull(message = "兑换门店不能为空")
    private Long storeId;
    @NotNull(message = "方案版本不能为空")
    private Integer expectedRevision;

    @NotBlank(message = "申请人姓名不能为空")
    @Size(min = 2, max = 50, message = "申请人姓名长度必须为2至50字")
    private String applicantName;

    @NotBlank(message = "联系电话不能为空")
    @Size(min = 6, max = 20, message = "联系电话长度必须为6至20位")
    private String applicantPhone;
}
