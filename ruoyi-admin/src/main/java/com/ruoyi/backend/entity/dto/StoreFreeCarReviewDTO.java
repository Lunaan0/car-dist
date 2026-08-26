package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 门店对免费车领取申请执行电话审核。 */
@Data
public class StoreFreeCarReviewDTO {
    @NotBlank(message = "审核动作不能为空")
    private String action;

    @Size(max = 500, message = "审核意见不能超过500字")
    private String remark;
}
